package com.careely.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.careely.auth.domain.AuthRefreshSession;
import com.careely.auth.domain.MemberProfileCreationRequested;
import com.careely.auth.domain.enums.AccountStatus;
import com.careely.auth.domain.enums.ConsentType;
import com.careely.auth.repository.AuthAccountRepository;
import com.careely.auth.repository.AuthRefreshSessionRepository;
import com.careely.auth.repository.MemberProfileOutboxRepository;
import com.careely.auth.repository.UserConsentRepository;
import com.careely.auth.service.AuthErrorCode;
import com.careely.auth.service.LoginAttemptLimiter;
import com.careely.auth.service.LoginRateLimitExceededException;
import com.careely.auth.service.MemberProfileOutboxPublisher;
import com.careely.auth.service.PublishedConsentDocuments;
import com.careely.auth.service.PublishedConsentDocuments.Document;
import com.careely.auth.token.AuthRole;
import com.careely.auth.token.JwtTokenService;
import com.careely.spring.exception.ApiException;
import com.nimbusds.jwt.SignedJWT;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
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
    "careely.auth.consent.age-confirmation-version=",
    "careely.auth.internal-service-token=auth-internal-token-test-value-0001"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AuthAccountHttpTest {

    private static final String INTERNAL_ADMIN_ACCESS = "/internal/auth/admin-access";
    private static final String INTERNAL_TOKEN = "auth-internal-token-test-value-0001";
    private static final String APP_LOGIN = "/api/auth/v1/app/login";
    private static final String WEB_LOGIN = "/api/auth/v1/web/login";
    private static final String APP_REFRESH = "/api/auth/v1/app/refresh";
    private static final String WEB_REFRESH = "/api/auth/v1/web/refresh";
    private static final String TOPIC = "member-profile-creation-requested";
    private static final String PASSWORD = "테스트 비밀번호A123★";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private EntityManager entities;

    @MockitoSpyBean
    private AuthAccountRepository accounts;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private UserConsentRepository consents;

    @Autowired
    private JwtTokenService tokens;

    @MockitoSpyBean
    private AuthRefreshSessionRepository refreshSessions;

    @MockitoSpyBean
    private PasswordEncoder passwords;

    @MockitoSpyBean
    private MemberProfileOutboxRepository outbox;

    @MockitoBean
    private LoginAttemptLimiter loginAttempts;

    @MockitoBean
    private PublishedConsentDocuments publishedDocuments;

    @BeforeEach
    void configurePublishedDocuments() {
        when(publishedDocuments.getPublishedDocuments()).thenReturn(List.of(
                new Document(ConsentType.TERMS, "v1", "이용약관", "<p>이용약관</p>"),
                new Document(ConsentType.PRIVACY, "v1", "개인정보처리방침", "<p>개인정보처리방침</p>"),
                new Document(ConsentType.PRIVACY_COLLECTION_CONSENT, "v1", "개인정보 수집·이용 동의", "<p>개인정보 수집·이용 동의</p>")));
    }

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        AuthJwtIntegrationTest.jwtKeys(registry);
    }

    @Test
    void registersNormalizedAccountConsentsAndPendingMemberEvent() throws Exception {
        long accountId = register("  New@example.com  ", "\u00A0면접연습생\uFEFF");

        var account = accounts.findByEmail("new@example.com").orElseThrow();
        assertThat(account.id()).isEqualTo(accountId);
        assertThat(passwords.matches(PASSWORD, account.passwordHash())).isTrue();
        assertThat(account.passwordHash()).startsWith("$argon2id$v=19$m=19456,t=2,p=1$");
        assertThat(consents.findAll()).filteredOn("userId", accountId).hasSize(5);

        var event = outbox.findAll().stream()
                .filter(request -> Long.toString(accountId).equals(request.partitionKey()))
                .findFirst().orElseThrow();
        assertThat(event).hasFieldOrPropertyWithValue("status", "PENDING");
        assertThat(event.eventPayload()).containsOnlyKeys("event_id", "schema_version", "occurred_at", "userId",
                "nickname").containsEntry("nickname", "면접연습생");
        assertThat(((Number) event.eventPayload().get("userId")).longValue()).isEqualTo(accountId);
    }

    @Test
    void rejectsMissingAndInvalidSignupNicknames() throws Exception {
        String body = registration("invalid-nickname@example.com", "  면접연습생  ");
        for (String invalid : List.of("", "\"nickname\":\"a\",", "\"nickname\":\"abcdefghijklmnopqrstu\",")) {
            mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                            .content(body.replace("\"nickname\":\"  면접연습생  \",", invalid)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        }
        assertThat(accounts.findByEmail("invalid-nickname@example.com")).isEmpty();
    }

    @ParameterizedTest(name = "{0}이 없는 비밀번호")
    @CsvSource({"영문, 비밀번호1234★", "숫자, Password★", "특수문자, Password123"})
    void rejectsSignupPasswordMissingRequiredCharacter(String missingCharacter, String password) throws Exception {
        String email = "invalid-password@example.com";
        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(email).replace(PASSWORD, password)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.data[0].field").value("password"))
                .andExpect(jsonPath("$.data[0].message").value("비밀번호에 영문, 숫자, 특수문자를 모두 포함해 주세요."));

        assertThat(accounts.findByEmail(email)).isEmpty();
    }

    @Test
    void rejectsSignupPasswordsOutsideLengthLimits() throws Exception {
        String email = "invalid-password-length@example.com";
        for (String password : List.of("A1!abcd", "A1!" + "a".repeat(126))) {
            mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                            .content(registration(email).replace(PASSWORD, password)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.data[?(@.field == 'password')]").isNotEmpty());
        }
        assertThat(accounts.findByEmail(email)).isEmpty();
    }

    @Test
    void concurrentSignupsWithTheSameNicknameReturnOneConflict() throws Exception {
        var checked = new CountDownLatch(2);
        doAnswer(invocation -> {
            checked.countDown();
            assertThat(checked.await(10, TimeUnit.SECONDS)).isTrue();
            return false;
        }).when(accounts).existsByNicknameClaim(anyString());

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> mvc.perform(post("/api/auth/v1/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(registration("nickname-first@example.com", "\u00A0Pilot\uFEFF"))).andReturn());
            var second = executor.submit(() -> mvc.perform(post("/api/auth/v1/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(registration("nickname-second@example.com", "pilot"))).andReturn());
            var one = first.get(15, TimeUnit.SECONDS);
            var two = second.get(15, TimeUnit.SECONDS);

            assertThat(List.of(one.getResponse().getStatus(), two.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(202, 409);
            var conflict = one.getResponse().getStatus() == 409 ? one : two;
            assertThat(body(conflict).path("errCode").asString()).isEqualTo("DUPLICATE_NICKNAME");
        }
    }

    @Test
    void rejectsDuplicateEmailAndInvalidConsent() throws Exception {
        register("duplicate@example.com");

        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(" DUPLICATE@example.com ")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errCode").value("DUPLICATE_EMAIL"));

        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration("invalid-consent@example.com").replace(
                                "\"PRIVACY\", \"documentVersion\":\"v1\"", "\"PRIVACY\", \"documentVersion\":\"old\"")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errCode").value("CONSENT_VERSION_CHANGED"));

        assertThat(accounts.existsByEmail("invalid-consent@example.com")).isFalse();
    }

    @Test
    void displaysUpdatedConsentAndRequiresSubmittingItsVersion() throws Exception {
        when(publishedDocuments.getPublishedDocuments()).thenReturn(List.of(
                new Document(ConsentType.TERMS, "v1", "이용약관", "<p>이용약관</p>"),
                new Document(ConsentType.PRIVACY, "v1", "개인정보처리방침", "<p>개인정보처리방침</p>"),
                new Document(ConsentType.PRIVACY_COLLECTION_CONSENT, "v1.10", "기존 동의", "<p>기존 동의</p>")));
        mvc.perform(get("/api/auth/v1/registration-consents"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data[0].type").value("AGE_14_CONFIRMATION"))
                .andExpect(jsonPath("$.data[0].version").value("v1"))
                .andExpect(jsonPath("$.data[0].body").value("만 14세 이상입니다."))
                .andExpect(jsonPath("$.data[3].version").value("v1.10"));

        String oldConsent = "\"PRIVACY_COLLECTION_CONSENT\", \"documentVersion\":\"v1\"";
        String legacyConsent = "\"PRIVACY_COLLECTION_CONSENT\", \"documentVersion\":\"v1.10\"";
        String legacyEmail = "legacy-consent@example.com";
        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(legacyEmail, "기존동의회원").replace(oldConsent, legacyConsent)))
                .andExpect(status().isAccepted());
        long legacyAccountId = accounts.findByEmail(legacyEmail).orElseThrow().id();

        when(publishedDocuments.getPublishedDocuments()).thenReturn(List.of(
                new Document(ConsentType.TERMS, "v1", "이용약관", "<p>이용약관</p>"),
                new Document(ConsentType.PRIVACY, "v1", "개인정보처리방침", "<p>개인정보처리방침</p>"),
                new Document(ConsentType.PRIVACY_COLLECTION_CONSENT, "v2.1", "변경된 개인정보 수집·이용 동의",
                        "<p>변경된 개인정보 수집·이용 동의</p>")));
        String email = "updated-consent@example.com";
        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(email).replace(oldConsent, legacyConsent)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errCode").value("CONSENT_VERSION_CHANGED"));
        assertThat(accounts.existsByEmail(email)).isFalse();

        mvc.perform(get("/api/auth/v1/registration-consents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[3].version").value("v2.1"))
                .andExpect(jsonPath("$.data[3].body").value("변경된 개인정보 수집·이용 동의"))
                .andExpect(jsonPath("$.data[3].bodyHtml").value("<p>변경된 개인정보 수집·이용 동의</p>"));

        var accepted = mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(email).replace(oldConsent,
                                "\"PRIVACY_COLLECTION_CONSENT\", \"documentVersion\":\"v2.1\"")))
                .andExpect(status().isAccepted()).andReturn();
        long accountId = json.readTree(accepted.getResponse().getContentAsByteArray())
                .path("data").path("accountId").asLong();
        assertThat(consents.findAll()).filteredOn("userId", accountId)
                .filteredOn("consentType", ConsentType.PRIVACY_COLLECTION_CONSENT)
                .extracting("documentVersion").containsExactly("v2.1");
        assertThat(consents.findAll()).filteredOn("userId", legacyAccountId)
                .filteredOn("consentType", ConsentType.PRIVACY_COLLECTION_CONSENT)
                .extracting("documentVersion").containsExactly("v1.10");
    }

    @Test
    void doesNotRegisterWhenSupportCannotProvideEveryPublishedDocument() throws Exception {
        when(publishedDocuments.getPublishedDocuments())
                .thenThrow(new ApiException(AuthErrorCode.CONSENT_POLICY_UNAVAILABLE));

        mvc.perform(get("/api/auth/v1/registration-consents"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errCode").value("CONSENT_POLICY_UNAVAILABLE"));

        String email = "support-unavailable@example.com";
        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(email)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errCode").value("CONSENT_POLICY_UNAVAILABLE"));
        assertThat(accounts.existsByEmail(email)).isFalse();
    }

    @Test
    void rollsBackAccountAndConsentsWhenOutboxWriteFails() throws Exception {
        long consentCount = consents.count();
        doThrow(new IllegalStateException("outbox unavailable")).when(outbox)
                .save(any(MemberProfileCreationRequested.class));

        mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration("rollback@example.com")))
                .andExpect(status().isInternalServerError());

        assertThat(accounts.existsByEmail("rollback@example.com")).isFalse();
        assertThat(consents.count()).isEqualTo(consentCount);
    }

    @Test
    void unversionedBusinessRoutesAreNotMappedEvenWithValidAccessToken() throws Exception {
        String email = "unversioned-paths@example.com";
        register(email);
        String bearer = "Bearer " + appLoginTokens(email).path("accessToken").asString();

        for (String path : List.of("/api/auth/me", "/api/auth/csrf")) {
            mvc.perform(get(path).header("Authorization", bearer)).andExpect(status().isNotFound());
        }
        for (String path : List.of("/api/auth/register", "/api/auth/app/login", "/api/auth/web/login",
                "/api/auth/app/refresh", "/api/auth/web/refresh")) {
            mvc.perform(post(path).header("Authorization", bearer)).andExpect(status().isNotFound());
        }
    }

    @Test
    void versionedPublicRoutesPreserveAuthenticationCsrfAndCookies() throws Exception {
        String base = "/api/auth/v1";
        String email = "versioned-login@example.com";
        mvc.perform(post(base + "/register").contentType(MediaType.APPLICATION_JSON).content(registration(email)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.memberProfileStatus").value("PENDING"));
        mvc.perform(get(base + "/me")).andExpect(status().isUnauthorized());
        var appLogin = mvc.perform(post(base + "/app/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        var tokens = body(appLogin).path("data");
        mvc.perform(get(base + "/me").header("Authorization", "Bearer " + tokens.path("accessToken").asString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(email));
        mvc.perform(post(base + "/app/refresh").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer invalid")
                        .content(json.writeValueAsString(Map.of("refreshToken", tokens.path("refreshToken").asString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.refreshToken").isString());

        mvc.perform(post(base + "/web/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isForbidden());
        var csrf = mvc.perform(get(base + "/csrf")).andExpect(status().isOk()).andReturn();
        Cookie csrfCookie = csrf.getResponse().getCookie("careely-xsrf");
        assertThat(csrfCookie.getPath()).isEqualTo("/");
        String csrfToken = body(csrf).path("data").path("token").asString();
        var webLogin = mvc.perform(post(base + "/web/login").contentType(MediaType.APPLICATION_JSON)
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken).content(credentials(email, PASSWORD)))
                .andExpect(status().isOk()).andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist()).andReturn();
        Cookie refresh = webLogin.getResponse().getCookie("careely-refresh");
        assertThat(refresh.getPath()).isEqualTo("/");
        mvc.perform(post(base + "/web/refresh").cookie(refresh, csrfCookie))
                .andExpect(status().isForbidden());
        mvc.perform(post(base + "/web/refresh").cookie(refresh, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken).header("Authorization", "Bearer invalid"))
                .andExpect(status().isOk()).andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());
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
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));

        var csrf = mvc.perform(get("/api/auth/v1/csrf"))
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
                    .andExpect(jsonPath("$.errCode").value("INVALID_CREDENTIALS"));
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

        var limited = mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(" LIMITED@example.com ", PASSWORD)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "45"))
                .andExpect(jsonPath("$.httpCode").value(429))
                .andExpect(jsonPath("$.errCode").value("LOGIN_RATE_LIMITED"))
                .andExpect(jsonPath("$.errCodeMsg").value(AuthErrorCode.LOGIN_RATE_LIMITED.message()))
                .andReturn();
        String limitedTimestamp = body(limited).path("timestamp").asString();
        assertThat(limitedTimestamp).endsWith("Z");
        assertThat(Instant.parse(limitedTimestamp)).isBeforeOrEqualTo(Instant.now());
        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("unavailable@example.com", PASSWORD)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errCode").value("LOGIN_LIMIT_UNAVAILABLE"));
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
        String refreshToken = appLoginTokens("suspended@example.com").path("refreshToken").asString();
        entities.createQuery("update AuthAccount account set account.status = :status where account.id = :id")
                .setParameter("status", AccountStatus.SUSPENDED)
                .setParameter("id", accountId)
                .executeUpdate();
        entities.clear();

        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("suspended@example.com", PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("ACCOUNT_BLOCKED"));
        mvc.perform(appRefresh(refreshToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("ACCOUNT_BLOCKED"));
    }


    @Test
    void appRefreshRotatesAndReplayCommitsAccountWideRevocation() throws Exception {
        String email = "refresh-replay@example.com";
        long userId = register(email);
        JsonNode login = appLoginTokens(email);
        String original = login.path("refreshToken").asString();
        String anotherSession = appLoginTokens(email).path("refreshToken").asString();

        var response = mvc.perform(appRefresh(original).header("Authorization", "Bearer stale"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andReturn();
        JsonNode rotated = body(response).path("data");
        assertThat(rotated.path("refreshToken").asString()).isNotEqualTo(original);
        assertThat(accounts.findById(userId).orElseThrow().authVersion()).isZero();

        expectInvalidRefresh(original);
        expectInvalidRefresh(rotated.path("refreshToken").asString());
        expectInvalidRefresh(anotherSession);
        assertThat(accounts.findById(userId).orElseThrow().authVersion()).isEqualTo(1);
        assertThat(refreshSessions.findAll()).filteredOn("userId", userId)
                .singleElement().satisfies(session ->
                        assertThat(session.isConsumed()).isTrue());
        mvc.perform(get("/api/auth/private")
                        .header("Authorization", "Bearer " + rotated.path("accessToken").asString()))
                .andExpect(status().isUnauthorized());
        String newLogin = appLoginTokens(email).path("refreshToken").asString();
        mvc.perform(appRefresh(newLogin)).andExpect(status().isOk());
    }

    @Test
    void webRefreshRejectsMissingOrMismatchedCsrfAndRotatesOnlyTheCookie() throws Exception {
        String email = "web-refresh@example.com";
        register(email);
        var csrf = mvc.perform(get("/api/auth/v1/csrf")).andExpect(status().isOk()).andReturn();
        Cookie csrfCookie = csrf.getResponse().getCookie("careely-xsrf");
        String csrfToken = body(csrf).path("data").path("token").asString();
        var login = mvc.perform(post(WEB_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)).cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isOk()).andReturn();
        Cookie refreshCookie = login.getResponse().getCookie("careely-refresh");

        mvc.perform(post(WEB_REFRESH).cookie(refreshCookie, csrfCookie))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errCode").value("FORBIDDEN"));
        mvc.perform(post(WEB_REFRESH).cookie(refreshCookie, csrfCookie).header("X-XSRF-TOKEN", "different"))
                .andExpect(status().isForbidden());
        mvc.perform(post(WEB_REFRESH).cookie(refreshCookie).header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isForbidden());
        mvc.perform(post(WEB_REFRESH).cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("INVALID_REFRESH_TOKEN"));

        var response = mvc.perform(post(WEB_REFRESH).cookie(refreshCookie, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andReturn();
        String rotatedCookie = response.getResponse().getCookie("careely-refresh").getValue();
        assertThat(rotatedCookie).isNotEqualTo(refreshCookie.getValue());
        mvc.perform(post(WEB_REFRESH).cookie(new Cookie("careely-refresh", rotatedCookie), csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsUntrackedAndWrongUseTokensWithoutRevokingActiveSessions() throws Exception {
        String email = "refresh-invalid@example.com";
        long userId = register(email);
        JsonNode login = appLoginTokens(email);
        expectInvalidRefresh("not-a-jwt");
        expectInvalidRefresh(login.path("accessToken").asString());
        expectInvalidRefresh(tokens.createRefreshToken(userId, AuthRole.USER, 0));
        expectInvalidRefresh(tokens.createRefreshToken(userId, AuthRole.ADMIN, 0));
        expectInvalidRefresh(tokens.createRefreshToken(userId, AuthRole.USER, 1));
        mvc.perform(appRefresh(" ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data[0].field").value("refreshToken"));
        mvc.perform(appRefresh(login.path("refreshToken").asString())).andExpect(status().isOk());
        assertThat(accounts.findById(userId).orElseThrow().authVersion()).isZero();
    }

    @Test
    void replacementWriteFailureDoesNotConsumeOriginalRefreshToken() throws Exception {
        String email = "refresh-rollback@example.com";
        long userId = register(email);
        String original = appLoginTokens(email).path("refreshToken").asString();
        doThrow(new IllegalStateException("replacement write failed"))
                .when(refreshSessions).save(any(AuthRefreshSession.class));

        mvc.perform(appRefresh(original)).andExpect(status().isInternalServerError());
        reset(refreshSessions);
        assertThat(refreshSessions.findAll()).filteredOn("userId", userId)
                .singleElement().satisfies(session -> assertThat(session.isConsumed()).isFalse());
        mvc.perform(appRefresh(original)).andExpect(status().isOk());
    }

    @Test
    void concurrentRefreshHasOneWinnerAndReplayRevokesItsReplacement() throws Exception {
        String email = "refresh-concurrent@example.com";
        long userId = register(email);
        String original = appLoginTokens(email).path("refreshToken").asString();
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return mvc.perform(appRefresh(original)).andReturn();
            });
            var second = executor.submit(() -> {
                start.await();
                return mvc.perform(appRefresh(original)).andReturn();
            });
            start.countDown();
            var firstResult = first.get(10, TimeUnit.SECONDS);
            var secondResult = second.get(10, TimeUnit.SECONDS);

            assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 401);
            var winner = firstResult.getResponse().getStatus() == 200 ? firstResult : secondResult;
            expectInvalidRefresh(body(winner).path("data").path("refreshToken").asString());
            assertThat(accounts.findById(userId).orElseThrow().authVersion()).isEqualTo(1);
        }
    }

    @Test
    void currentAccountReturnsAuthenticatedIdentityWithOneAccountLookup() throws Exception {
        String email = "current-account@example.com";
        long accountId = register(email);
        String accessToken = appLoginTokens(email).path("accessToken").asString();
        clearInvocations(accounts);

        mvc.perform(get("/api/auth/v1/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountId").value(accountId))
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        verify(accounts).findById(accountId);
    }

    @Test
    void currentAccountRejectsMissingRefreshAndOutdatedAccessTokens() throws Exception {
        String email = "current-account-invalid@example.com";
        long accountId = register(email);
        mvc.perform(get("/api/auth/v1/me")).andExpect(status().isUnauthorized());

        for (String token : List.of(
                tokens.createRefreshToken(accountId, AuthRole.USER, 0),
                tokens.createAccessToken(accountId, AuthRole.USER, 1),
                tokens.createAccessToken(accountId, AuthRole.ADMIN, 0)
        )) {
            mvc.perform(get("/api/auth/v1/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
        }
    }

    @ParameterizedTest
    @CsvSource({"USER, ACTIVE", "ADMIN, SUSPENDED"})
    @Transactional
    void currentAccountRejectsExistingAdminTokenAfterAccountChanges(AuthRole role, AccountStatus status) throws Exception {
        long accountId = register("former-admin@example.com");
        changeAuthenticationState(accountId, AuthRole.ADMIN, AccountStatus.ACTIVE);
        String accessToken = tokens.createAccessToken(accountId, AuthRole.ADMIN, 0);
        String bearer = "Bearer " + accessToken;

        mvc.perform(get("/api/auth/v1/me").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));

        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("Authorization", bearer)
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isNoContent());

        changeAuthenticationState(accountId, role, status);

        mvc.perform(get("/api/auth/v1/me").header("Authorization", bearer))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"));
        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("Authorization", bearer)
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void internalAdminAccessRequiresSingleInternalTokenAndAdministratorJwt() throws Exception {
        long accountId = register("internal-admin@example.com");
        String user = "Bearer " + tokens.createAccessToken(accountId, AuthRole.USER, 0);

        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("Authorization", user))
                .andExpect(status().isForbidden());

        changeAuthenticationState(accountId, AuthRole.ADMIN, AccountStatus.ACTIVE);
        String admin = "Bearer " + tokens.createAccessToken(accountId, AuthRole.ADMIN, 0);
        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("Authorization", admin)
                        .header("X-Request-ID", "internal-auth-123"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Request-ID", "internal-auth-123"));
        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("Authorization", admin)
                        .header("X-Internal-Token", "incorrect-token"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(INTERNAL_ADMIN_ACCESS).header("Authorization", admin)
                        .header("X-Internal-Token", INTERNAL_TOKEN, INTERNAL_TOKEN))
                .andExpect(status().isUnauthorized());
    }

    private void changeAuthenticationState(long accountId, AuthRole role, AccountStatus status) {
        entities.createQuery("""
                update AuthAccount account set account.role = :role, account.status = :status where account.id = :id
                """)
                .setParameter("role", role)
                .setParameter("status", status)
                .setParameter("id", accountId)
                .executeUpdate();
        entities.clear();
    }

    private JsonNode appLoginTokens(String email) throws Exception {
        return body(mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn()).path("data");
    }

    private MockHttpServletRequestBuilder appRefresh(String token) {
        return post(APP_REFRESH).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("refreshToken", token)));
    }

    private void expectInvalidRefresh(String token) throws Exception {
        mvc.perform(appRefresh(token)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void unknownAccountAndWrongPasswordBothCheckAHashWithoutLocking() throws Exception {
        long userId = register("no-lock@example.com");
        String wrongPassword = "incorrect-password";

        for (String email : List.of("no-lock@example.com", "missing-no-lock@example.com")) {
            mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                            .content(credentials(email, wrongPassword)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errCode").value("INVALID_CREDENTIALS"));
        }

        verify(passwords, times(2)).matches(eq(wrongPassword), anyString());
        verify(accounts, never()).findByIdForAuthenticationUpdate(anyLong());
        assertThat(refreshSessions.findAll()).filteredOn("userId", userId).isEmpty();
    }

    @Test
    void changedPasswordHashAfterVerificationPreventsSessionIssuance() throws Exception {
        String email = "login-changed-password@example.com";
        long userId = register(email);
        String newHash = passwords.encode("replacement-password");
        afterSuccessfulPasswordCheck(() ->
                entities.createQuery("update AuthAccount account set account.passwordHash = :hash where account.id = :id")
                        .setParameter("hash", newHash)
                        .setParameter("id", userId)
                        .executeUpdate());

        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errCode").value("INVALID_CREDENTIALS"));

        verify(accounts).findByIdForAuthenticationUpdate(userId);
        assertThat(accounts.findById(userId).orElseThrow().passwordHash()).isEqualTo(newHash);
        assertThat(refreshSessions.findAll()).filteredOn("userId", userId).isEmpty();
    }

    @Test
    void accountSuspendedAfterVerificationPreventsSessionIssuance() throws Exception {
        String email = "login-state-changed@example.com";
        long userId = register(email);
        afterSuccessfulPasswordCheck(() ->
                entities.createQuery("update AuthAccount account set account.status = :status where account.id = :id")
                        .setParameter("status", AccountStatus.SUSPENDED)
                        .setParameter("id", userId)
                        .executeUpdate());

        mvc.perform(post(APP_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("ACCOUNT_BLOCKED"));

        verify(accounts).findByIdForAuthenticationUpdate(userId);
        assertThat(accounts.findById(userId).orElseThrow().canAuthenticate()).isFalse();
        assertThat(refreshSessions.findAll()).filteredOn("userId", userId).isEmpty();
    }

    private void afterSuccessfulPasswordCheck(Runnable updateAccount) {
        var concurrentTransaction = new TransactionTemplate(transactions);
        concurrentTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        doAnswer(invocation -> {
            boolean matches = (boolean) invocation.callRealMethod();
            if (matches) {
                concurrentTransaction.executeWithoutResult(status -> updateAccount.run());
            }
            return matches;
        }).when(passwords).matches(eq(PASSWORD), anyString());
    }

    private long register(String email) throws Exception {
        return register(email, nicknameForEmail(email));
    }

    private long register(String email, String nickname) throws Exception {
        var response = mvc.perform(post("/api/auth/v1/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(email, nickname)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.resultCode").value("SUCCESS"))
                .andExpect(jsonPath("$.httpCode").value(202))
                .andExpect(jsonPath("$.data.memberProfileStatus").value("PENDING"))
                .andReturn();
        JsonNode envelope = body(response);
        assertThat(envelope.path("errCode").isNull()).isTrue();
        assertThat(envelope.path("errCodeMsg").isNull()).isTrue();
        assertThat(envelope.path("timestamp").asString()).endsWith("Z");
        assertThat(Instant.parse(envelope.path("timestamp").asString())).isBeforeOrEqualTo(Instant.now());
        return envelope.path("data").path("accountId").asLong();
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
        return registration(email, nicknameForEmail(email));
    }

    private static String nicknameForEmail(String email) {
        return "가입자-" + Integer.toUnsignedString(email.hashCode(), 36);
    }

    private static String registration(String email, String nickname) {
        return """
                {
                  "email":"%s",
                  "nickname":"%s",
                  "password":"%s",
                  "passwordConfirmation":"%s",
                  "consents":[
                    {"type":"AGE_14_CONFIRMATION", "documentVersion":"v1", "agreed":true},
                    {"type":"TERMS", "documentVersion":"v1", "agreed":true},
                    {"type":"PRIVACY", "documentVersion":"v1", "agreed":true},
                    {"type":"PRIVACY_COLLECTION_CONSENT", "documentVersion":"v1", "agreed":true},
                    {"type":"MARKETING", "documentVersion":"v1", "agreed":false}
                  ]
                }
                """.formatted(email, nickname, PASSWORD, PASSWORD);
    }
}
