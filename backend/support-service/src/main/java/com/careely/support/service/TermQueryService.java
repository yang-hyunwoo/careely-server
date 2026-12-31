package com.careely.support.service;

import com.careely.support.repository.TermVersionRepository;
import com.careely.support.repository.TermVersionSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자가 등록된 약관 버전을 최신 등록순으로 조회한다. */
@Service
public class TermQueryService {

    private final TermVersionRepository versions;

    public TermQueryService(TermVersionRepository versions) {
        this.versions = versions;
    }

    @Transactional(readOnly = true)
    public Page<TermVersionSummary> listTerms(int page, int size) {
        return versions.findAllProjectedBy(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }
}
