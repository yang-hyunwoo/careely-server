package com.careely.jpa.pagination;

/** 페이지 번호, 크기 또는 오프셋이 허용 범위를 벗어났음을 나타낸다. */
public final class InvalidPageRequestException extends IllegalArgumentException {

    InvalidPageRequestException() {
        super("Page number, size or offset is outside the supported range");
    }
}
