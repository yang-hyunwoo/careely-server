CREATE TABLE term_document_types (
    document_type VARCHAR(40) PRIMARY KEY
);

INSERT INTO term_document_types (document_type)
VALUES ('TERMS'), ('PRIVACY_POLICY'), ('PRIVACY_COLLECTION_CONSENT');

ALTER TABLE term_versions ADD CONSTRAINT fk_term_versions_document_type
    FOREIGN KEY (document_type) REFERENCES term_document_types (document_type);
