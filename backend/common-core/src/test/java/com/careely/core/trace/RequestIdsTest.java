package com.careely.core.trace;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 신뢰 경계에서 요청 식별자의 형식을 검사하는지 검증한다.
 */
class RequestIdsTest {

    @Test
    void preservesSingleValidId() {
        assertEquals("gateway-42", RequestIds.resolve(List.of("gateway-42")));
    }

    @Test
    void replacesInvalidDuplicateAndMissingHeaders() {
        for (List<String> headers : List.of(List.of("bad value"), List.of("one", "two"), List.<String>of())) {
            String resolved = RequestIds.resolve(headers);
            assertEquals(resolved, UUID.fromString(resolved).toString());
        }
    }
}
