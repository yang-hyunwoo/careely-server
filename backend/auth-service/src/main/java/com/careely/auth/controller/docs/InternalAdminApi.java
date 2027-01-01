package com.careely.auth.controller.docs;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ResponseEntity;

/** 내부 서비스 전용 현재 관리자 인가 계약이다. */
@Hidden
public interface InternalAdminApi {

    @Operation(summary = "현재 활성 관리자 확인", description = "내부 서비스 토큰과 관리자 Access JWT가 필요합니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "현재 활성 관리자")
    @ApiResponse(responseCode = "401", description = "내부 서비스 토큰 또는 Access JWT 인증 실패")
    @ApiResponse(responseCode = "403", description = "관리자 권한 필요")
    ResponseEntity<Void> verifyCurrentAdmin();
}
