package com.careely.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 앱 로그인으로 발급한 JWT를 반환한다.
 */
@Schema(description = "Access·Refresh JWT 쌍")
public record TokenResponse(
        @Schema(description = "API 호출용 Access JWT", accessMode = Schema.AccessMode.READ_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String accessToken,
        @Schema(description = "재발급용 Refresh JWT", accessMode = Schema.AccessMode.READ_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String refreshToken,
        @Schema(description = "인증 방식", example = "Bearer", requiredMode = Schema.RequiredMode.REQUIRED)
        String tokenType
) {
    @Override
    public String toString() {
        return "TokenResponse[REDACTED]";
    }
}
