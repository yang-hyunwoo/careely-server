package com.careely.auth.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** 연령 확인 설정의 기본값과 환경별 재정의를 검증한다. */
class ConsentPolicyTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void usesDefaultAgeConfirmationVersionWhenUnset(String configuredVersion) {
        assertThat(new ConsentPolicy(configuredVersion, "http://localhost:8087").ageConfirmationVersion())
                .isEqualTo("v1");
    }

    @Test
    void keepsConfiguredAgeConfirmationVersion() {
        assertThat(new ConsentPolicy("v2", "http://localhost:8087").ageConfirmationVersion())
                .isEqualTo("v2");
    }
}
