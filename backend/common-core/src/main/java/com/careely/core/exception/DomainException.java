package com.careely.core.exception;

import java.util.Objects;

/**
 * 도메인 규칙 위반 사유를 전달한다.
 */
public class DomainException extends RuntimeException {

    private final Enum<?> reason;

    public DomainException(Enum<?> reason) {
        super(Objects.requireNonNull(reason, "reason").name());
        this.reason = reason;
    }

    public Enum<?> reason() {
        return reason;
    }
}
