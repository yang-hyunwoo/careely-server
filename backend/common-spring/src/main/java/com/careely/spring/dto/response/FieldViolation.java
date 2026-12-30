package com.careely.spring.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 입력 필드 하나의 검증 실패를 표현한다.
 */
@Schema(description = "요청 필드 검증 오류")
public record FieldViolation(
    @Schema(description = "오류가 발생한 필드", example = "email", requiredMode = Schema.RequiredMode.REQUIRED)
    String field,
    @Schema(description = "검증 오류 메시지", example = "이메일 형식이 올바르지 않습니다.",
        requiredMode = Schema.RequiredMode.REQUIRED)
    String message
) {
}
