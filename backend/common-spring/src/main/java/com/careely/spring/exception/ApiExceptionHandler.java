package com.careely.spring.exception;

import com.careely.jpa.pagination.InvalidPageRequestException;
import com.careely.spring.dto.response.ApiResponse;
import com.careely.spring.dto.response.FieldViolation;
import com.careely.spring.error.ApiErrorCode;
import com.careely.spring.error.enums.CommonApiErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * MVC 요청 실패를 Careely 공통 응답으로 변환한다.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleApiException(ApiException exception) {
        ApiErrorCode errorCode = exception.getErrorCode();
        return ResponseEntity.status(errorCode.httpStatus()).body(ApiResponse.error(errorCode, null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<List<FieldViolation>>> handleInvalidRequest(
        MethodArgumentNotValidException exception
    ) {
        List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(ApiResponse.error(CommonApiErrorCode.INVALID_REQUEST, violations));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, InvalidPageRequestException.class})
    public ResponseEntity<ApiResponse<Void>> handleUnreadableRequest() {
        return ResponseEntity.badRequest().body(ApiResponse.error(CommonApiErrorCode.INVALID_REQUEST, null));
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleNotFound() {
        return ResponseEntity.status(404).body(ApiResponse.error(CommonApiErrorCode.NOT_FOUND, null));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(
        HttpRequestMethodNotSupportedException exception
    ) {
        return ResponseEntity.status(405)
                .headers(exception.getHeaders())
                .body(ApiResponse.error(CommonApiErrorCode.METHOD_NOT_ALLOWED, null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(Exception exception) {
        if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(errorResponse.getStatusCode())
                    .headers(errorResponse.getHeaders())
                    .body(ApiResponse.error(CommonApiErrorCode.INVALID_REQUEST, null));
        }
        log.error("Unexpected API exception of type {}", exception.getClass().getName());
        return ResponseEntity.internalServerError().body(ApiResponse.error(CommonApiErrorCode.INTERNAL_ERROR, null));
    }
}
