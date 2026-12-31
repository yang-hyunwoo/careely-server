package com.careely.support.dto.request;

import com.careely.support.domain.enums.TermDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** 관리자가 새 약관 버전을 저장할 때 입력하는 값이다. */
@Schema(description = "관리자 약관 버전 등록 요청")
public record TermRegistrationRequest(
    @NotNull
    @Schema(description = "문서 종류", example = "TERMS")
    TermDocumentType documentType,

    @NotNull
    @Schema(description = "약관 HTML 본문. 게시할 때는 비어 있을 수 없습니다.", example = "<p>이용약관</p>")
    String bodyHtml,

    @NotNull
    @Schema(description = "문서에 표시되는 시행일", example = "2027-01-01")
    LocalDate effectiveDate,

    @NotNull
    @Schema(description = "즉시 게시 여부. false이면 초안을 저장합니다.", example = "false")
    Boolean publish
) {
}
