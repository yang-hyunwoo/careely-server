package com.careely.community.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 관리자 질문 게시글 API 계약이다.
 */
@Tag(name = "관리자 질문 게시글")
public interface AdminQuestionPostApi {

    @Operation(summary = "관리자의 공개 질문 게시글 숨김", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "처리 성공")
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "현재 활성 관리자 권한이 없음")
    @ApiResponse(responseCode = "404", description = "게시글 없음")
    @ApiResponse(responseCode = "409", description = "현재 상태 또는 내용으로 처리할 수 없음")
    @ApiResponse(responseCode = "503", description = "현재 관리자 권한 확인 서비스 장애")
    ResponseEntity<Void> hideQuestionPost(@Positive Long id, @Parameter(hidden = true) Jwt jwt);
}
