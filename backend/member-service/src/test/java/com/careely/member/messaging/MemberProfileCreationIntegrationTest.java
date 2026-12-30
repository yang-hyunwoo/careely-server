package com.careely.member.messaging;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.careely.member.service.MemberProfileCreationService;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import static com.careely.member.messaging.MemberProfileCreationListener.TOPIC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Kafka 수신부터 PostgreSQL의 이벤트 및 프로필 중복 방지와 트랜잭션까지 검증한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EmbeddedKafka(partitions = 1, topics = {TOPIC, TOPIC + ".DLT"})
@DirtiesContext
class MemberProfileCreationIntegrationTest {

    private static final GenericContainer<?> POSTGRES = new GenericContainer<>("postgres:17-alpine")
        .withEnv("POSTGRES_DB", "member")
        .withEnv("POSTGRES_USER", "member")
        .withEnv("POSTGRES_PASSWORD", "member-test")
        .withExposedPorts(5432)
        .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2));

    @Autowired
    private KafkaTemplate<String, String> kafka;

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
    void repeatedEventsDoNotCreateAnotherProfileOrOverwriteItsStatus() throws Exception {
        long eventId = Long.MAX_VALUE;
        long userId = Long.MAX_VALUE;
        send(eventId, userId, 1);
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() ->
            assertThat(profileStatus(userId)).isEqualTo("ACTIVE")
        );

        jdbc.update("UPDATE member_profiles SET account_status = 'SUSPENDED' WHERE user_id = ?", userId);
        long otherUserId = 101;
        long secondEventId = 102;
        send(eventId, userId, 1);
        send(eventId, otherUserId, 1);
        send(secondEventId, userId, 1);
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> assertThat(eventCount(secondEventId)).isOne());

        assertThat(profileCount(userId)).isOne();
        assertThat(profileCount(otherUserId)).isZero();
        assertThat(profileStatus(userId)).isEqualTo("SUSPENDED");
        assertThat(eventCount(eventId)).isOne();
    }

    @Test
    void unsupportedVersionDoesNotCreateProfileAndConsumerContinues() throws Exception {
        long eventId = 201;
        long userId = 202;
        long subsequentEventId = 203;
        send(eventId, userId, 2);
        send(subsequentEventId, 204, 1);

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() ->
            assertThat(eventCount(subsequentEventId)).isOne()
        );
        var partition = new TopicPartition(TOPIC + ".DLT", 0);
        try (var consumer = consumers.createConsumer("member-dlt-test")) {
            consumer.assign(List.of(partition));
            consumer.seek(partition, 0);
            var deadLetter = KafkaTestUtils.getSingleRecord(consumer, partition.topic(), Duration.ofSeconds(10));
            assertThat(deadLetter.key()).isEqualTo(Long.toString(userId));
            assertThat(deadLetter.value()).contains(Long.toString(eventId));
        }
        assertThat(profileCount(userId)).isZero();
        assertThat(eventCount(eventId)).isZero();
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
            profiles.createProfile(eventId, userId);
            status.setRollbackOnly();
        });

        assertThat(eventCount(eventId)).isZero();
        assertThat(profileCount(userId)).isZero();
        profiles.createProfile(eventId, userId);
        assertThat(eventCount(eventId)).isOne();
        assertThat(profileCount(userId)).isOne();
    }

    private Void createAfterStart(CountDownLatch start, long eventId, long userId) throws InterruptedException {
        start.await();
        profiles.createProfile(eventId, userId);
        return null;
    }

    private void send(long eventId, long userId, int version) throws Exception {
        String payload = """
            {
              "event_id": %d,
              "schema_version": %d,
              "occurred_at": "2026-12-30T10:00:00Z",
              "userId": %d
            }
            """.formatted(eventId, version, userId);
        kafka.send(TOPIC, Long.toString(userId), payload).get(10, TimeUnit.SECONDS);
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
