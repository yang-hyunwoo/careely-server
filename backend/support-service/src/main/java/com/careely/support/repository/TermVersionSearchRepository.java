package com.careely.support.repository;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 관리자 약관 목록을 검색하고 필터가 적용된 페이지를 반환한다. */
public interface TermVersionSearchRepository {

    Page<TermVersionSummary> searchTerms(Pageable pageable, String keyword, TermDocumentType documentType,
            TermStatus status);
}
