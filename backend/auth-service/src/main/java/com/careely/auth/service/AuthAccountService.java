package com.careely.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.careely.auth.config.ConsentPolicy;
import com.careely.auth.domain.AuthAccount;
import com.careely.auth.domain.ConsentAgreement;
import com.careely.auth.domain.MemberProfileCreationRequested;
import com.careely.auth.domain.UserConsent;
import com.careely.auth.domain.enums.ConsentType;
import com.careely.auth.repository.AuthAccountRepository;
import com.careely.auth.repository.AuthAccountRepository.LoginCredentials;
import com.careely.auth.repository.MemberProfileOutboxRepository;
import com.careely.auth.repository.UserConsentRepository;
import com.careely.spring.exception.ApiException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 인증 계정 가입과 비밀번호 로그인을 처리한다.
 */
@Service
public class AuthAccountService {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Set<ConsentType> REQUIRED_CONSENTS = EnumSet.of(
            ConsentType.AGE_14_CONFIRMATION, ConsentType.TERMS, ConsentType.PRIVACY);

    private final AuthAccountRepository accounts;
    private final UserConsentRepository consents;
    private final MemberProfileOutboxRepository outbox;
    private final SessionTokenIssuer tokenIssuer;
    private final PasswordEncoder passwords;
    private final ConsentPolicy consentPolicy;
    private final LoginAttemptLimiter loginAttempts;
    private final Clock clock;
    private final String dummyPasswordHash;

    public AuthAccountService(
            AuthAccountRepository accounts,
            UserConsentRepository consents,
            MemberProfileOutboxRepository outbox,
            SessionTokenIssuer tokenIssuer,
            PasswordEncoder passwords,
            ConsentPolicy consentPolicy,
            LoginAttemptLimiter loginAttempts,
            Clock clock
    ) {
        this.accounts = accounts;
        this.consents = consents;
        this.outbox = outbox;
        this.tokenIssuer = tokenIssuer;
        this.passwords = passwords;
        this.consentPolicy = consentPolicy;
        this.loginAttempts = loginAttempts;
        this.clock = clock;
        byte[] dummyPassword = new byte[32];
        new SecureRandom().nextBytes(dummyPassword);
        this.dummyPasswordHash = passwords.encode(HexFormat.of().formatHex(dummyPassword));
    }

    @Transactional
    public long registerAccount(RegistrationCommand command) {
        if (!consentPolicy.isConfigured()) {
            throw new ApiException(AuthErrorCode.CONSENT_POLICY_UNAVAILABLE);
        }
        String email = normalizeEmail(command.email());
        if (!command.password().equals(command.passwordConfirmation())) {
            throw new ApiException(AuthErrorCode.INVALID_REGISTRATION);
        }
        validateConsents(command.consents());

        if (accounts.existsByEmail(email)) {
            throw new ApiException(AuthErrorCode.DUPLICATE_EMAIL);
        }
        String nicknameClaim = nicknameClaim(command.nickname());
        if (accounts.existsByNicknameClaim(nicknameClaim)) {
            throw new ApiException(AuthErrorCode.DUPLICATE_NICKNAME);
        }
        Instant now = clock.instant();
        AuthAccount account = persistAccount(email, nicknameClaim, command.password(), now);
        List<UserConsent> recordedConsents = command.consents().stream()
                .map(consent -> new UserConsent(account.id(), consent, now))
                .toList();
        consents.saveAll(recordedConsents);
        outbox.save(new MemberProfileCreationRequested(account.id(), command.nickname(), now));
        return account.id();
    }

    @Transactional
    public TokenPair loginAccount(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        loginAttempts.checkAttempt(normalizedEmail);
        var credentials = accounts.findLoginCredentialsByEmail(normalizedEmail);
        String verifiedHash = credentials.map(LoginCredentials::getPasswordHash).orElse(dummyPasswordHash);
        if (!passwords.matches(password, verifiedHash) || credentials.isEmpty()) {
            throw new ApiException(AuthErrorCode.INVALID_CREDENTIALS);
        }

        long accountId = credentials.orElseThrow().getId();
        AuthAccount authenticated = accounts.findByIdForAuthenticationUpdate(accountId)
                .filter(account -> verifiedHash.equals(account.passwordHash()))
                .orElseThrow(() -> new ApiException(AuthErrorCode.INVALID_CREDENTIALS));
        if (!authenticated.canAuthenticate()) {
            throw new ApiException(AuthErrorCode.ACCOUNT_BLOCKED);
        }
        return tokenIssuer.issueFor(authenticated);
    }

    private AuthAccount persistAccount(String email, String nicknameClaim, String password, Instant now) {
        try {
            return accounts.saveAndFlush(AuthAccount.register(email, nicknameClaim, passwords.encode(password), now));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException constraint) {
                String name = constraint.getConstraintName();
                String unqualifiedName = name == null ? "" : name.substring(name.lastIndexOf('.') + 1);
                if ("uk_users_email".equalsIgnoreCase(unqualifiedName)) {
                    throw new ApiException(AuthErrorCode.DUPLICATE_EMAIL);
                }
                if ("uk_users_nickname_claim".equalsIgnoreCase(unqualifiedName)) {
                    throw new ApiException(AuthErrorCode.DUPLICATE_NICKNAME);
                }
            }
            throw exception;
        }
    }

    private String nicknameClaim(String nickname) {
        String canonical = Normalizer.normalize(nickname.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void validateConsents(List<ConsentAgreement> agreements) {
        Set<ConsentType> submittedTypes = EnumSet.noneOf(ConsentType.class);
        for (ConsentAgreement agreement : agreements) {
            if (!submittedTypes.add(agreement.type()) || !consentPolicy.matches(agreement)
                    || (REQUIRED_CONSENTS.contains(agreement.type()) && !agreement.agreed())) {
                throw new ApiException(AuthErrorCode.INVALID_REGISTRATION);
            }
        }
        if (!submittedTypes.containsAll(REQUIRED_CONSENTS)) {
            throw new ApiException(AuthErrorCode.INVALID_REGISTRATION);
        }
    }

    private String normalizeEmail(String email) {
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !EMAIL.matcher(normalized).matches()) {
            throw new ApiException(AuthErrorCode.INVALID_EMAIL);
        }
        return normalized;
    }
}
