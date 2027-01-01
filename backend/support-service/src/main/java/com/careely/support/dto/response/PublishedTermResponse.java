package com.careely.support.dto.response;

import com.careely.support.domain.enums.TermDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** 공개 약관의 버전과 정제된 본문을 제공한다. */
@Schema(description = "현재 게시 중인 약관")
public record PublishedTermResponse(
    @Schema(description = "문서 종류", example = "TERMS")
    TermDocumentType documentType,

    @Schema(description = "문서 버전", example = "v2.0")
    String version,

    @Schema(description = "시행일", example = "2027-01-01")
    LocalDate effectiveDate,

    @Schema(description = "정제된 HTML 본문", example = "<p>이용약관</p>")
    String bodyHtml
) {
}
