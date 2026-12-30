package com.careely.auth.config;

import com.careely.auth.domain.ConsentAgreement;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 가입 시 인정하는 필수 동의 문서 버전을 제공한다.
 */
@ConfigurationProperties(prefix = "careely.auth.consent")
public record ConsentPolicy(String ageConfirmationVersion, String termsVersion, String privacyVersion) {

    public boolean isConfigured() {
        return hasVersion(ageConfirmationVersion) && hasVersion(termsVersion) && hasVersion(privacyVersion);
    }

    public boolean matches(ConsentAgreement agreement) {
        return switch (agreement.type()) {
            case AGE_14_CONFIRMATION -> ageConfirmationVersion.equals(agreement.documentVersion());
            case TERMS -> termsVersion.equals(agreement.documentVersion());
            case PRIVACY -> privacyVersion.equals(agreement.documentVersion());
            case MARKETING -> true;
        };
    }

    private boolean hasVersion(String version) {
        return version != null && !version.isBlank() && version.length() <= 30;
    }
}
