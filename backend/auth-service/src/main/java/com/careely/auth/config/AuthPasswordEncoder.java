package com.careely.auth.config;

import java.security.SecureRandom;
import java.util.HexFormat;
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

    private final PasswordEncoder argon2id;
    private final PasswordEncoder legacy;
    private final String dummyArgon2id;
    private final String dummyLegacy;

    AuthPasswordEncoder() {
        this(new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2),
                Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8());
    }

    AuthPasswordEncoder(PasswordEncoder argon2id, PasswordEncoder legacy) {
        this.argon2id = argon2id;
        this.legacy = legacy;
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        String dummyPassword = HexFormat.of().formatHex(random);
        this.dummyArgon2id = argon2id.encode(dummyPassword);
        this.dummyLegacy = legacy.encode(dummyPassword);
    }

    @Override
    public String encode(CharSequence rawPassword) {
        return argon2id.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        boolean isArgon2id = encodedPassword.startsWith(ARGON2ID_PREFIX);
        boolean isLegacy = LEGACY_HASH.matcher(encodedPassword).matches();
        // Execute both algorithms so a failed login does the same work during migration.
        boolean argon2idMatches = argon2id.matches(rawPassword, isArgon2id ? encodedPassword : dummyArgon2id);
        boolean legacyMatches = legacy.matches(rawPassword, isLegacy ? encodedPassword : dummyLegacy);
        return (isArgon2id && argon2idMatches) || (isLegacy && legacyMatches);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return LEGACY_HASH.matcher(encodedPassword).matches()
                || (encodedPassword.startsWith(ARGON2ID_PREFIX) && argon2id.upgradeEncoding(encodedPassword));
    }
}
