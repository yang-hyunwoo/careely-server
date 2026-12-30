package com.careely.jpa.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 페이지 내용과 메타데이터를 담는 API 목록 응답이다.
 */
@Schema(description = "페이지 목록 응답")
public record PageDto<T>(
    @Schema(description = "현재 페이지 항목", requiredMode = Schema.RequiredMode.REQUIRED)
    List<T> content,
    @Schema(description = "0부터 시작하는 페이지 번호", example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    int pageNumber,
    @Schema(description = "페이지 크기", example = "20", requiredMode = Schema.RequiredMode.REQUIRED)
    int pageSize,
    @Schema(description = "전체 항목 수", example = "43", requiredMode = Schema.RequiredMode.REQUIRED)
    long totalElements,
    @Schema(description = "전체 페이지 수", example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
    int totalPages,
    @Schema(description = "다음 페이지 존재 여부", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    boolean hasNext
) {

    public PageDto {
        content = List.copyOf(content);
    }
}
