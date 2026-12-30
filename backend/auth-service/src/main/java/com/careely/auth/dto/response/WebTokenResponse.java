package com.careely.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 웹 로그인으로 발급한 Access JWT를 반환한다.
 */
@Schema(description = "웹 Access JWT. Refresh JWT는 HttpOnly 쿠키로 제공")
public record WebTokenResponse(
        @Schema(description = "API 호출용 Access JWT", accessMode = Schema.AccessMode.READ_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String accessToken,
        @Schema(description = "인증 방식", example = "Bearer", requiredMode = Schema.RequiredMode.REQUIRED)
        String tokenType
) {
    @Override
    public String toString() {
        return "WebTokenResponse[REDACTED]";
    }
}
