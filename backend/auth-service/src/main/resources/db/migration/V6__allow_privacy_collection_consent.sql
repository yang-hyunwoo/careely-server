ALTER TABLE user_consents DROP CONSTRAINT ${userConsentTypeConstraint};
ALTER TABLE user_consents ADD CONSTRAINT user_consents_consent_type_check
    CHECK (consent_type IN ('AGE_14_CONFIRMATION', 'TERMS', 'PRIVACY', 'PRIVACY_COLLECTION_CONSENT', 'MARKETING'));
