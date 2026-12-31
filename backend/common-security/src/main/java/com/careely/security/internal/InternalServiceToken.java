package com.careely.security.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;

/** 내부 HTTP 호출에 사용하는 공유 토큰의 헤더 전송과 검증을 담당합니다. */
public final class InternalServiceToken {

    public static final String HEADER = "X-Internal-Token";

    private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{32,512}");

    private final String token;
    private final byte[] tokenDigest;

    public InternalServiceToken(String token) {
        if (!isValidFormat(token)) {
            throw new IllegalArgumentException("Invalid internal service token configuration");
        }
        this.token = token;
        this.tokenDigest = digest(token);
    }

    public void applyTo(HttpHeaders headers) {
        headers.set(HEADER, token);
    }

    public boolean matches(List<String> headerValues) {
        if (headerValues == null || headerValues.size() != 1) {
            return false;
        }
        String suppliedToken = headerValues.getFirst();
        return isValidFormat(suppliedToken)
            && MessageDigest.isEqual(tokenDigest, digest(suppliedToken));
    }

    private static boolean isValidFormat(String token) {
        return token != null && TOKEN_FORMAT.matcher(token).matches();
    }

    private static byte[] digest(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
