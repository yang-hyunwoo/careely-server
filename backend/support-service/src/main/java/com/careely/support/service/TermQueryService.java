package com.careely.support.service;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermVersionSearchRepository;
import com.careely.support.repository.TermVersionSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자가 등록된 약관 버전을 최신 등록순으로 조회한다. */
@Service
public class TermQueryService {

    private final TermVersionSearchRepository versions;

    public TermQueryService(TermVersionSearchRepository versions) {
        this.versions = versions;
    }

    @Transactional(readOnly = true)
    public Page<TermVersionSummary> listTerms(
        PageRequest pageable,
        String keyword,
        TermDocumentType documentType,
        TermStatus status
    ) {
        return versions.searchTerms(pageable, keyword, documentType, status);
    }
}
