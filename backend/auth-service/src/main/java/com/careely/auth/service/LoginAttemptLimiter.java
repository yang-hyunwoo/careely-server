package com.careely.auth.service;

/**
 * 정규화한 이메일 기준으로 로그인 시도를 제한한다.
 */
public interface LoginAttemptLimiter {
    void checkAttempt(String normalizedEmail);
}
