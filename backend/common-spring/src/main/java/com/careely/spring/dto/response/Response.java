package com.careely.spring.dto.response;

import com.careely.spring.error.ApiErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** HTTP 상태와 JSON 본문을 함께 생성하는 공통 API 응답이다. */
@Schema(description = "API 공통 응답")
public record Response<T>(
    @Schema(description = "처리 결과", allowableValues = {"SUCCESS", "ERROR"}, example = "SUCCESS")
    String resultCode,
    @Schema(description = "HTTP 상태 코드", example = "200")
    int httpCode,
    @Schema(description = "사용자에게 표시할 메시지")
    String message,
    @Schema(description = "오류 식별 코드", example = "INVALID_REQUEST")
    String errCode,
    @Schema(description = "오류 코드에 해당하는 기본 메시지")
    String errCodeMsg,
    @Schema(description = "응답 데이터 또는 필드 검증 오류 목록")
    T data,
    @Schema(description = "응답 생성 시각(UTC)", type = "string", format = "date-time")
    Instant timestamp
) {

    @JsonProperty("errorCode")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "전환 기간에 제공하는 기존 오류 코드", deprecated = true, example = "INVALID_REQUEST")
    public String errorCode() {
        return errCode;
    }

    public static <T> ResponseEntity<Response<T>> ok(String message, T data) {
        return success(HttpStatus.OK, message, data);
    }

    public static <T> ResponseEntity<Response<T>> ok(HttpHeaders headers, String message, T data) {
        return success(HttpStatus.OK, headers, message, data);
    }

    public static <T> ResponseEntity<Response<T>> create(String message, T data) {
        return success(HttpStatus.CREATED, message, data);
    }

    public static <T> ResponseEntity<Response<T>> accepted(String message, T data) {
        return success(HttpStatus.ACCEPTED, message, data);
    }

    public static <T> ResponseEntity<Response<T>> update(String message, T data) {
        return success(HttpStatus.OK, message, data);
    }

    public static <T> ResponseEntity<Response<T>> delete(String message, T data) {
        return success(HttpStatus.OK, message, data);
    }

    public static ResponseEntity<Void> noContent() {
        return ResponseEntity.noContent().build();
    }

    public static <T> ResponseEntity<Response<T>> error(ApiErrorCode code, T data) {
        return error(code.httpStatus(), code, data);
    }

    public static <T> ResponseEntity<Response<T>> error(int httpCode, ApiErrorCode code, T data) {
        return ResponseEntity.status(httpCode).body(errorBody(httpCode, code, data));
    }

    public static ResponseEntity<Response<List<FieldViolation>>> validationError(
        ApiErrorCode code,
        List<FieldViolation> violations
    ) {
        return error(code, violations);
    }

    public static <T> Response<T> errorBody(int httpCode, ApiErrorCode code, T data) {
        return new Response<>("ERROR", httpCode, code.message(), code.code(), code.message(), data, Instant.now());
    }

    private static <T> ResponseEntity<Response<T>> success(HttpStatus status, String message, T data) {
        return success(status, HttpHeaders.EMPTY, message, data);
    }

    private static <T> ResponseEntity<Response<T>> success(
        HttpStatus status,
        HttpHeaders headers,
        String message,
        T data
    ) {
        return ResponseEntity.status(status).headers(headers)
            .body(new Response<>("SUCCESS", status.value(), message, null, null, data, Instant.now()));
    }
}
