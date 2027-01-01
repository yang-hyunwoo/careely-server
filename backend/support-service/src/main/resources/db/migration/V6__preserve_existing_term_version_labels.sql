ALTER TABLE term_versions ADD COLUMN version_label VARCHAR(30);

UPDATE term_versions
SET version_label = 'v1.' || version_number::text;

ALTER TABLE term_versions
    ALTER COLUMN version_label SET NOT NULL,
    ADD CONSTRAINT uk_term_versions_document_type_version_label UNIQUE (document_type, version_label);
