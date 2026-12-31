package com.careely.auth.service;

import java.util.List;

import com.careely.auth.domain.ConsentAgreement;

/**
 * 가입 유스케이스에 전달할 자격 증명과 동의 입력이다.
 */
public record RegistrationCommand(
        String email,
        String nickname,
        String password,
        String passwordConfirmation,
        List<ConsentAgreement> consents
) {
    @Override
    public String toString() {
        return "RegistrationCommand[REDACTED]";
    }
}
