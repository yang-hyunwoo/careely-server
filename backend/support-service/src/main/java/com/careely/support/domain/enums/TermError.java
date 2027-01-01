package com.careely.support.domain.enums;

/** 약관 버전의 상태 또는 본문이 허용하지 않는 도메인 동작이다. */
public enum TermError {
    PUBLISH_REQUIRES_DRAFT,
    PUBLISH_REQUIRES_BODY,
    EDIT_REQUIRES_DRAFT,
    DISCARD_REQUIRES_DRAFT
}
