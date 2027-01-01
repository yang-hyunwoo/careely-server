package com.careely.support.domain;

import com.careely.core.exception.DomainException;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermError;
import com.careely.support.domain.enums.TermStatus;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 약관 버전의 게시와 만료 상태 전이 규칙을 검증한다. */
class TermVersionTest {

    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");

    @Test
    void draftCannotBePublishedWithoutPublicationTime() {
        var draft = newVersion("<p>약관</p>");

        assertThatThrownBy(() -> draft.publish(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("publishedAt");
        assertThat(draft.getStatus()).isEqualTo(TermStatus.DRAFT);
        assertThat(draft).extracting("publishedAt").isNull();
    }

    @Test
    void blankDraftCannotBePublished() {
        var draft = newVersion(" ");

        assertThatThrownBy(() -> draft.publish(NOW))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_BODY));
        assertThat(draft.getStatus()).isEqualTo(TermStatus.DRAFT);
    }

    @Test
    void onlyPublishedVersionCanExpireAndOnlyDraftCanPublish() {
        var version = newVersion("<p>약관</p>");

        assertThatThrownBy(() -> version.expire(NOW)).isInstanceOf(IllegalStateException.class);
        version.publish(NOW);
        assertThat(version.getStatus()).isEqualTo(TermStatus.PUBLISHED);
        assertThatThrownBy(() -> version.publish(NOW)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> version.expire(NOW.minusSeconds(1))).isInstanceOf(IllegalStateException.class);

        version.expire(NOW);
        assertThat(version.getStatus()).isEqualTo(TermStatus.EXPIRED);
        assertThatThrownBy(() -> version.publish(NOW))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_DRAFT));
    }

    private TermVersion newVersion(String bodyHtml) {
        return new TermVersion(TermDocumentType.TERMS, 0, bodyHtml, LocalDate.of(2027, 1, 1), 1L, NOW);
    }
}
