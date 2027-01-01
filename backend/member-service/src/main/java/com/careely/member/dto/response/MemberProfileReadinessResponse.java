package com.careely.member.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 로그인한 계정이 프로필 생성 대기 없이 진행할 수 있는지 나타낸다.
 */
@Schema(description = "프로필 준비 상태")
public record MemberProfileReadinessResponse(
    @Schema(description = "프로필이 생성되었거나 관리자 계정이면 true", requiredMode = Schema.RequiredMode.REQUIRED)
    boolean ready
) {
}
