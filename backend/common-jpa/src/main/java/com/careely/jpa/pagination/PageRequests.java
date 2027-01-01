package com.careely.jpa.pagination;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** JPA에서 처리할 수 있는 범위로 페이지 요청을 생성한다. */
public final class PageRequests {

    private static final int MAX_PAGE_SIZE = 100;

    private PageRequests() {
    }

    public static PageRequest of(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE || (long) page * size > Integer.MAX_VALUE) {
            throw new InvalidPageRequestException();
        }
        return PageRequest.of(page, size, sort);
    }
}
