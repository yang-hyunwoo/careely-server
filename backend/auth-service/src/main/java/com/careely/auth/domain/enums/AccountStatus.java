package com.careely.auth.domain.enums;

/**
 * Auth에서 계정의 인증 가능 여부를 구분한다.
 */
public enum AccountStatus {
    ACTIVE,
    SUSPENDED,
    DELETING,
    DELETED
}
