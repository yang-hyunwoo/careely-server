package com.careely.spring.trace;

import com.careely.core.trace.RequestIds;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Servlet 요청 ID의 응답 헤더, 내부 호출 전파, MDC 복원을 검증한다.
 */
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearRequestId() {
        MDC.remove(RequestIds.MDC_KEY);
    }

    @Test
    void forwardsRequestIdToResponseAndInternalClient() throws Exception {
        var inbound = new MockHttpServletRequest();
        inbound.addHeader(RequestIds.HEADER, "request-42");
        var outbound = new MockHttpServletResponse();
        RestClient.Builder builder = RestClient.builder()
                .requestInterceptor(new RequestIdPropagationInterceptor());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        server.expect(requestTo("http://localhost/internal"))
                .andExpect(header(RequestIds.HEADER, "request-42"))
                .andRespond(withSuccess());

        filter.doFilter(inbound, outbound, (request, response) -> {
            assertEquals("request-42", MDC.get(RequestIds.MDC_KEY));
            client.get().uri("http://localhost/internal").retrieve().toBodilessEntity();
        });

        server.verify();
        assertEquals("request-42", outbound.getHeader(RequestIds.HEADER));
        assertNull(MDC.get(RequestIds.MDC_KEY));
    }

    @Test
    void restoresPreviousMdcValueWhenRequestFails() {
        MDC.put(RequestIds.MDC_KEY, "previous-request");
        var inbound = new MockHttpServletRequest();
        inbound.addHeader(RequestIds.HEADER, "failed-request");
        var outbound = new MockHttpServletResponse();

        assertThrows(ServletException.class, () -> filter.doFilter(inbound, outbound, (request, response) -> {
            assertEquals("failed-request", MDC.get(RequestIds.MDC_KEY));
            throw new ServletException("Test filter chain failure");
        }));

        assertEquals("failed-request", outbound.getHeader(RequestIds.HEADER));
        assertEquals("previous-request", MDC.get(RequestIds.MDC_KEY));
    }
}
