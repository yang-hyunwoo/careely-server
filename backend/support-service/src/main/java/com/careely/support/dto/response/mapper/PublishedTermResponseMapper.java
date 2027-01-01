package com.careely.support.dto.response.mapper;

import com.careely.support.domain.TermVersion;
import com.careely.support.dto.response.PublishedTermResponse;
import com.careely.support.security.TermBodyHtml;

/** 게시 중인 약관을 공개 응답으로 변환한다. */
public final class PublishedTermResponseMapper {

    private PublishedTermResponseMapper() {
    }

    public static PublishedTermResponse toResponse(TermVersion term) {
        return new PublishedTermResponse(term.getDocumentType(), term.getVersion(), term.getEffectiveDate(),
                TermBodyHtml.sanitize(term.getBodyHtml()));
    }
}
