package com.careely.support.dto.response;

import com.careely.support.domain.enums.FileVisibility;
import io.swagger.v3.oas.annotations.media.Schema;

/** 업로드된 이미지의 식별자와 조회 경로다. */
@Schema(description = "업로드한 이미지")
public record ImageUploadResponse(
    @Schema(description = "이미지 ID", example = "42")
    Long id,
    @Schema(description = "첨부파일 그룹 ID", example = "17")
    Long groupId,
    @Schema(description = "이미지 접근 범위", example = "PRIVATE")
    FileVisibility visibility,
    @Schema(description = "검증된 미디어 타입", example = "image/png")
    String contentType,
    @Schema(description = "파일 크기(바이트)", example = "1024")
    long byteSize,
    @Schema(description = "공개 이미지 조회 또는 비공개 이미지 URL 발급 경로",
            example = "/api/support/v1/admin/images/42/url")
    String url
) {
}
