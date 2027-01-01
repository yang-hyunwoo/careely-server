package com.careely.support.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** 기존 약관 초안의 본문과 시행일을 수정하는 요청이다. */
@Schema(description = "관리자 약관 초안 수정 요청")
public record TermDraftUpdateRequest(
    @NotNull
    @Schema(description = "약관 HTML 본문. 빈 초안으로 저장할 수 있습니다.", example = "<p>변경된 이용약관</p>")
    String bodyHtml,

    @NotNull
    @Schema(description = "문서에 표시되는 시행일", example = "2027-01-01")
    LocalDate effectiveDate
) {
}
