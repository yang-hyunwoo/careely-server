package com.careely.auth.service;

import com.careely.spring.exception.ApiException;

/**
 * 폐기를 커밋한 뒤 재로그인 응답을 반환할 재사용 판정이다.
 */
class RefreshTokenReuseException extends ApiException {

    RefreshTokenReuseException() {
        super(AuthErrorCode.INVALID_REFRESH_TOKEN);
    }
}
