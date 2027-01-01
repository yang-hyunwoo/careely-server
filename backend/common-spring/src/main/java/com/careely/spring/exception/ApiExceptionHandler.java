package com.careely.spring.exception;

import com.careely.core.exception.DomainException;
import com.careely.jpa.pagination.InvalidPageRequestException;
import com.careely.spring.dto.response.Response;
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
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Optional;

/**
 * MVC 요청 실패를 Careely 공통 응답으로 변환한다.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final List<DomainExceptionMapper> domainExceptionMappers;

    public ApiExceptionHandler(List<DomainExceptionMapper> domainExceptionMappers) {
        this.domainExceptionMappers = List.copyOf(domainExceptionMappers);
    }

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<Response<Void>> handleDomainException(DomainException exception) {
        return domainExceptionMappers.stream()
                .map(mapper -> mapper.map(exception))
                .flatMap(Optional::stream)
                .findFirst()
                .map(errorCode -> Response.<Void>error(errorCode, null))
                .orElseGet(() -> handleUnexpectedException(exception));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Response<Void>> handleApiException(ApiException exception) {
        ApiErrorCode errorCode = exception.getErrorCode();
        return Response.error(errorCode, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Response<List<FieldViolation>>> handleInvalidRequest(
        MethodArgumentNotValidException exception
    ) {
        List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
                .toList();
        return Response.validationError(CommonApiErrorCode.INVALID_REQUEST, violations);
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class, InvalidPageRequestException.class, MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<Response<Void>> handleUnreadableRequest() {
        return Response.error(CommonApiErrorCode.INVALID_REQUEST, null);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<Response<Void>> handleNotFound() {
        return Response.error(CommonApiErrorCode.NOT_FOUND, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Response<Void>> handleMethodNotAllowed(
        HttpRequestMethodNotSupportedException exception
    ) {
        return ResponseEntity.status(405)
                .headers(exception.getHeaders())
                .body(Response.errorBody(405, CommonApiErrorCode.METHOD_NOT_ALLOWED, null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> handleUnexpectedException(Exception exception) {
        if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(errorResponse.getStatusCode())
                    .headers(errorResponse.getHeaders())
                    .body(Response.errorBody(errorResponse.getStatusCode().value(), CommonApiErrorCode.INVALID_REQUEST, null));
        }
        log.error("Unexpected API exception of type {}", exception.getClass().getName());
        return Response.error(CommonApiErrorCode.INTERNAL_ERROR, null);
    }
}
