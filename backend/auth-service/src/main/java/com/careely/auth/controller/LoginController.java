package com.careely.auth.controller;

import com.careely.auth.config.JwtProperties;
import com.careely.auth.controller.docs.LoginApi;
import com.careely.auth.dto.request.LoginRequest;
import com.careely.auth.dto.response.CsrfResponse;
import com.careely.auth.dto.response.TokenResponse;
import com.careely.auth.dto.response.WebTokenResponse;
import com.careely.auth.dto.response.mapper.AccountResponseMapper;
import com.careely.auth.service.AuthAccountService;
import com.careely.spring.dto.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 앱과 웹의 로그인 및 웹 CSRF 토큰 발급을 제공한다.
 */
@RestController
@RequestMapping("/api/auth")
public class LoginController implements LoginApi {

    private final AuthAccountService accounts;
    private final JwtProperties jwtProperties;
    private final boolean production;

    public LoginController(AuthAccountService accounts, JwtProperties jwtProperties, Environment environment) {
        this.accounts = accounts;
        this.jwtProperties = jwtProperties;
        this.production = environment.acceptsProfiles(Profiles.of("prod"));
    }

    @Override
    @PostMapping(value = "/app/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<TokenResponse>> loginAppAccount(@Valid @RequestBody LoginRequest request) {
        var tokens = accounts.loginAccount(request.email(), request.password());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("로그인했습니다.", AccountResponseMapper.toAppLoginResponse(tokens)));
    }

    @Override
    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<CsrfResponse>> getCsrfToken(CsrfToken token) {
        var response = new CsrfResponse(token.getToken(), token.getHeaderName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("CSRF 토큰을 발급했습니다.", response));
    }

    @Override
    @PostMapping(value = "/web/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<WebTokenResponse>> loginWebAccount(@Valid @RequestBody LoginRequest request) {
        var tokens = accounts.loginAccount(request.email(), request.password());
        String cookieName = production ? "__Host-careely-refresh" : "careely-refresh";
        var cookie = ResponseCookie.from(cookieName, tokens.refreshToken())
                .httpOnly(true)
                .secure(production)
                .sameSite(production ? "None" : "Lax")
                .path("/")
                .maxAge(jwtProperties.refreshTtl())
                .build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.success("로그인했습니다.", AccountResponseMapper.toWebLoginResponse(tokens)));
    }
}
