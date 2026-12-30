package com.careely.spring.exception;

import com.careely.spring.error.ApiErrorCode;
import java.util.Objects;

/**
 * 서비스가 정의한 API 오류 코드를 전달하는 예외다.
 */
public class ApiException extends RuntimeException {

    private final ApiErrorCode errorCode;

    public ApiException(ApiErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode).message());
        this.errorCode = errorCode;
    }

    public ApiErrorCode getErrorCode() {
        return errorCode;
    }
}
