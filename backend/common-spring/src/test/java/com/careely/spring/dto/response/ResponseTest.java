package com.careely.spring.dto.response;

import com.careely.spring.error.enums.CommonApiErrorCode;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 공통 팩토리가 HTTP 상태와 본문의 상태를 일관되게 설정하는지 검증한다. */
class ResponseTest {

    @Test
    void buildsSuccessResponsesWithMatchingStatusAndUtcInstant() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, "demo=value; HttpOnly");
        var ok = Response.ok(headers, "조회했습니다.", "data");
        var created = Response.create("등록했습니다.", "data");
        var updated = Response.update("게시했습니다.", "data");
        var accepted = Response.accepted("접수했습니다.", "data");

        assertEquals(headers.getFirst(HttpHeaders.SET_COOKIE), ok.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertEquals(200, ok.getBody().httpCode());
        assertEquals(200, updated.getBody().httpCode());
        assertEquals(201, created.getStatusCode().value());
        assertEquals(201, created.getBody().httpCode());
        assertEquals(202, accepted.getBody().httpCode());
        assertInstanceOf(Instant.class, created.getBody().timestamp());
        assertNull(created.getBody().errCode());
        assertNull(Response.noContent().getBody());
    }

    @Test
    void preservesErrorCodeMessageAndFieldViolations() {
        var violations = List.of(new FieldViolation("name", "필수 입력 항목입니다."));
        var error = Response.validationError(CommonApiErrorCode.INVALID_REQUEST, violations);

        assertEquals(400, error.getStatusCode().value());
        assertEquals(400, error.getBody().httpCode());
        assertEquals("INVALID_REQUEST", error.getBody().errCode());
        assertEquals(CommonApiErrorCode.INVALID_REQUEST.message(), error.getBody().errCodeMsg());
        assertEquals(violations, error.getBody().data());
    }
}
