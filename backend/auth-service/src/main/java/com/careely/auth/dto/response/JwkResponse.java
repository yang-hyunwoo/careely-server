package com.careely.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * RS256 서명 검증에 사용할 RSA 공개키다.
 */
@Schema(description = "RSA 공개키의 JWK 표현")
public record JwkResponse(
        @Schema(description = "키 유형", example = "RSA", requiredMode = Schema.RequiredMode.REQUIRED)
        String kty,
        @Schema(description = "키 식별자", example = "careely-auth-2026-01", requiredMode = Schema.RequiredMode.REQUIRED)
        String kid,
        @Schema(description = "키 용도", example = "sig", requiredMode = Schema.RequiredMode.REQUIRED)
        String use,
        @Schema(description = "서명 알고리즘", example = "RS256", requiredMode = Schema.RequiredMode.REQUIRED)
        String alg,
        @Schema(description = "RSA modulus, Base64URL 인코딩", requiredMode = Schema.RequiredMode.REQUIRED)
        String n,
        @Schema(description = "RSA exponent, Base64URL 인코딩", requiredMode = Schema.RequiredMode.REQUIRED)
        String e
) {
}
