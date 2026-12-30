package com.careely.spring.trace;

import com.careely.core.trace.RequestIds;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

/**
 * MVC 요청과 응답 및 로그에 같은 요청 ID를 부여한다.
 */
public final class RequestIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        String requestId = RequestIds.resolve(Collections.list(request.getHeaders(RequestIds.HEADER)));
        String previousId = MDC.get(RequestIds.MDC_KEY);
        MDC.put(RequestIds.MDC_KEY, requestId);
        try {
            response.setHeader(RequestIds.HEADER, requestId);
            chain.doFilter(request, response);
        } finally {
            if (previousId == null) {
                MDC.remove(RequestIds.MDC_KEY);
            } else {
                MDC.put(RequestIds.MDC_KEY, previousId);
            }
        }
    }
}
