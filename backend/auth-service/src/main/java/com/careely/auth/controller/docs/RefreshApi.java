package com.careely.auth.controller.docs;

import com.careely.auth.dto.request.RefreshRequest;
import com.careely.auth.dto.response.TokenResponse;
import com.careely.auth.dto.response.WebTokenResponse;
import com.careely.spring.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

/**
 * 앱·웹 Refresh 회전 API 계약이다.
 */
@Tag(name = "AUTH 토큰 재발급")
public interface RefreshApi {

    @Operation(summary = "앱 토큰 재발급", description = "Refresh JWT를 소비하고 새 Access·Refresh JWT를 반환합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                useReturnTypeSchema = true, description = "토큰 재발급 성공"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력 검증 실패"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "유효하지 않은 Refresh JWT"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "비활성 계정")
    })
    ResponseEntity<ApiResponse<TokenResponse>> refreshAppTokens(RefreshRequest request);

    @Operation(summary = "웹 토큰 재발급", description = "Refresh 쿠키를 검증하고 새 Refresh JWT를 HttpOnly 쿠키로 전달합니다.")
    @Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "CSRF 발급 응답의 토큰")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                useReturnTypeSchema = true, description = "토큰 재발급 성공",
                headers = @Header(name = "Set-Cookie", description = "새 HttpOnly Refresh 쿠키")),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Refresh 쿠키 누락 또는 무효"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "CSRF 실패 또는 비활성 계정")
    })
    ResponseEntity<ApiResponse<WebTokenResponse>> refreshWebTokens(
            @Parameter(hidden = true) String refreshToken,
            @Parameter(hidden = true) String secureRefreshToken
    );
}
