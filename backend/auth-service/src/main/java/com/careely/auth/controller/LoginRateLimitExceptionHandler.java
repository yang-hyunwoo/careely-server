package com.careely.auth.controller;

import com.careely.auth.service.AuthErrorCode;
import com.careely.auth.service.LoginRateLimitExceededException;
import com.careely.spring.dto.response.ApiResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 로그인 한도 초과 응답에 재시도 시간을 전달한다.
 */
@Order(0)
@RestControllerAdvice(assignableTypes = LoginController.class)
public class LoginRateLimitExceptionHandler {
    @ExceptionHandler(LoginRateLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleLoginRateLimit(LoginRateLimitExceededException exception) {
        return ResponseEntity.status(429)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
                .body(ApiResponse.error(AuthErrorCode.LOGIN_RATE_LIMITED, null));
    }
}
