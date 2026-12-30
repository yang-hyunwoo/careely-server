package com.careely.auth.dto.response;

import com.careely.auth.dto.enums.MemberProfileStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 인증 계정 생성과 Member 프로필 생성 상태를 반환한다.
 */
@Schema(description = "회원가입 결과")
public record RegisterResponse(
        @Schema(description = "생성된 계정 ID", format = "int64", requiredMode = Schema.RequiredMode.REQUIRED)
        long accountId,
        @Schema(description = "응답 시점의 Member 프로필 생성 상태. 이벤트 처리 후 생성됨",
                allowableValues = "PENDING", requiredMode = Schema.RequiredMode.REQUIRED)
        MemberProfileStatus memberProfileStatus
) {
}
