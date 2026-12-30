package com.careely.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 웹 로그인 요청에 필요한 CSRF 헤더와 토큰을 반환한다.
 */
@Schema(description = "웹 요청 CSRF 토큰")
public record CsrfResponse(
        @Schema(description = "XOR 마스킹된 CSRF 토큰", accessMode = Schema.AccessMode.READ_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String token,
        @Schema(description = "요청에 사용할 CSRF 헤더 이름", example = "X-XSRF-TOKEN",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String headerName
) {
    @Override
    public String toString() {
        return "CsrfResponse[REDACTED]";
    }
}
