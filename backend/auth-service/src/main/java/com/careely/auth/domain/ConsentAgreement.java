package com.careely.auth.domain;

import com.careely.auth.domain.enums.ConsentType;

/**
 * 가입자가 특정 문서 버전에 대해 제출한 동의 여부다.
 */
public record ConsentAgreement(ConsentType type, String documentVersion, boolean agreed) {
}
