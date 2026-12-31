package com.careely.member.messaging;

import java.time.Instant;
import java.time.format.DateTimeParseException;

import com.careely.common.kafka.event.KafkaTopics;
import com.careely.member.service.MemberProfileCreationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Auth의 Kafka 이벤트를 검증하고 회원 프로필 생성 작업으로 전달한다.
 */
@Component
public class MemberProfileCreationListener {

    private final JsonMapper jsonMapper;
    private final MemberProfileCreationService profiles;

    public MemberProfileCreationListener(JsonMapper jsonMapper, MemberProfileCreationService profiles) {
        this.jsonMapper = jsonMapper;
        this.profiles = profiles;
    }

    @KafkaListener(topics = KafkaTopics.MEMBER_PROFILE_CREATION_REQUESTED)
    public void onProfileCreationRequested(
        String payload,
        @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key
    ) {
        JsonNode event = jsonMapper.readTree(payload);
        JsonNode version = event.path("schema_version");
        if (!version.isIntegralNumber() || !version.canConvertToInt() || version.intValue() != 1) {
            throw new IllegalArgumentException("지원하지 않는 회원 프로필 생성 이벤트 버전입니다.");
        }

        long eventId = readPositiveId(event, "event_id");
        long userId = readPositiveId(event, "userId");
        if (!Long.toString(userId).equals(key)) {
            throw new IllegalArgumentException("Kafka 파티션 키가 회원 프로필 생성 이벤트의 userId와 다릅니다.");
        }
        try {
            Instant.parse(readText(event, "occurred_at"));
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("회원 프로필 생성 이벤트의 occurred_at 형식이 잘못됐습니다.", exception);
        }
        profiles.createProfile(eventId, userId, readNickname(event));
    }

    private String readNickname(JsonNode event) {
        JsonNode nickname = event.path("nickname");
        if (nickname.isMissingNode()) {
            return null;
        }
        String value = readText(event, "nickname").strip();
        if (value.length() < 2 || value.length() > 20) {
            throw new IllegalArgumentException("회원 프로필 닉네임은 2~20자여야 합니다.");
        }
        return value;
    }

    private long readPositiveId(JsonNode event, String field) {
        JsonNode value = event.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
            throw new IllegalArgumentException("회원 프로필 생성 이벤트의 식별자는 양수 BIGINT여야 합니다. " + field);
        }
        return value.longValue();
    }

    private String readText(JsonNode event, String field) {
        JsonNode value = event.path(field);
        if (!value.isString() || value.stringValue().isBlank()) {
            throw new IllegalArgumentException("회원 프로필 생성 이벤트의 필수 문자열이 누락됐습니다. " + field);
        }
        return value.stringValue();
    }
}
