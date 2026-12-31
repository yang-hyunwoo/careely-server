package com.careely.community.security;

import com.careely.spring.error.ApiErrorCode;

/**
 * Auth 장애로 현재 관리자 권한을 확인할 수 없을 때 반환한다.
 */
enum AdminAuthorizationErrorCode implements ApiErrorCode {

    AUTH_ACCOUNT_CHECK_UNAVAILABLE;

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return "현재 관리자 권한을 확인할 수 없습니다. 잠시 후 다시 시도해 주세요.";
    }

    @Override
    public int httpStatus() {
        return 503;
    }
}
