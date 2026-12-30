package com.careely.jpa.dto.response.mapper;

import com.careely.jpa.dto.response.PageDto;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * PageImpl 변환 시 응답 내용과 페이지 정보가 유지되는지 검증한다.
 */
class PageResponseMapperTest {

    @Test
    void mapsContentAndPreservesPageMetadata() {
        Page<Integer> page = new PageImpl<>(List.of(3, 4), PageRequest.of(1, 2), 5);

        PageDto<String> response = PageResponseMapper.toPageResponse(page, value -> "항목 " + value);

        assertEquals(new PageDto<>(List.of("항목 3", "항목 4"), 1, 2, 5, 3, true), response);
    }

    @Test
    void returnsEmptyContentForEmptyPage() {
        Page<String> page = Page.empty(PageRequest.of(0, 20));

        PageDto<String> response = PageResponseMapper.toPageResponse(page);

        assertEquals(List.of(), response.content());
        assertEquals(20, response.pageSize());
        assertEquals(0, response.totalElements());
        assertFalse(response.hasNext());
    }
}
