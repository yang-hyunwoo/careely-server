package com.careely.community.dto.response;

import com.careely.community.domain.QuestionPost;
import com.careely.community.domain.enums.QuestionPostStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 질문 게시글의 공개 가능한 필드와 상태를 반환한다.
 */
@Schema(description = "질문 게시글")
public record QuestionPostResponse(
    @Schema(description = "게시글 ID")
    Long id,
    @Schema(description = "작성자 ID")
    Long authorUserId,
    @Schema(description = "제목", maxLength = 200, requiredMode = Schema.RequiredMode.REQUIRED)
    String title,
    @Schema(description = "직무 분류", maxLength = 40)
    String category,
    @Schema(description = "공개 질문", maxLength = 2000)
    String questionText,
    @Schema(description = "공개 배경", maxLength = 2000)
    String contextText,
    @Schema(description = "공개한 작성자 답변", maxLength = 5000)
    String authorAnswerText,
    @Schema(description = "게시 상태")
    QuestionPostStatus status,
    @Schema(description = "게시 시각")
    Instant publishedAt,
    @Schema(description = "생성 시각")
    Instant createdAt,
    @Schema(description = "수정 시각")
    Instant updatedAt
) {
    public static QuestionPostResponse from(QuestionPost post) {
        return new QuestionPostResponse(
            post.getId(),
            post.getAuthorUserId(),
            post.getTitle(),
            post.getCategory(),
            post.getQuestionText(),
            post.getContextText(),
            post.getAuthorAnswerText(),
            post.getStatus(),
            post.getPublishedAt(),
            post.getCreatedAt(),
            post.getUpdatedAt()
        );
    }
}
