package com.careely.auth.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 앱이 새 토큰 쌍을 발급받을 때 제출하는 Refresh JWT다.
 */
@Schema(description = "앱 토큰 재발급 요청")
public record RefreshRequest(
        @NotBlank
        @Size(max = 4096)
        @Schema(description = "현재 Refresh JWT", maxLength = 4096, accessMode = Schema.AccessMode.WRITE_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String refreshToken
) {
    @Override
    public String toString() {
        return "RefreshRequest[REDACTED]";
    }
}
