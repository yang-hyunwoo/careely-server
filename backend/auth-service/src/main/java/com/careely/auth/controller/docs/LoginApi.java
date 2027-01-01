package com.careely.auth.controller.docs;

import com.careely.auth.dto.request.LoginRequest;
import com.careely.auth.dto.response.CsrfResponse;
import com.careely.auth.dto.response.TokenResponse;
import com.careely.auth.dto.response.WebTokenResponse;
import com.careely.spring.dto.response.Response;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;

/**
 * 앱·웹 로그인과 웹 CSRF 발급의 공개 API 계약이다.
 */
@Tag(name = "AUTH 로그인")
public interface LoginApi {

    @Operation(summary = "앱 로그인", description = "Access 및 Refresh JWT를 본문으로 반환합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true,
                description = "로그인 성공"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력 검증 실패"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "자격 증명 불일치"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "비활성 계정"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "시도 한도 초과",
                content = @Content(schema = @Schema(implementation = Response.class)),
                headers = @Header(name = "Retry-After", description = "재시도까지 남은 초")),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "시도 제한 일시 중단")
    })
    ResponseEntity<Response<TokenResponse>> loginAppAccount(LoginRequest request);

    @Operation(summary = "웹 CSRF 토큰 발급", description = "CSRF 헤더 값과 HttpOnly CSRF 쿠키를 제공합니다.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true,
                description = "CSRF 토큰 발급 성공",
            headers = @Header(name = "Set-Cookie", description = "HttpOnly CSRF 쿠키"))
    ResponseEntity<Response<CsrfResponse>> getCsrfToken(@Parameter(hidden = true) CsrfToken token);

    @Operation(summary = "웹 로그인", description = "CSRF 쿠키와 헤더를 검증하고 Refresh JWT는 HttpOnly 쿠키로 제공합니다.")
    @Parameter(name = "X-XSRF-TOKEN", in = io.swagger.v3.oas.annotations.enums.ParameterIn.HEADER,
            required = true, description = "웹 CSRF 발급 응답의 토큰")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true,
                description = "로그인 성공",
                headers = @Header(name = "Set-Cookie", description = "HttpOnly Refresh 쿠키")),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력 검증 실패"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "자격 증명 불일치"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "CSRF 실패 또는 비활성 계정"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "시도 한도 초과",
                content = @Content(schema = @Schema(implementation = Response.class)),
                headers = @Header(name = "Retry-After", description = "재시도까지 남은 초")),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "시도 제한 일시 중단")
    })
    ResponseEntity<Response<WebTokenResponse>> loginWebAccount(LoginRequest request);
}
