package com.careely.auth.security;

import com.careely.security.internal.InternalServiceToken;
import com.careely.spring.security.ServletSecurityErrorHandler;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/** Auth 내부 경로에 서비스 토큰이 하나만 제공됐는지 확인한다. */
public final class InternalAuthTokenFilter extends OncePerRequestFilter {

    private final PathPatternRequestMatcher internalPaths =
            PathPatternRequestMatcher.withDefaults().matcher("/internal/auth/**");
    private final InternalServiceToken token;
    private final ServletSecurityErrorHandler errors;

    public InternalAuthTokenFilter(String configuredToken, ServletSecurityErrorHandler errors) {
        this.token = configuredToken.isEmpty() ? null : new InternalServiceToken(configuredToken);
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !internalPaths.matches(request);
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        if (token == null || !token.matches(Collections.list(request.getHeaders(InternalServiceToken.HEADER)))) {
            errors.commence(request, response, new BadCredentialsException("Invalid internal service credentials"));
            return;
        }
        chain.doFilter(request, response);
    }
}
