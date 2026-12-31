package com.careely.support.repository;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import java.time.Instant;
import java.time.LocalDate;

/** 본문 조회 없이 관리자 목록에 필요한 약관 버전 정보를 읽는다. */
public interface TermVersionSummary {

    Long getId();

    TermDocumentType getDocumentType();

    long getVersionNumber();

    LocalDate getEffectiveDate();

    TermStatus getStatus();

    Instant getCreatedAt();
}
