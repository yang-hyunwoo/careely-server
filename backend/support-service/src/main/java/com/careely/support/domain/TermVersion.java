package com.careely.support.domain;

import com.careely.core.exception.DomainException;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermError;
import com.careely.support.domain.enums.TermStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import lombok.Getter;

/** 약관 본문과 한 버전의 게시 이력을 보존한다. */
@Entity
@Table(name = "term_versions")
public class TermVersion {

    private static final int VERSIONS_PER_MAJOR = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private Long id;

    @Enumerated(EnumType.STRING)
    @Getter
    private TermDocumentType documentType;

    @Getter
    private long versionNumber;

    @Getter
    @Column(name = "version_label", nullable = false, updatable = false, length = 30)
    private String version;

    @Getter
    private String bodyHtml;

    @Getter
    private LocalDate effectiveDate;

    @Enumerated(EnumType.STRING)
    @Getter
    private TermStatus status;

    private Long createdBy;
    @Getter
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
        this.version = formatVersion(versionNumber);
        this.bodyHtml = bodyHtml;
        this.effectiveDate = effectiveDate;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.status = TermStatus.DRAFT;
    }

    public void publish(Instant publishedAt) {
        Objects.requireNonNull(publishedAt, "publishedAt");
        requirePublishable();
        this.status = TermStatus.PUBLISHED;
        this.publishedAt = publishedAt;
    }

    public void expire(Instant expiredAt) {
        if (status != TermStatus.PUBLISHED || expiredAt.isBefore(publishedAt)) {
            throw new IllegalStateException("Only a published version can expire at or after its publication time");
        }
        this.status = TermStatus.EXPIRED;
        this.expiredAt = expiredAt;
    }

    public void requirePublishable() {
        requireDraft(TermError.PUBLISH_REQUIRES_DRAFT);
        if (bodyHtml.isBlank()) {
            throw new DomainException(TermError.PUBLISH_REQUIRES_BODY);
        }
    }

    public void discard() {
        requireDraft(TermError.DISCARD_REQUIRES_DRAFT);
        this.status = TermStatus.DISCARDED;
    }

    public void requireNotOlderThanCurrent(TermVersion current) {
        if (versionNumber < current.versionNumber) {
            throw new DomainException(TermError.PUBLISH_VERSION_BEHIND_CURRENT);
        }
    }

    public void reviseDraftBody(String bodyHtml) {
        requireDraft(TermError.EDIT_REQUIRES_DRAFT);
        this.bodyHtml = Objects.requireNonNull(bodyHtml, "bodyHtml");
    }

    public void updateDraft(String bodyHtml, LocalDate effectiveDate) {
        Objects.requireNonNull(effectiveDate, "effectiveDate");
        reviseDraftBody(bodyHtml);
        this.effectiveDate = effectiveDate;
    }

    private void requireDraft(TermError reason) {
        if (status != TermStatus.DRAFT) {
            throw new DomainException(reason);
        }
    }

    private static String formatVersion(long versionNumber) {
        long major = versionNumber / VERSIONS_PER_MAJOR + 1;
        long minor = versionNumber % VERSIONS_PER_MAJOR;
        return "v" + major + "." + minor;
    }
}
