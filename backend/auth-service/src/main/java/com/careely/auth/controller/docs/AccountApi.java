package com.careely.auth.controller.docs;

import com.careely.auth.dto.request.RegisterRequest;
import com.careely.auth.dto.response.CurrentAccountResponse;
import com.careely.auth.dto.response.RegisterResponse;
import com.careely.auth.dto.response.RegistrationConsentResponse;
import com.careely.auth.token.AuthenticatedAccountJwt;
import com.careely.spring.dto.response.Response;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;

/**
 * 이메일 회원가입과 인증된 본인 계정 조회의 API 계약이다.
 */
@Tag(name = "AUTH 계정")
public interface AccountApi {

    @Operation(summary = "내 인증 계정 조회", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true,
                description = "인증 계정의 ID, 이메일과 현재 역할"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "Access JWT 누락·만료 또는 현재 계정의 인증 상태와 불일치")
    })
    ResponseEntity<Response<CurrentAccountResponse>> getCurrentAccount(
        @Parameter(hidden = true) AuthenticatedAccountJwt account
    );

    @Operation(summary = "가입 필수 동의 조회")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true,
                description = "가입 필수 동의의 현재 버전과 정제된 HTML 본문"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
                description = "가입 필수 동의를 제공할 수 없음")
    })
    ResponseEntity<Response<List<RegistrationConsentResponse>>> getRegistrationConsents();

    @Operation(summary = "이메일 회원가입", description = "인증 계정과 약관 동의를 저장하고 Member 프로필 생성을 요청합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", useReturnTypeSchema = true,
                description = "계정 생성 완료"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "회원가입 입력 오류"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이메일·닉네임 중복 또는 가입 동의 버전 변경(CONSENT_VERSION_CHANGED)"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "현재 필수 동의 버전을 확인할 수 없음")
    })
    ResponseEntity<Response<RegisterResponse>> registerAccount(RegisterRequest request);
}
