package com.careely.auth.domain;

import java.time.Instant;

import com.careely.auth.domain.enums.ConsentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 계정이 응답한 동의 문서와 버전을 기록한다.
 */
@Entity
@Table(name = "user_consents")
public class UserConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ConsentType consentType;

    @Column(nullable = false, length = 30)
    private String documentVersion;

    @Column(nullable = false)
    private boolean agreed;

    @Column(nullable = false)
    private Instant recordedAt;

    protected UserConsent() {
    }

    public UserConsent(long userId, ConsentAgreement agreement, Instant recordedAt) {
        this.userId = userId;
        this.consentType = agreement.type();
        this.documentVersion = agreement.documentVersion();
        this.agreed = agreement.agreed();
        this.recordedAt = recordedAt;
    }
}
