package com.careely.support.dto.response;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** 등록된 약관의 식별자와 버전 및 게시 상태를 반환한다. */
@Schema(description = "관리자 약관 버전 등록 결과")
public record TermRegistrationResponse(
    @Schema(description = "약관 버전 ID", example = "1")
    Long id,

    @Schema(description = "문서 종류", example = "TERMS")
    TermDocumentType documentType,

    @Schema(description = "문서 종류별 자동 할당 버전", example = "v1.0")
    String version,

    @Schema(description = "문서에 표시되는 시행일", example = "2027-01-01")
    LocalDate effectiveDate,

    @Schema(description = "게시 상태", example = "DRAFT")
    TermStatus status
) {
}
