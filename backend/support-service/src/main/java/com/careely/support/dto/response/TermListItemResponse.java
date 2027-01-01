package com.careely.support.dto.response;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

/** 약관의 식별 정보와 게시 상태를 나타낸다. */
@Schema(description = "관리자 약관 목록 항목")
public record TermListItemResponse(
    @Schema(description = "약관 버전 ID", example = "1")
    Long id,

    @Schema(description = "문서 종류", example = "TERMS")
    TermDocumentType documentType,

    @Schema(description = "문서 버전", example = "v1.0")
    String version,

    @Schema(description = "시행일", example = "2027-01-01")
    LocalDate effectiveDate,

    @Schema(description = "게시 상태", example = "PUBLISHED")
    TermStatus status,

    @Schema(description = "등록 시각", example = "2026-12-31T07:00:00Z")
    Instant createdAt
) {
}
