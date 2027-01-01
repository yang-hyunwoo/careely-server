package com.careely.auth.service;

import com.careely.spring.error.ApiErrorCode;

/**
 * 회원가입과 세션 인증에서 사용하는 Auth 전용 오류 코드다.
 */
public enum AuthErrorCode implements ApiErrorCode {
    INVALID_REGISTRATION("INVALID_REGISTRATION", "회원가입 입력을 확인해 주세요.", 400),
    INVALID_EMAIL("INVALID_EMAIL", "이메일 형식을 확인해 주세요.", 400),
    CONSENT_POLICY_UNAVAILABLE("CONSENT_POLICY_UNAVAILABLE", "현재 회원가입을 진행할 수 없습니다.", 503),
    CONSENT_VERSION_CHANGED("CONSENT_VERSION_CHANGED", "약관이 변경되었습니다. 새 약관을 확인하고 다시 동의해 주세요.", 409),
    DUPLICATE_EMAIL("DUPLICATE_EMAIL", "이미 등록된 이메일입니다.", 409),
    DUPLICATE_NICKNAME("DUPLICATE_NICKNAME", "이미 사용 중인 닉네임입니다.", 409),
    INVALID_CREDENTIALS("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", 401),
    LOGIN_RATE_LIMITED("LOGIN_RATE_LIMITED", "로그인 시도가 많습니다. 잠시 후 다시 시도해 주세요.", 429),
    LOGIN_LIMIT_UNAVAILABLE("LOGIN_LIMIT_UNAVAILABLE", "로그인을 일시적으로 처리할 수 없습니다.", 503),
    ACCOUNT_BLOCKED("ACCOUNT_BLOCKED", "현재 로그인할 수 없는 계정입니다.", 403),
    INVALID_REFRESH_TOKEN("INVALID_REFRESH_TOKEN", "재로그인이 필요합니다.", 401);

    private final String code;
    private final String message;
    private final int httpStatus;

    AuthErrorCode(String code, String message, int httpStatus) {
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
