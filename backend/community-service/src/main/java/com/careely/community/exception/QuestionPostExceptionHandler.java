package com.careely.community.exception;

import com.careely.community.domain.QuestionPostStateException;
import com.careely.spring.dto.response.ApiResponse;
import com.careely.spring.error.ApiErrorCode;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 게시글의 상태 전이 실패를 HTTP 409 응답으로 변환한다.
 */
@Order(-1)
@RestControllerAdvice
public class QuestionPostExceptionHandler {

    private static final ApiErrorCode STATE_CONFLICT = new ApiErrorCode() {
        @Override
        public String code() {
            return "QUESTION_POST_STATE_CONFLICT";
        }

        @Override
        public String message() {
            return "현재 게시글 상태 또는 내용으로 요청을 처리할 수 없습니다.";
        }

        @Override
        public int httpStatus() {
            return 409;
        }
    };

    @ExceptionHandler(QuestionPostStateException.class)
    public ResponseEntity<ApiResponse<Void>> handleStateConflict() {
        return ResponseEntity.status(STATE_CONFLICT.httpStatus()).body(ApiResponse.error(STATE_CONFLICT, null));
    }
}
