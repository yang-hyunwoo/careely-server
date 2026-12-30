package com.careely.auth.service;

/**
 * 로그인에 성공한 계정에 발급한 Access와 Refresh JWT다.
 */
public record TokenPair(String accessToken, String refreshToken) {
    @Override
    public String toString() {
        return "TokenPair[REDACTED]";
    }
}
