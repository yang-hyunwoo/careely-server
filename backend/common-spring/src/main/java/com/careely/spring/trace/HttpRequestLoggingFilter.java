package com.careely.spring.trace;

import com.careely.core.trace.RequestIds;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

/** Servlet 요청의 상태와 처리 시간을 요청 ID와 함께 기록한다. */
public final class HttpRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}]");

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        long startedAt = System.nanoTime();
        String requestId = MDC.get(RequestIds.MDC_KEY);
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            int status = completed || response.isCommitted()
                ? response.getStatus()
                : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            log.info("requestId={} method={} path={} status={} elapsedMs={}",
                requestId, safeMetadata(request.getMethod()), path(request, status), status, elapsedMs);
        }
    }

    private static String path(HttpServletRequest request, int status) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        if (pattern == null || (status == HttpServletResponse.SC_NOT_FOUND
                && handler instanceof ResourceHttpRequestHandler)) {
            return "<unmatched>";
        }
        return safeMetadata(pattern.toString());
    }

    private static String safeMetadata(String value) {
        return CONTROL_CHARACTERS.matcher(value).replaceAll("_");
    }
}
