package com.careely.support.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.net.URI;
import java.time.Instant;

/** 비공개 이미지를 조회할 수 있는 임시 URL이다. */
@Schema(description = "비공개 이미지 임시 조회 URL")
public record PrivateImageUrlResponse(
    @Schema(description = "R2에서 이미지를 조회하는 서명된 HTTPS URL")
    URI url,
    @Schema(description = "URL 만료 시각(UTC)", example = "2027-01-01T09:10:00Z")
    Instant expiresAt
) {
}
