ALTER TABLE term_versions
    DROP CONSTRAINT ck_term_versions_publication,
    ADD CONSTRAINT ck_term_versions_publication CHECK (
        (status IN ('DRAFT', 'DISCARDED') AND published_at IS NULL AND expired_at IS NULL)
        OR (status = 'PUBLISHED' AND published_at IS NOT NULL AND expired_at IS NULL AND btrim(body_html) <> '')
        OR (status = 'EXPIRED' AND published_at IS NOT NULL AND expired_at IS NOT NULL AND expired_at >= published_at)
    );
