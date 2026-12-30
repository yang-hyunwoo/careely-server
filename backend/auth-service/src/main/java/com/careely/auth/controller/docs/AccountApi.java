package com.careely.auth.controller.docs;

import com.careely.auth.dto.request.RegisterRequest;
import com.careely.auth.dto.response.RegisterResponse;
import com.careely.spring.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

/**
 * 공개 이메일 회원가입 API 계약이다.
 */
@Tag(name = "AUTH 회원가입")
public interface AccountApi {

    @Operation(summary = "이메일 회원가입", description = "인증 계정과 약관 동의를 저장하고 Member 프로필 생성을 요청합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", useReturnTypeSchema = true,
                description = "계정 생성 완료"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "회원가입 입력 오류"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이메일 중복"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "필수 동의 버전 미설정")
    })
    ResponseEntity<ApiResponse<RegisterResponse>> registerAccount(RegisterRequest request);
}
