package com.careely.member.controller.docs;

import com.careely.member.dto.response.MemberProfileReadinessResponse;
import com.careely.spring.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * 본인 회원 프로필의 준비 상태를 조회하는 API 계약이다.
 */
@Tag(name = "Member 프로필")
public interface MemberProfileApi {

    @Operation(summary = "내 프로필 준비 상태 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true,
            description = "프로필 준비 상태"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Access JWT 인증 실패")
    })
    ResponseEntity<ApiResponse<MemberProfileReadinessResponse>> getProfileReadiness(
        @Parameter(hidden = true) JwtAuthenticationToken authentication
    );
}
