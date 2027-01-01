package com.careely.support.service;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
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

/** 약관 버전을 등록하고 초안을 수정, 게시 또는 폐기한다. */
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
        String sanitizedBody = sanitizeDraftBody(bodyHtml);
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
        TermVersion draft = getLockedVersion(id);
        draft.requirePublishable();
        draft.reviseDraftBody(TermBodyHtml.sanitize(draft.getBodyHtml()));
        replacePublication(draft, Instant.now());
        return draft;
    }

    @Transactional
    public TermVersion updateDraft(Long id, String bodyHtml, LocalDate effectiveDate) {
        String sanitizedBody = sanitizeDraftBody(bodyHtml);
        TermVersion draft = getLockedVersion(id);
        draft.updateDraft(sanitizedBody, effectiveDate);
        return draft;
    }

    @Transactional
    public TermVersion discardDraft(Long id) {
        TermVersion draft = getLockedVersion(id);
        draft.discard();
        return draft;
    }

    private String sanitizeDraftBody(String bodyHtml) {
        String sanitizedBody = TermBodyHtml.sanitize(bodyHtml);
        if (sanitizedBody.isEmpty() && !TermBodyHtml.isEmptyEditorMarkup(bodyHtml)) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        return sanitizedBody;
    }

    private TermVersion getLockedVersion(Long id) {
        TermDocumentType documentType = versions.findDocumentTypeById(id)
                .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
        lockDocument(documentType);

        return versions.findById(id)
                .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
    }

    private void lockDocument(TermDocumentType documentType) {
        documents.findById(documentType).orElseThrow(
                () -> new IllegalStateException("Missing terms document type: " + documentType));
    }

    private void replacePublication(TermVersion version, Instant now) {
        version.requirePublishable();
        versions.findByDocumentTypeAndStatus(version.getDocumentType(), TermStatus.PUBLISHED).ifPresent(current -> {
            version.requireNotOlderThanCurrent(current);
            current.expire(now);
            versions.flush();
        });
        version.publish(now);
    }

}
