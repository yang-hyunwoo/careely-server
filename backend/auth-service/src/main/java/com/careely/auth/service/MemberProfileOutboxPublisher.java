package com.careely.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import com.careely.auth.domain.MemberProfileCreationRequested;
import com.careely.auth.repository.MemberProfileOutboxRepository;
import com.careely.common.kafka.event.KafkaTopics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 커밋된 Member 프로필 생성 요청을 Kafka로 전송하고 broker 확인 후 발행 완료를 기록한다.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "careely.auth.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class MemberProfileOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(MemberProfileOutboxPublisher.class);

    private static final Duration RETRY_DELAY = Duration.ofSeconds(30);

    private final MemberProfileOutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final Clock clock;

    public MemberProfileOutboxPublisher(
            MemberProfileOutboxRepository outbox,
            KafkaTemplate<String, String> kafka,
            ObjectMapper json,
            Clock clock
    ) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.json = json;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 1000)
    public void publishPendingRequests() {
        Instant selectedAt = clock.instant();
        var pendingEvents = outbox
                .findFirst20ByEventTypeAndStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
                        MemberProfileCreationRequested.EVENT_TYPE, "PENDING", selectedAt);
        for (MemberProfileCreationRequested event : pendingEvents) {
            try {
                kafka.send(KafkaTopics.MEMBER_PROFILE_CREATION_REQUESTED, event.partitionKey(),
                                json.writeValueAsString(event.eventPayload()))
                        .get(10, TimeUnit.SECONDS);
                outbox.markPublished(event.id(), clock.instant());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                log.warn("Member profile event publish failed. eventId={}, errorType={}",
                        event.id(), exception.getClass().getSimpleName());
                outbox.scheduleRetry(event.id(), selectedAt, clock.instant().plus(RETRY_DELAY));
            }
        }
    }
}
