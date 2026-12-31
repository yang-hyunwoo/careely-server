package com.careely.auth.domain;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Auth에서 커밋한 Member 프로필 생성 요청과 발행 상태를 보관한다.
 */
@Entity
@Table(name = "event_outbox")
public class MemberProfileCreationRequested {

    public static final String EVENT_TYPE = "MemberProfileCreationRequested";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    @Accessors(fluent = true)
    private Long id;

    @Column(nullable = false, length = 40)
    private String aggregateType = "AUTH_ACCOUNT";

    @Column(nullable = false)
    private long aggregateId;

    @Column(nullable = false, length = 80)
    private String eventType = EVENT_TYPE;

    @Column(nullable = false)
    private short schemaVersion = 1;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> payloadJson;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    private Instant publishedAt;

    protected MemberProfileCreationRequested() {
    }

    public MemberProfileCreationRequested(long userId, String nickname, Instant createdAt) {
        this.aggregateId = userId;
        this.createdAt = createdAt;
        this.nextAttemptAt = createdAt;
        this.payloadJson = Map.of("userId", userId, "nickname", nickname);
    }

    public String partitionKey() {
        return Long.toString(aggregateId);
    }

    public Map<String, Object> eventPayload() {
        var event = new HashMap<String, Object>(Map.of(
                "event_id", id,
                "schema_version", schemaVersion,
                "occurred_at", createdAt.toString(),
                "userId", payloadJson.get("userId")));
        if (payloadJson.containsKey("nickname")) {
            event.put("nickname", payloadJson.get("nickname"));
        }
        return event;
    }
}
