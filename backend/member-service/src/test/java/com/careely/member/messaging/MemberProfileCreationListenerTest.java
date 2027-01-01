package com.careely.member.messaging;

import com.careely.member.service.MemberProfileCreationService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 계약 범위를 벗어난 식별자나 파티션 키가 프로필 생성으로 이어지지 않는지 확인한다.
 */
class MemberProfileCreationListenerTest {

    private final MemberProfileCreationService profiles = mock(MemberProfileCreationService.class);
    private final MemberProfileCreationListener listener =
        new MemberProfileCreationListener(JsonMapper.builder().build(), profiles);

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "9223372036854775808", "1.0", "\"1\""})
    void rejectsInvalidIds(String invalidId) {
        assertThatExceptionOfType(InvalidMemberProfileEventException.class)
            .isThrownBy(() -> listener.onProfileCreationRequested(payload(invalidId, "1"), "1"));
        assertThatExceptionOfType(InvalidMemberProfileEventException.class)
            .isThrownBy(() -> listener.onProfileCreationRequested(payload("1", invalidId), "1"));
        verifyNoInteractions(profiles);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"2", "01"})
    void rejectsMissingOrMismatchedKey(String key) {
        assertThatExceptionOfType(InvalidMemberProfileEventException.class)
            .isThrownBy(() -> listener.onProfileCreationRequested(payload("1", "1"), key));
        verifyNoInteractions(profiles);
    }

    private String payload(String eventId, String userId) {
        return """
            {
              "event_id": %s,
              "schema_version": 1,
              "occurred_at": "2026-12-30T10:00:00Z",
              "userId": %s
            }
            """.formatted(eventId, userId);
    }
}
