package com.careely.community.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;

/**
 * 작성자가 공개할 내용을 직접 입력하는 질문 게시글 초안 요청이다.
 */
@Schema(description = "질문 게시글 초안 요청")
public record QuestionPostDraftRequest(
    @Schema(description = "제목", maxLength = 200, requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank
    @CodePointLength(max = 200, message = "{community.questionPost.length}")
    String title,
    @Schema(description = "직무 분류", maxLength = 40)
    @CodePointLength(max = 40, message = "{community.questionPost.length}")
    String category,
    @Schema(description = "공개 질문", maxLength = 2000)
    @CodePointLength(max = 2000, message = "{community.questionPost.length}")
    String questionText,
    @Schema(description = "공개 배경", maxLength = 2000)
    @CodePointLength(max = 2000, message = "{community.questionPost.length}")
    String contextText,
    @Schema(description = "공개한 작성자 답변", maxLength = 5000)
    @CodePointLength(max = 5000, message = "{community.questionPost.length}")
    String authorAnswerText
) {
}
