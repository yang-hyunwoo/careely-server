package com.careely.support.domain;

import com.careely.support.domain.enums.TermDocumentType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 문서 종류별 버전 등록과 게시를 직렬화하는 기준 행이다. */
@Entity
@Table(name = "term_document_types")
public class TermDocument {

    @Id
    @Enumerated(EnumType.STRING)
    private TermDocumentType documentType;

    protected TermDocument() {
    }
}
