package com.careely.auth.controller.docs;

import com.careely.auth.dto.response.JwksResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

/**
 * 인증 없이 조회하는 JWKS의 OpenAPI 계약이다.
 */
@Tag(name = "AUTH 공개키", description = "JWT 검증용 공개키 조회")
public interface JwksApi {

    @Operation(summary = "JWT 공개키 목록 조회", description = "인증 없이 RS256 서명 검증용 공개키를 조회합니다.")
    @ApiResponse(responseCode = "200", description = "공개키 목록",
            content = @Content(schema = @Schema(implementation = JwksResponse.class)))
    ResponseEntity<JwksResponse> getJwks();
}
