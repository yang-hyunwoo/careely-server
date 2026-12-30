package com.careely.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;

import com.careely.auth.domain.MemberProfileCreationRequested;
import com.careely.auth.domain.enums.AccountStatus;
import com.careely.auth.repository.AuthAccountRepository;
import com.careely.auth.repository.AuthRefreshSessionRepository;
import com.careely.auth.repository.MemberProfileOutboxRepository;
import com.careely.auth.repository.UserConsentRepository;
import com.careely.auth.service.AuthErrorCode;
import com.careely.auth.service.LoginAttemptLimiter;
import com.careely.auth.service.LoginRateLimitExceededException;
import com.careely.auth.service.MemberProfileOutboxPublisher;
import com.careely.spring.exception.ApiException;
import com.nimbusds.jwt.SignedJWT;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auth 가입과 앱·웹 로그인 및 outbox의 HTTP·DB 계약을 검증한다.
 */
@SpringBootTest(properties = {
    "careely.auth.consent.age-confirmation-version=v1",
    "careely.auth.consent.terms-version=v1",
    "careely.auth.consent.privacy-version=v1"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AuthAccountHttpTest {

    private static final String APP_LOGIN = "/api/auth/app/login";
    private static final String WEB_LOGIN = "/api/auth/web/login";
    private static final String TOPIC = "member-profile-creation-requested";
    private static final String PASSWORD = "테스트 비밀번호123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private EntityManager entities;

    @Autowired
    private AuthAccountRepository accounts;

    @Autowired
    private UserConsentRepository consents;

    @Autowired
    private AuthRefreshSessionRepository refreshSessions;

    @Autowired
    private PasswordEncoder passwords;

    @MockitoSpyBean
    private MemberProfileOutboxRepository outbox;

    @MockitoBean
    private LoginAttemptLimiter loginAttempts;

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        AuthJwtIntegrationTest.jwtKeys(registry);
    }

    @Test
    void registersNormalizedAccountConsentsAndPendingMemberEvent() throws Exception {
        long accountId = register("  New@example.com  ");

        var account = accounts.findByEmail("new@example.com").orElseThrow();
        assertThat(account.id()).isEqualTo(accountId);
        assertThat(passwords.matches(PASSWORD, account.passwordHash())).isTrue();
        assertThat(account.passwordHash()).isNotEqualTo(PASSWORD);
        assertThat(consents.findAll()).filteredOn("userId", accountId).hasSize(4);

        var event = outbox.findAll().stream()
                .filter(request -> Long.toString(accountId).equals(request.partitionKey()))
                .findFirst().orElseThrow();
        assertThat(event).hasFieldOrPropertyWithValue("status", "PENDING");
        assertThat(event.eventPayload()).containsOnlyKeys("event_id", "schema_version", "occurred_at", "userId");
        assertThat(((Number) event.eventPayload().get("userId")).longValue()).isEqualTo(accountId);
    }

    @Test
    void rejectsDuplicateEmailAndInvalidConsent() throws Exception {
        register("duplicate@example.com");

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(" DUPLICATE@example.com ")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_EMAIL"));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration("invalid-consent@example.com").replace(
                                "\"PRIVACY\", \"documentVersion\":\"v1\"", "\"PRIVACY\", \"documentVersion\":\"old\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REGISTRATION"));

        assertThat(accounts.existsByEmail("invalid-consent@example.com")).isFalse();
    }

    @Test
    void rollsBackAccountAndConsentsWhenOutboxWriteFails() throws Exception {
        long consentCount = consents.count();
        doThrow(new IllegalStateException("outbox unavailable")).when(outbox)
                .save(any(MemberProfileCreationRequested.class));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration("rollback@example.com")))
                .andExpect(status().isInternalServerError());

        assertThat(accounts.existsByEmail("rollback@example.com")).isFalse();
        assertThat(consents.count()).isEqualTo(consentCount);
    }

    @Test
    void appLoginIssuesTokensAndStoresOnlyRefreshDigest() throws Exception {
        long accountId = register("app@example.com");

        var response = mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(" APP@example.com ", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andReturn();
        JsonNode data = body(response).path("data");
        var access = SignedJWT.parse(data.path("accessToken").asString()).getJWTClaimsSet();
        String refreshToken = data.path("refreshToken").asString();
        var refresh = SignedJWT.parse(refreshToken).getJWTClaimsSet();

        assertThat(access.getSubject()).isEqualTo(Long.toString(accountId));
        assertThat(access.getStringClaim("token_use")).isEqualTo("access");
        assertThat(refresh.getStringClaim("token_use")).isEqualTo("refresh");
        assertThat(refreshSessions.findAll()).filteredOn("userId", accountId)
                .singleElement().satisfies(session -> {
                    assertThat(session).hasFieldOrPropertyWithValue("expiresAt", refresh.getExpirationTime().toInstant());
                    assertThat(session).extracting("tokenHash").asString().matches("[a-f0-9]{64}");
                });
        verify(loginAttempts).checkAttempt("app@example.com");
    }

    @Test
    void webLoginRequiresCsrfAndSendsRefreshTokenOnlyAsHttpOnlyCookie() throws Exception {
        register("web@example.com");
        String credentials = credentials("web@example.com", PASSWORD);

        mvc.perform(post(WEB_LOGIN).contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        var csrf = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andReturn();
        JsonNode data = body(csrf).path("data");

        mvc.perform(post(WEB_LOGIN).contentType(MediaType.APPLICATION_JSON).content(credentials)
                        .cookie(csrf.getResponse().getCookie("careely-xsrf"))
                        .header(data.path("headerName").asString(), data.path("token").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(header().string("Set-Cookie", containsString("careely-refresh=")))
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")));
    }

    @Test
    void loginRejectsInvalidCredentialsAndReportsKoreanFieldValidation() throws Exception {
        register("credentials@example.com");
        for (String email : new String[]{"credentials@example.com", "unknown@example.com"}) {
            mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                            .content(credentials(email, "wrong-password")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        }

        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("credentials@example.com", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data[0].field").value("password"))
                .andExpect(jsonPath("$.data[0].message").value("길이는 8자 이상 128자 이하여야 합니다."));
    }

    @Test
    void loginAppliesRateLimitsBeforeLookingUpCredentials() throws Exception {
        doThrow(new LoginRateLimitExceededException(45)).when(loginAttempts).checkAttempt("limited@example.com");
        doThrow(new ApiException(AuthErrorCode.LOGIN_LIMIT_UNAVAILABLE)).when(loginAttempts)
                .checkAttempt("unavailable@example.com");

        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(" LIMITED@example.com ", PASSWORD)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "45"))
                .andExpect(jsonPath("$.errorCode").value("LOGIN_RATE_LIMITED"));
        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("unavailable@example.com", PASSWORD)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("LOGIN_LIMIT_UNAVAILABLE"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedOutboxEventDoesNotBlockAnotherAccountAndIsRetriedAfterDelay() throws Exception {
        outbox.deleteAll();
        long firstAccountId = register("publisher-first@example.com");
        long secondAccountId = register("publisher-second@example.com");
        String firstKey = Long.toString(firstAccountId);
        String secondKey = Long.toString(secondAccountId);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(eq(TOPIC), eq(firstKey), any(String.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker rejected event")))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(kafka.send(eq(TOPIC), eq(secondKey), any(String.class)))
                .thenReturn(CompletableFuture.completedFuture(null));
        Instant now = Instant.ofEpochSecond(Instant.now().getEpochSecond() + 1);
        Clock firstAttempt = Clock.fixed(now, ZoneOffset.UTC);
        var publisher = new MemberProfileOutboxPublisher(outbox, kafka, json, firstAttempt);

        publisher.publishPendingRequests();

        assertThat(outbox.findAll()).filteredOn(event -> event.partitionKey().equals(firstKey))
                .singleElement().hasFieldOrPropertyWithValue("status", "PENDING")
                .hasFieldOrPropertyWithValue("nextAttemptAt", now.plusSeconds(30));
        assertThat(outbox.findAll()).filteredOn(event -> event.partitionKey().equals(secondKey))
                .singleElement().hasFieldOrPropertyWithValue("status", "PUBLISHED");

        publisher.publishPendingRequests();
        verify(kafka).send(eq(TOPIC), eq(firstKey), any(String.class));

        Clock retry = Clock.fixed(now.plusSeconds(31), ZoneOffset.UTC);
        new MemberProfileOutboxPublisher(outbox, kafka, json, retry).publishPendingRequests();

        assertThat(outbox.findAll()).filteredOn(event -> event.partitionKey().equals(firstKey))
                .singleElement().hasFieldOrPropertyWithValue("status", "PUBLISHED");
    }

    @Test
    @Transactional
    void validPasswordDoesNotAuthenticateSuspendedAccount() throws Exception {
        long accountId = register("suspended@example.com");
        entities.createQuery("update AuthAccount account set account.status = :status where account.id = :id")
                .setParameter("status", AccountStatus.SUSPENDED)
                .setParameter("id", accountId)
                .executeUpdate();
        entities.clear();

        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("suspended@example.com", PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_BLOCKED"));
    }


    private long register(String email) throws Exception {
        var response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(email)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.resultCode").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberProfileStatus").value("PENDING"))
                .andReturn();
        return body(response).path("data").path("accountId").asLong();
    }

    private JsonNode body(MvcResult response) throws Exception {
        return json.readTree(response.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static String credentials(String email, String password) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
    }

    private static String registration(String email) {
        return """
                {
                  "email":"%s",
                  "password":"%s",
                  "passwordConfirmation":"%s",
                  "consents":[
                    {"type":"AGE_14_CONFIRMATION", "documentVersion":"v1", "agreed":true},
                    {"type":"TERMS", "documentVersion":"v1", "agreed":true},
                    {"type":"PRIVACY", "documentVersion":"v1", "agreed":true},
                    {"type":"MARKETING", "documentVersion":"v1", "agreed":false}
                  ]
                }
                """.formatted(email, PASSWORD, PASSWORD);
    }
}
