package com.careely.auth.config;

import java.util.regex.Pattern;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

/**
 * 새 비밀번호는 Argon2id로 저장하고 접두사 없는 기존 PBKDF2 해시도 검증한다.
 */
final class AuthPasswordEncoder implements PasswordEncoder {

    private static final String ARGON2ID_PREFIX = "$argon2id$";
    private static final Pattern LEGACY_HASH = Pattern.compile("[0-9a-f]{96}");

    private final PasswordEncoder argon2id = new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    private final PasswordEncoder legacy = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    @Override
    public String encode(CharSequence rawPassword) {
        return argon2id.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (encodedPassword.startsWith(ARGON2ID_PREFIX)) {
            return argon2id.matches(rawPassword, encodedPassword);
        }
        return LEGACY_HASH.matcher(encodedPassword).matches() && legacy.matches(rawPassword, encodedPassword);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return LEGACY_HASH.matcher(encodedPassword).matches()
                || (encodedPassword.startsWith(ARGON2ID_PREFIX) && argon2id.upgradeEncoding(encodedPassword));
    }
}
