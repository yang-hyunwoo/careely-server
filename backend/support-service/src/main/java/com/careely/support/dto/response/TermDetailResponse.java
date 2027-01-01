package com.careely.support.dto.response;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

/** 관리자에게 약관 버전의 메타데이터와 정제된 본문을 제공한다. */
@Schema(description = "관리자 약관 버전 상세")
public record TermDetailResponse(
    @Schema(description = "약관 버전 ID", example = "1")
    Long id,

    @Schema(description = "문서 종류", example = "TERMS")
    TermDocumentType documentType,

    @Schema(description = "문서 버전", example = "v1.0")
    String version,

    @Schema(description = "시행일", example = "2027-01-01")
    LocalDate effectiveDate,

    @Schema(description = "게시 상태", example = "DRAFT")
    TermStatus status,

    @Schema(description = "등록 시각", example = "2026-12-31T07:00:00Z")
    Instant createdAt,

    @Schema(description = "정제된 HTML 본문. 빈 초안의 경우 빈 문자열입니다.", example = "<p>이용약관</p>")
    String bodyHtml
) {
}
