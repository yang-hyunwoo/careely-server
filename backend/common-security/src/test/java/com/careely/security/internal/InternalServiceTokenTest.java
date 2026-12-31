package com.careely.security.internal;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 내부 토큰을 전송하고 누락되거나 모호한 헤더를 거부하는지 확인합니다. */
class InternalServiceTokenTest {

    private static final String TOKEN = "abcdefghijklmnopqrstuvwxyz0123456789";

    @Test
    void attachesOneHeaderAndAcceptsItsValue() {
        InternalServiceToken token = new InternalServiceToken(TOKEN);
        HttpHeaders headers = new HttpHeaders();
        headers.add(InternalServiceToken.HEADER, "previous-value");

        token.applyTo(headers);

        assertTrue(token.matches(headers.get(InternalServiceToken.HEADER)));
    }

    @Test
    void rejectsMissingDuplicateMalformedAndIncorrectHeaders() {
        InternalServiceToken token = new InternalServiceToken(TOKEN);

        assertFalse(token.matches(null));
        assertFalse(token.matches(List.of()));
        assertFalse(token.matches(List.of(TOKEN, TOKEN)));
        assertFalse(token.matches(List.of(TOKEN + "," + TOKEN)));
        assertFalse(token.matches(List.of(TOKEN + " ")));
        assertFalse(token.matches(List.of("z" + TOKEN.substring(1))));
    }

    @Test
    void rejectsInvalidConfiguredSecrets() {
        assertThrows(IllegalArgumentException.class, () -> new InternalServiceToken(null));
        assertThrows(IllegalArgumentException.class, () -> new InternalServiceToken(""));
        assertThrows(IllegalArgumentException.class, () -> new InternalServiceToken("short"));
    }
}
