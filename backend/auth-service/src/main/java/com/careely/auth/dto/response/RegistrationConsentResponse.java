package com.careely.auth.dto.response;

import com.careely.auth.domain.enums.ConsentType;
import io.swagger.v3.oas.annotations.media.Schema;

/** 가입 화면에 표시할 필수 동의 항목이다. */
@Schema(description = "가입 필수 동의 문서")
public record RegistrationConsentResponse(
    @Schema(description = "동의 유형", example = "TERMS")
    ConsentType type,
    @Schema(description = "현재 버전", example = "v2.0")
    String version,
    @Schema(description = "가입 화면에서 표시하는 일반 텍스트 본문")
    String body,
    @Schema(description = "정제된 게시 약관 HTML 본문. 연령 확인은 null")
    String bodyHtml
) {
}
