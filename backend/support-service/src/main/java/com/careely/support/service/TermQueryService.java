package com.careely.support.service;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermVersionRepository;
import com.careely.support.repository.TermVersionSearchRepository;
import com.careely.support.repository.TermVersionSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자가 약관 버전 목록과 상세를 조회한다. */
@Service
public class TermQueryService {

    private final TermVersionSearchRepository search;
    private final TermVersionRepository versions;

    public TermQueryService(TermVersionSearchRepository search, TermVersionRepository versions) {
        this.search = search;
        this.versions = versions;
    }

    @Transactional(readOnly = true)
    public Page<TermVersionSummary> listTerms(
        PageRequest pageable,
        String keyword,
        TermDocumentType documentType,
        TermStatus status
    ) {
        return search.searchTerms(pageable, keyword, documentType, status);
    }

    @Transactional(readOnly = true)
    public TermVersion getTerm(Long id) {
        return versions.findById(id).orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public TermVersion getPublishedTerm(TermDocumentType documentType) {
        return versions.findByDocumentTypeAndStatus(documentType, TermStatus.PUBLISHED)
                .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
    }
}
