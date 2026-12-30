package com.careely.spring.dto.response;

import com.careely.spring.error.ApiErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 성공과 오류 팩터리가 공통 응답 계약을 채우는지 검증한다.
 */
class ApiResponseTest {

    @Test
    void createsSuccessResponse() {
        ApiResponse<Integer> response = ApiResponse.success("조회했습니다.", 42);

        assertEquals("SUCCESS", response.resultCode());
        assertEquals("조회했습니다.", response.message());
        assertEquals(42, response.data());
        assertNull(response.errorCode());
        assertNotNull(response.timestamp());
    }

    @Test
    void createsErrorResponseWithFieldViolations() {
        List<FieldViolation> violations = List.of(new FieldViolation("email", "이메일을 입력해 주세요."));

        ApiResponse<List<FieldViolation>> response = ApiResponse.error(new InvalidRequest(), violations);

        assertEquals("ERROR", response.resultCode());
        assertEquals("요청 값을 확인해 주세요.", response.message());
        assertEquals("INVALID_REQUEST", response.errorCode());
        assertEquals(violations, response.data());
        assertNotNull(response.timestamp());
    }

    /**
     * 응답 팩터리의 오류 코드 매핑을 검증하는 테스트용 오류다.
     */
    private record InvalidRequest() implements ApiErrorCode {

        @Override
        public String code() {
            return "INVALID_REQUEST";
        }

        @Override
        public String message() {
            return "요청 값을 확인해 주세요.";
        }

        @Override
        public int httpStatus() {
            return 400;
        }
    }
}
