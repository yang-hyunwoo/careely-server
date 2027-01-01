package com.careely.auth.service;

import com.careely.auth.config.ConsentPolicy;
import com.careely.auth.domain.ConsentAgreement;
import com.careely.auth.domain.enums.ConsentType;
import com.careely.auth.service.PublishedConsentDocuments.Document;
import com.careely.spring.exception.ApiException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 가입 시 표시할 문서를 조회하고 제출된 필수 동의를 검증한다. */
@Service
@RequiredArgsConstructor
public class RegistrationConsentService {

    private static final Set<ConsentType> REQUIRED = Set.of(ConsentType.AGE_14_CONFIRMATION,
            ConsentType.TERMS, ConsentType.PRIVACY, ConsentType.PRIVACY_COLLECTION_CONSENT);

    private final ConsentPolicy policy;
    private final PublishedConsentDocuments published;

    public List<Document> getRegistrationDocuments() {
        String ageVersion = policy.ageConfirmationVersion();
        if (ageVersion == null || ageVersion.isBlank() || ageVersion.length() > 30) {
            throw new ApiException(AuthErrorCode.CONSENT_POLICY_UNAVAILABLE);
        }
        var documents = new ArrayList<>(published.getPublishedDocuments());
        documents.addFirst(new Document(ConsentType.AGE_14_CONFIRMATION, ageVersion, "만 14세 이상입니다.", null));
        return List.copyOf(documents);
    }

    public void validateAgreements(List<ConsentAgreement> agreements) {
        var submitted = new EnumMap<ConsentType, ConsentAgreement>(ConsentType.class);
        for (ConsentAgreement agreement : agreements) {
            if (submitted.putIfAbsent(agreement.type(), agreement) != null
                    || (REQUIRED.contains(agreement.type()) && !agreement.agreed())) {
                throw new ApiException(AuthErrorCode.INVALID_REGISTRATION);
            }
        }
        if (!submitted.keySet().containsAll(REQUIRED)) {
            throw new ApiException(AuthErrorCode.INVALID_REGISTRATION);
        }
        for (Document document : getRegistrationDocuments()) {
            if (!document.version().equals(submitted.get(document.type()).documentVersion())) {
                throw new ApiException(AuthErrorCode.CONSENT_VERSION_CHANGED);
            }
        }
    }
}
