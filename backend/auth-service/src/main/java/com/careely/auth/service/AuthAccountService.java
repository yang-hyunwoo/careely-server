package com.careely.auth.service;

import java.security.SecureRandom;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final TransactionTemplate loginTransaction;
    private final String dummyPasswordHash;

    public AuthAccountService(
            AuthAccountRepository accounts,
            UserConsentRepository consents,
            MemberProfileOutboxRepository outbox,
            SessionTokenIssuer tokenIssuer,
            PasswordEncoder passwords,
            ConsentPolicy consentPolicy,
            LoginAttemptLimiter loginAttempts,
            Clock clock,
            PlatformTransactionManager transactions
    ) {
        this.accounts = accounts;
        this.consents = consents;
        this.outbox = outbox;
        this.tokenIssuer = tokenIssuer;
        this.passwords = passwords;
        this.consentPolicy = consentPolicy;
        this.loginAttempts = loginAttempts;
        this.clock = clock;
        this.loginTransaction = new TransactionTemplate(transactions);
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
        Instant now = clock.instant();
        AuthAccount account = persistAccount(email, command.password(), now);
        List<UserConsent> recordedConsents = command.consents().stream()
                .map(consent -> new UserConsent(account.id(), consent, now))
                .toList();
        consents.saveAll(recordedConsents);
        outbox.save(new MemberProfileCreationRequested(account.id(), now));
        return account.id();
    }

    public TokenPair loginAccount(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        loginAttempts.checkAttempt(normalizedEmail);
        var credentials = accounts.findLoginCredentialsByEmail(normalizedEmail);
        String verifiedHash = credentials.map(LoginCredentials::getPasswordHash).orElse(dummyPasswordHash);
        if (!passwords.matches(password, verifiedHash) || credentials.isEmpty()) {
            throw new ApiException(AuthErrorCode.INVALID_CREDENTIALS);
        }

        long accountId = credentials.orElseThrow().getId();
        TokenPair tokens = issueIfHashUnchanged(accountId, password, verifiedHash);
        if (tokens != null) {
            return tokens;
        }

        // The first transaction has ended and released its lock before verifying the latest hash.
        String latestHash = accounts.findLoginCredentialsByEmail(normalizedEmail)
                .filter(current -> current.getId() == accountId)
                .map(LoginCredentials::getPasswordHash)
                .orElseThrow(() -> new ApiException(AuthErrorCode.INVALID_CREDENTIALS));
        if (passwords.matches(password, latestHash)) {
            tokens = issueIfHashUnchanged(accountId, password, latestHash);
            if (tokens != null) {
                return tokens;
            }
        }
        throw new ApiException(AuthErrorCode.INVALID_CREDENTIALS);
    }

    private TokenPair issueIfHashUnchanged(long accountId, String password, String verifiedHash) {
        String upgradedHash = passwords.upgradeEncoding(verifiedHash) ? passwords.encode(password) : null;
        return loginTransaction.execute(status -> issueForVerifiedAccount(accountId, verifiedHash, upgradedHash));
    }

    private TokenPair issueForVerifiedAccount(long accountId, String verifiedHash, String upgradedHash) {
        AuthAccount authenticated = accounts.findByIdForAuthenticationUpdate(accountId)
                .orElseThrow(() -> new ApiException(AuthErrorCode.INVALID_CREDENTIALS));
        if (!verifiedHash.equals(authenticated.passwordHash())) {
            return null;
        }
        if (!authenticated.canAuthenticate()) {
            throw new ApiException(AuthErrorCode.ACCOUNT_BLOCKED);
        }
        if (upgradedHash != null) {
            authenticated.upgradePasswordHash(upgradedHash, clock.instant());
        }
        return tokenIssuer.issueFor(authenticated);
    }

    private AuthAccount persistAccount(String email, String password, Instant now) {
        try {
            return accounts.saveAndFlush(AuthAccount.register(email, passwords.encode(password), now));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException constraint
                    && "uk_users_email".equalsIgnoreCase(constraint.getConstraintName())) {
                throw new ApiException(AuthErrorCode.DUPLICATE_EMAIL);
            }
            throw exception;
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
