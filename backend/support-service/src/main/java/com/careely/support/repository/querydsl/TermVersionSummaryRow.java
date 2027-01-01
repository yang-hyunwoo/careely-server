package com.careely.support.repository.querydsl;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermVersionSummary;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 약관 목록에 필요한 필드만 담는 조회 결과다. */
@Getter
@RequiredArgsConstructor
public class TermVersionSummaryRow implements TermVersionSummary {

    private final Long id;
    private final TermDocumentType documentType;
    private final long versionNumber;
    private final LocalDate effectiveDate;
    private final TermStatus status;
    private final Instant createdAt;
}
