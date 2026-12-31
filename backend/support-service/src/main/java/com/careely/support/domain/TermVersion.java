package com.careely.support.domain;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;

/** 약관 본문과 한 버전의 게시 이력을 보존한다. */
@Entity
@Table(name = "term_versions")
public class TermVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private Long id;

    @Enumerated(EnumType.STRING)
    @Getter
    private TermDocumentType documentType;

    @Getter
    private long versionNumber;
    private String bodyHtml;
    @Getter
    private LocalDate effectiveDate;

    @Enumerated(EnumType.STRING)
    @Getter
    private TermStatus status;

    private Long createdBy;
    private Instant createdAt;
    private Instant publishedAt;
    private Instant expiredAt;

    protected TermVersion() {
    }

    public TermVersion(
        TermDocumentType documentType,
        long versionNumber,
        String bodyHtml,
        LocalDate effectiveDate,
        Long createdBy,
        Instant createdAt
    ) {
        this.documentType = documentType;
        this.versionNumber = versionNumber;
        this.bodyHtml = bodyHtml;
        this.effectiveDate = effectiveDate;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.status = TermStatus.DRAFT;
    }

    public void publish(Instant publishedAt) {
        this.status = TermStatus.PUBLISHED;
        this.publishedAt = publishedAt;
    }

    public void expire(Instant expiredAt) {
        this.status = TermStatus.EXPIRED;
        this.expiredAt = expiredAt;
    }

    public boolean hasBody() {
        return !bodyHtml.isBlank();
    }

    public String getVersion() {
        return formatVersion(versionNumber);
    }

    public static String formatVersion(long versionNumber) {
        return "v1." + versionNumber;
    }
}
