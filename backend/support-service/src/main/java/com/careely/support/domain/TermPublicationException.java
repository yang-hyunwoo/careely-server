package com.careely.support.domain;

/** 약관 버전이 게시 조건을 충족하지 못했음을 나타낸다. */
public class TermPublicationException extends RuntimeException {

    private final Reason reason;

    public TermPublicationException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    /** 게시를 거부한 도메인 규칙이다. */
    public enum Reason {
        NOT_DRAFT,
        EMPTY_BODY
    }
}
