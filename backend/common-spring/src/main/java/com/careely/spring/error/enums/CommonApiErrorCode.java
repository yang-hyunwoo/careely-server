package com.careely.spring.error.enums;

import com.careely.spring.error.ApiErrorCode;

/**
 * 여러 서비스에서 공유하는 HTTP 오류 코드다.
 */
public enum CommonApiErrorCode implements ApiErrorCode {

    INVALID_REQUEST("INVALID_REQUEST", "요청 내용을 확인해 주세요.", 400),
    UNAUTHORIZED("UNAUTHORIZED", "로그인이 필요합니다.", 401),
    FORBIDDEN("FORBIDDEN", "접근 권한이 없습니다.", 403),
    NOT_FOUND("NOT_FOUND", "요청한 항목을 찾을 수 없습니다.", 404),
    METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", "허용되지 않은 요청 방식입니다.", 405),
    TOO_MANY_REQUESTS("TOO_MANY_REQUESTS", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.", 429),
    INTERNAL_ERROR("INTERNAL_ERROR", "요청을 처리하지 못했습니다.", 500);

    private final String code;
    private final String message;
    private final int httpStatus;

    CommonApiErrorCode(String code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
