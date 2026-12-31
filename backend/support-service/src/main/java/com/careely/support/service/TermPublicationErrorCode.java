package com.careely.support.service;

import com.careely.spring.error.ApiErrorCode;

/** 초안 게시 요청이 현재 버전 상태와 충돌했을 때 반환하는 오류다. */
enum TermPublicationErrorCode implements ApiErrorCode {

    TERM_VERSION_NOT_DRAFT;

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return "게시 전 초안만 게시할 수 있습니다.";
    }

    @Override
    public int httpStatus() {
        return 409;
    }
}
