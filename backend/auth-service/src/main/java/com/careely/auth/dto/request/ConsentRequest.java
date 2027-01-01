package com.careely.auth.dto.request;

import com.careely.auth.domain.ConsentAgreement;
import com.careely.auth.domain.enums.ConsentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 가입자가 응답한 동의 항목의 HTTP 입력이다.
 */
@Schema(description = "회원가입 동의 항목")
public record ConsentRequest(
        @NotNull
        @Schema(description = "동의 유형", allowableValues = {
                "AGE_14_CONFIRMATION", "TERMS", "PRIVACY", "PRIVACY_COLLECTION_CONSENT", "MARKETING"
        }, requiredMode = Schema.RequiredMode.REQUIRED)
        ConsentType type,
        @NotBlank
        @Size(max = 30)
        @Schema(description = "동의 문서 버전", example = "2026-01", maxLength = 30,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String documentVersion,
        @NotNull
        @Schema(description = "동의 여부. 필수 항목은 true", requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean agreed
) {
    public ConsentAgreement toAgreement() {
        return new ConsentAgreement(type, documentVersion, agreed);
    }
}
