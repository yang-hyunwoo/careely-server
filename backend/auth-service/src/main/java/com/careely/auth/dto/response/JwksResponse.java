package com.careely.auth.dto.response;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 현재 및 이전 JWT 서명 검증용 공개키 목록이다.
 */
@Schema(description = "AUTH JWT 서명 검증용 공개키 목록")
public record JwksResponse(
        @Schema(description = "현재 및 이전 JWT 서명 검증용 공개키", requiredMode = Schema.RequiredMode.REQUIRED)
        List<JwkResponse> keys
) {
}
