package com.careely.community.dto.response;

import com.careely.community.domain.QuestionPost;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 공개 게시글 목록 카드에 필요한 정보를 반환한다.
 */
@Schema(description = "질문 게시글 목록 항목")
public record QuestionPostSummaryResponse(
    @Schema(description = "게시글 ID")
    Long id,
    @Schema(description = "제목", maxLength = 200)
    String title,
    @Schema(description = "직무 분류", maxLength = 40)
    String category,
    @Schema(description = "질문 미리보기", maxLength = 120)
    String preview,
    @Schema(description = "게시 시각")
    Instant publishedAt
) {
    private static final int PREVIEW_LENGTH = 120;

    public static QuestionPostSummaryResponse from(QuestionPost post) {
        String questionText = post.getQuestionText();
        int previewLength = Math.min(questionText.codePointCount(0, questionText.length()), PREVIEW_LENGTH);
        String preview = questionText.substring(0, questionText.offsetByCodePoints(0, previewLength));
        return new QuestionPostSummaryResponse(
            post.getId(), post.getTitle(), post.getCategory(), preview, post.getPublishedAt()
        );
    }
}
