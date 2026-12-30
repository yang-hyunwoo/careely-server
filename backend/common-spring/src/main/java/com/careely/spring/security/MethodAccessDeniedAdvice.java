package com.careely.spring.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;

/**
 * MVC 실행 중 발생한 메서드 인가 실패를 공통 보안 응답으로 반환한다.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public final class MethodAccessDeniedAdvice {

    private final ServletSecurityErrorHandler errorHandler;

    public MethodAccessDeniedAdvice(ServletSecurityErrorHandler errorHandler) {
        this.errorHandler = errorHandler;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public void handleMethodAccessDenied(
        HttpServletRequest request,
        HttpServletResponse response,
        AccessDeniedException exception
    ) throws IOException, ServletException {
        errorHandler.handle(request, response, exception);
    }
}
