package com.careely.member.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.careely.member.repository.MemberProfileCreationRepository;
import com.careely.member.service.MemberProfileCreationService;
import com.jayway.jsonpath.JsonPath;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import static com.careely.common.kafka.event.KafkaTopics.MEMBER_PROFILE_CREATION_REQUESTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.reset;

/**
 * Kafka 수신부터 PostgreSQL의 이벤트 및 프로필 중복 방지와 트랜잭션까지 검증한다.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.MOCK,
    properties = "careely.member.default-profile-image-id=42"
)
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {MEMBER_PROFILE_CREATION_REQUESTED, MEMBER_PROFILE_CREATION_REQUESTED + ".DLT"})
@DirtiesContext
class MemberProfileCreationIntegrationTest {

    private static final String READINESS = "/api/members/v1/me/profile-readiness";

    @Autowired
    private MockMvc mvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping requestMappings;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final String CONSUMER_GROUP = "member-profile-creation";
    private static final TopicPartition SOURCE = new TopicPartition(MEMBER_PROFILE_CREATION_REQUESTED, 0);
    private static final TopicPartition DLT = new TopicPartition(MEMBER_PROFILE_CREATION_REQUESTED + ".DLT", 0);

    private static final GenericContainer<?> POSTGRES = new GenericContainer<>("postgres:17-alpine")
        .withEnv("POSTGRES_DB", "member")
        .withEnv("POSTGRES_USER", "member")
        .withEnv("POSTGRES_PASSWORD", "member-test")
        .withExposedPorts(5432)
        .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2));

    @MockitoSpyBean(name = "kafkaTemplate")
    private KafkaTemplate<?, ?> kafkaTemplateSpy;

    @Autowired
    private KafkaTemplate<Object, Object> kafka;

    @MockitoSpyBean
    private MemberProfileCreationRepository repository;

    @MockitoSpyBean
    private MemberProfileCreationListener listener;

    @Autowired
    private ConsumerFactory<String, String> consumers;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MemberProfileCreationService profiles;

    @Autowired
    private TransactionTemplate transaction;

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry properties) {
        POSTGRES.start();
        properties.add("spring.datasource.url", () ->
            "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/member"
        );
        properties.add("spring.datasource.username", () -> "member");
        properties.add("spring.datasource.password", () -> "member-test");
    }

    @AfterAll
    static void stopPostgres() {
        POSTGRES.stop();
    }

    @Test
    void reportsPendingUntilTheProfileEventIsConsumed() throws Exception {
        long userId = 710;
        mockAccessToken("member-access", userId, "USER");
        Instant requestedAt = Instant.now();
        mvc.perform(get(READINESS).header("Authorization", "Bearer member-access"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("$.resultCode").value("SUCCESS"))
            .andExpect(jsonPath("$.httpCode").value(200))
            .andExpect(jsonPath("$.message").value("프로필 준비 상태를 조회했습니다."))
            .andExpect(jsonPath("$.errCode").value(nullValue()))
            .andExpect(jsonPath("$.errCodeMsg").value(nullValue()))
            .andExpect(jsonPath("$.data.ready").value(false))
            .andExpect(result -> {
                String timestamp = JsonPath.read(result.getResponse().getContentAsString(), "$.timestamp");
                assertThat(timestamp).endsWith("Z");
                assertThat(Instant.parse(timestamp)).isBetween(requestedAt, Instant.now());
            });

        send(711, userId, 1);
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() ->
            mvc.perform(get(READINESS).header("Authorization", "Bearer member-access").param("userId", "999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.ready").value(true)));
    }

    @Test
    void reportsReadyForAdminWithoutAProfileAndRejectsAnonymousRequests() throws Exception {
        mockAccessToken("admin-access", 720, "ADMIN");
        mvc.perform(get(READINESS).header("Authorization", "Bearer admin-access"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.ready").value(true));
        mvc.perform(get(READINESS))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.resultCode").value("ERROR"))
            .andExpect(jsonPath("$.httpCode").value(401))
            .andExpect(jsonPath("$.errCode").value("UNAUTHORIZED"))
            .andExpect(jsonPath("$.errCodeMsg").value("로그인이 필요합니다."))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
    }

    @Test
    void onlyTheV1ReadinessRouteIsMapped() throws Exception {
        String unversionedReadiness = "/api/members/me/profile-readiness";
        assertThat(requestMappings.getHandlerMethods().keySet())
            .flatExtracting(RequestMappingInfo::getPatternValues)
            .contains(READINESS)
            .doesNotContain(unversionedReadiness);

        mockAccessToken("unversioned-member-access", 725, "USER");
        mvc.perform(get(unversionedReadiness).header("Authorization", "Bearer unversioned-member-access"))
            .andExpect(status().isForbidden());
    }

    private void mockAccessToken(String token, long userId, String role) {
        when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
            .header("alg", "RS256")
            .subject(Long.toString(userId))
            .claim("role", role)
            .build());
    }

    @Test
    void createsActiveProfileFromV1AuthEvent() throws Exception {
        sendRecord("102", """
            {"occurred_at":"2027-01-01T00:00:00Z","schema_version":1,"nickname":"테스트사용자","event_id":202,"userId":102}
            """);

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            var profile = jdbc.queryForMap(
                "SELECT nickname, profile_image_id FROM member_profiles WHERE user_id = ?", 102L);
            assertThat(profile)
                .containsEntry("nickname", "테스트사용자")
                .containsEntry("profile_image_id", 42L);
            assertThat(profileStatus(102L)).isEqualTo("ACTIVE");
            assertThat(eventCount(202)).isOne();
        });
    }

    @Test
    void repeatedEventsDoNotCreateAnotherProfileOrOverwriteItsStatus() throws Exception {
        long eventId = Long.MAX_VALUE;
        long userId = Long.MAX_VALUE;
        send(eventId, userId, 1);
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() ->
            assertThat(profileStatus(userId)).isEqualTo("ACTIVE")
        );

        jdbc.update("UPDATE member_profiles SET account_status = 'SUSPENDED' WHERE user_id = ?", userId);
        long otherUserId = 111;
        long secondEventId = 112;
        send(eventId, userId, 1);
        send(eventId, otherUserId, 1);
        send(secondEventId, userId, 1);
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> assertThat(eventCount(secondEventId)).isOne());

        assertThat(profileCount(userId)).isOne();
        assertThat(profileCount(otherUserId)).isZero();
        assertThat(profileStatus(userId)).isEqualTo("SUSPENDED");
        assertThat(eventCount(eventId)).isOne();
    }

    @ParameterizedTest
    @CsvSource({"241, 1,", "242, 2, 면접연습생", "243, 1, 가"})
    void invalidEventsGoToDltWithoutRetry(long eventId, int version, String nickname) throws Exception {
        long userId = eventId + 10;
        long subsequentEventId = eventId + 20;
        String key = Long.toString(userId);
        String nicknameField = nickname == null ? "" : ", \"nickname\": \"%s\"".formatted(nickname);
        String payload = """
            {"event_id":%d,"schema_version":%d,"occurred_at":"2027-01-01T00:00:00Z","userId":%d%s}
            """.formatted(eventId, version, userId, nicknameField);
        long deadLetterOffset = deadLetterEndOffset();
        sendRecord(key, payload);
        send(subsequentEventId, userId + 20, 1);

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() ->
            assertThat(eventCount(subsequentEventId)).isOne()
        );
        assertDeadLetter(deadLetterOffset, eventId, userId);
        verify(listener).onProfileCreationRequested(payload, key);
        assertThat(profileCount(userId)).isZero();
        assertThat(eventCount(eventId)).isZero();
    }

    @Test
    void temporaryDatabaseFailureRetriesBeyondTheDefaultLimitAndRecovers() throws Exception {
        long eventId = 501;
        long userId = 502;
        long deadLetterOffset = deadLetterEndOffset();
        var failures = new AtomicInteger();
        doAnswer(invocation -> {
            failures.incrementAndGet();
            throw new DataAccessResourceFailureException("Member DB temporarily unavailable");
        }).when(repository).insertProfileIfAbsent(userId, "면접연습생", 42L, "ACTIVE");

        try {
            send(eventId, userId, 1);
            await().atMost(Duration.ofSeconds(15)).until(() -> failures.get() >= 4);
            assertThat(eventCount(eventId)).isZero();
            assertThat(profileCount(userId)).isZero();
        } finally {
            reset(repository);
        }

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(eventCount(eventId)).isOne();
            assertThat(profileCount(userId)).isOne();
        });
        assertThat(deadLetterEndOffset()).isEqualTo(deadLetterOffset);
    }

    @Test
    void failedDeadLetterPublishKeepsSourceOffsetUntilRecovery() throws Exception {
        long deadLetterOffset = deadLetterEndOffset();
        var deadLetterUnavailable = new AtomicBoolean(true);
        var failedPublishes = new AtomicInteger();
        doAnswer(invocation -> {
            if (deadLetterUnavailable.get()) {
                failedPublishes.incrementAndGet();
                return CompletableFuture.failedFuture(new TimeoutException("DLT temporarily unavailable"));
            }
            return invocation.callRealMethod();
        }).when(kafka).send(argThat((ProducerRecord<Object, Object> record) ->
            record != null && DLT.topic().equals(record.topic())
        ));

        try (var observer = consumers.createConsumer(CONSUMER_GROUP)) {
            long previousCommit = send(601, 602, 1) + 1;
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(committedSourceOffset(observer)).isEqualTo(previousCommit)
            );
            long followingCommit;
            try {
                assertThat(send(603, 604, 2)).isEqualTo(previousCommit);
                followingCommit = send(605, 606, 1) + 1;
                await().atMost(Duration.ofSeconds(15)).until(() -> failedPublishes.get() >= 2);
                assertThat(committedSourceOffset(observer)).isEqualTo(previousCommit);
                assertThat(profileCount(606)).isZero();
                assertThat(deadLetterEndOffset()).isEqualTo(deadLetterOffset);
            } finally {
                deadLetterUnavailable.set(false);
            }

            assertDeadLetter(deadLetterOffset, 603, 604);
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(committedSourceOffset(observer)).isEqualTo(followingCommit)
            );
            assertThat(eventCount(603)).isZero();
            assertThat(profileCount(604)).isZero();
            assertThat(eventCount(605)).isOne();
            assertThat(profileCount(606)).isOne();
        }
    }

    private long committedSourceOffset(Consumer<String, String> observer) {
        var committed = observer.committed(Set.of(SOURCE), Duration.ofSeconds(3)).get(SOURCE);
        return committed == null ? -1 : committed.offset();
    }

    private long deadLetterEndOffset() {
        try (var consumer = consumers.createConsumer("member-dlt-test")) {
            return consumer.endOffsets(List.of(DLT), Duration.ofSeconds(5)).get(DLT);
        }
    }

    private void assertDeadLetter(long offset, long eventId, long userId) {
        try (var consumer = consumers.createConsumer("member-dlt-test")) {
            consumer.assign(List.of(DLT));
            consumer.seek(DLT, offset);
            var deadLetter = KafkaTestUtils.getSingleRecord(consumer, DLT.topic(), Duration.ofSeconds(10));
            assertThat(deadLetter.key()).isEqualTo(Long.toString(userId));
            assertThat(deadLetter.value()).contains(Long.toString(eventId));
        }
    }

    @Test
    void concurrentRequestsForSameUserCreateOneProfile() throws Exception {
        long userId = 301;
        long firstEventId = 302;
        long secondEventId = 303;
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfterStart(start, firstEventId, userId));
            var second = executor.submit(() -> createAfterStart(start, secondEventId, userId));
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }

        assertThat(profileCount(userId)).isOne();
        assertThat(eventCount(firstEventId)).isOne();
        assertThat(eventCount(secondEventId)).isOne();
    }

    @Test
    void rollbackLetsTheSameEventBeProcessedAgain() {
        long eventId = 401;
        long userId = 402;

        transaction.executeWithoutResult(status -> {
            profiles.createProfile(eventId, userId, "면접연습생");
            status.setRollbackOnly();
        });

        assertThat(eventCount(eventId)).isZero();
        assertThat(profileCount(userId)).isZero();
        profiles.createProfile(eventId, userId, "면접연습생");
        assertThat(eventCount(eventId)).isOne();
        assertThat(profileCount(userId)).isOne();
    }

    private Void createAfterStart(CountDownLatch start, long eventId, long userId) throws InterruptedException {
        start.await();
        profiles.createProfile(eventId, userId, "면접연습생");
        return null;
    }

    private long send(long eventId, long userId, int version) throws Exception {
        String payload = """
            {
              "event_id": %d,
              "schema_version": %d,
              "occurred_at": "2026-12-30T10:00:00Z",
              "userId": %d,
              "nickname": "면접연습생"
            }
            """.formatted(eventId, version, userId);
        return sendRecord(Long.toString(userId), payload);
    }

    private long sendRecord(String key, String payload) throws Exception {
        return kafka.send(SOURCE.topic(), key, payload)
            .get(10, TimeUnit.SECONDS)
            .getRecordMetadata()
            .offset();
    }

    private Integer eventCount(long eventId) {
        return jdbc.queryForObject(
            "SELECT count(*) FROM member_profile_creation_events WHERE event_id = ?", Integer.class, eventId
        );
    }

    private Integer profileCount(long userId) {
        return jdbc.queryForObject("SELECT count(*) FROM member_profiles WHERE user_id = ?", Integer.class, userId);
    }

    private String profileStatus(long userId) {
        return jdbc.query(
            "SELECT account_status FROM member_profiles WHERE user_id = ?",
            result -> result.next() ? result.getString("account_status") : null,
            userId
        );
    }
}
