package com.careely.support.service;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.domain.TermPublicationException;
import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermDocumentRepository;
import com.careely.support.repository.TermVersionRepository;
import com.careely.support.security.TermBodyHtml;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 약관 버전을 등록하고 새 버전이나 기존 초안을 게시한다. */
@Service
public class TermRegistrationService {

    private final TermDocumentRepository documents;
    private final TermVersionRepository versions;

    public TermRegistrationService(TermDocumentRepository documents, TermVersionRepository versions) {
        this.documents = documents;
        this.versions = versions;
    }

    @Transactional
    public TermVersion registerTerms(
        TermDocumentType documentType,
        String bodyHtml,
        LocalDate effectiveDate,
        boolean publish,
        Long administratorId
    ) {
        String sanitizedBody = TermBodyHtml.sanitize(bodyHtml);
        if (sanitizedBody.isEmpty() && (publish || !TermBodyHtml.isEmptyEditorMarkup(bodyHtml))) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        lockDocument(documentType);
        long versionNumber = versions.findFirstByDocumentTypeOrderByVersionNumberDesc(documentType)
                .map(latest -> Math.incrementExact(latest.getVersionNumber()))
                .orElse(0L);
        Instant now = Instant.now();
        TermVersion version = new TermVersion(documentType, versionNumber, sanitizedBody, effectiveDate,
                administratorId, now);

        if (publish) {
            replacePublication(version, now);
        }

        return versions.save(version);
    }

    @Transactional
    public TermVersion publishDraft(Long id) {
        TermDocumentType documentType = versions.findDocumentTypeById(id)
                .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
        lockDocument(documentType);

        TermVersion draft = versions.findById(id)
                .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
        requirePublishable(draft);
        draft.reviseDraftBody(TermBodyHtml.sanitize(draft.getBodyHtml()));
        replacePublication(draft, Instant.now());
        return draft;
    }

    private void lockDocument(TermDocumentType documentType) {
        documents.findById(documentType).orElseThrow(
                () -> new IllegalStateException("Missing terms document type: " + documentType));
    }

    private void replacePublication(TermVersion version, Instant now) {
        requirePublishable(version);
        versions.findByDocumentTypeAndStatus(version.getDocumentType(), TermStatus.PUBLISHED).ifPresent(current -> {
            current.expire(now);
            versions.flush();
        });
        version.publish(now);
    }

    private void requirePublishable(TermVersion version) {
        try {
            version.requirePublishable();
        } catch (TermPublicationException exception) {
            throw switch (exception.reason()) {
                case NOT_DRAFT -> new ApiException(TermPublicationErrorCode.TERM_VERSION_NOT_DRAFT);
                case EMPTY_BODY -> new ApiException(CommonApiErrorCode.INVALID_REQUEST);
            };
        }
    }
}
