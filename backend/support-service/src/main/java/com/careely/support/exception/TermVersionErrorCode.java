package com.careely.support.exception;

import com.careely.spring.error.ApiErrorCode;

/** 약관 초안 변경 요청이 현재 버전 상태와 충돌했을 때 반환하는 오류다. */
enum TermVersionErrorCode implements ApiErrorCode {

    TERM_VERSION_NOT_DRAFT("게시 전 초안만 게시할 수 있습니다."),
    TERM_VERSION_BEHIND_CURRENT("현재 게시 중인 버전보다 낮은 버전은 게시할 수 없습니다."),
    TERM_DRAFT_EDIT_CONFLICT("게시 전 초안만 수정할 수 있습니다."),
    TERM_DRAFT_DISCARD_CONFLICT("게시 전 초안만 폐기할 수 있습니다.");

    private final String message;

    TermVersionErrorCode(String message) {
        this.message = message;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public int httpStatus() {
        return 409;
    }
}
