package com.careely.auth.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 전환 기간에 실패한 로그인 경로가 두 알고리즘을 모두 실행하는지 확인한다.
 */
class AuthPasswordEncoderTest {

    @Test
    void legacyAndMissingAccountFailuresEachCheckBothAlgorithms() {
        PasswordEncoder argon2id = mock(PasswordEncoder.class);
        PasswordEncoder legacy = mock(PasswordEncoder.class);
        String dummyArgon2id = "$argon2id$dummy";
        String dummyLegacy = "a".repeat(96);
        String storedLegacy = "b".repeat(96);
        String missingAccountHash = "$argon2id$missing-account";
        String wrongPassword = "incorrect-password";
        when(argon2id.encode(anyString())).thenReturn(dummyArgon2id);
        when(legacy.encode(anyString())).thenReturn(dummyLegacy);
        var encoder = new AuthPasswordEncoder(argon2id, legacy);
        clearInvocations(argon2id, legacy);

        assertThat(encoder.matches(wrongPassword, storedLegacy)).isFalse();
        verify(argon2id).matches(wrongPassword, dummyArgon2id);
        verify(legacy).matches(wrongPassword, storedLegacy);
        verifyNoMoreInteractions(argon2id, legacy);
        clearInvocations(argon2id, legacy);

        assertThat(encoder.matches(wrongPassword, missingAccountHash)).isFalse();
        verify(argon2id).matches(wrongPassword, missingAccountHash);
        verify(legacy).matches(wrongPassword, dummyLegacy);
        verifyNoMoreInteractions(argon2id, legacy);
    }
}
