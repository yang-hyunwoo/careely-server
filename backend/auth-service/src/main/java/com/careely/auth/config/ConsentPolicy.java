package com.careely.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 연령 확인 버전과 Support 약관 조회 주소다. */
@ConfigurationProperties(prefix = "careely.auth.consent")
public record ConsentPolicy(String ageConfirmationVersion, String supportUrl) {

    private static final String DEFAULT_AGE_CONFIRMATION_VERSION = "v1";

    public ConsentPolicy {
        if (ageConfirmationVersion == null || ageConfirmationVersion.isBlank()) {
            ageConfirmationVersion = DEFAULT_AGE_CONFIRMATION_VERSION;
        }
    }
}
