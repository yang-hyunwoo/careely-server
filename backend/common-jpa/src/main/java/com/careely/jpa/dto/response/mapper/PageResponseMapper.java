package com.careely.jpa.dto.response.mapper;

import com.careely.jpa.dto.response.PageDto;
import org.springframework.data.domain.Page;

import java.util.function.Function;

/**
 * Spring Data 페이지를 공통 페이지 응답으로 변환한다.
 */
public final class PageResponseMapper {

    private PageResponseMapper() {
    }

    public static <T> PageDto<T> toPageResponse(Page<T> page) {
        return new PageDto<>(
            page.getContent(),
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages(),
            page.hasNext()
        );
    }

    public static <R, T> PageDto<T> toPageResponse(Page<R> page, Function<? super R, ? extends T> itemMapper) {
        return toPageResponse(page.map(itemMapper));
    }
}
