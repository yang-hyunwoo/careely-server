package com.careely.community.domain;

import com.careely.community.domain.enums.QuestionPostStatus;
import com.careely.jpa.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

/**
 * 작성자가 공개할 질문과 배경, 답변의 스냅샷을 보관하는 게시글이다.
 */
@Getter
@Entity
@Table(name = "question_posts")
public class QuestionPost extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long authorUserId;

    @Getter(AccessLevel.NONE)
    private Long sourceTurnId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 40)
    private String category;

    @Column(columnDefinition = "text")
    private String questionText;

    @Column(columnDefinition = "text")
    private String contextText;

    @Column(columnDefinition = "text")
    private String authorAnswerText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionPostStatus status;

    private Instant publishedAt;

    protected QuestionPost() {
    }

    private QuestionPost(
        Long authorUserId,
        Long sourceTurnId,
        String title,
        String category,
        String questionText,
        String contextText,
        String authorAnswerText
    ) {
        this.authorUserId = authorUserId;
        this.sourceTurnId = sourceTurnId;
        replaceContent(title, category, questionText, contextText, authorAnswerText);
        this.status = QuestionPostStatus.DRAFT;
    }

    public static QuestionPost draft(
        Long authorUserId,
        Long sourceTurnId,
        String title,
        String category,
        String questionText,
        String contextText,
        String authorAnswerText
    ) {
        if (authorUserId == null || authorUserId <= 0 || (sourceTurnId != null && sourceTurnId <= 0)) {
            throw new IllegalArgumentException("작성자와 원본 질문 ID는 양수여야 합니다.");
        }
        return new QuestionPost(authorUserId, sourceTurnId, title, category, questionText, contextText, authorAnswerText);
    }

    public void reviseDraft(
        String title,
        String category,
        String questionText,
        String contextText,
        String authorAnswerText
    ) {
        if (status != QuestionPostStatus.DRAFT) {
            throw new QuestionPostStateException();
        }
        replaceContent(title, category, questionText, contextText, authorAnswerText);
    }

    private void replaceContent(
        String title,
        String category,
        String questionText,
        String contextText,
        String authorAnswerText
    ) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("제목은 필수입니다.");
        }
        validateLength(title, 200, "제목");
        validateLength(category, 40, "분류");
        validateLength(questionText, 2_000, "질문");
        validateLength(contextText, 2_000, "배경");
        validateLength(authorAnswerText, 5_000, "답변");
        this.title = title;
        this.category = category;
        this.questionText = questionText;
        this.contextText = contextText;
        this.authorAnswerText = authorAnswerText;
    }

    public boolean isAuthoredBy(Long userId) {
        return userId != null && userId.equals(authorUserId);
    }

    public void publish(Instant now) {
        if (status != QuestionPostStatus.DRAFT || questionText == null || questionText.isBlank()) {
            throw new QuestionPostStateException();
        }
        publishedAt = Objects.requireNonNull(now);
        status = QuestionPostStatus.PUBLISHED;
    }

    public void hide() {
        if (status != QuestionPostStatus.PUBLISHED) {
            throw new QuestionPostStateException();
        }
        status = QuestionPostStatus.HIDDEN;
    }

    public void delete() {
        if (status == QuestionPostStatus.DELETED) {
            throw new QuestionPostStateException();
        }
        authorUserId = null;
        sourceTurnId = null;
        title = "";
        category = null;
        questionText = null;
        contextText = null;
        authorAnswerText = null;
        status = QuestionPostStatus.DELETED;
    }

    private static void validateLength(String value, int maximumLength, String fieldName) {
        if (value != null && value.codePointCount(0, value.length()) > maximumLength) {
            throw new IllegalArgumentException(fieldName + "은(는) " + maximumLength + "자 이하여야 합니다.");
        }
    }
}
