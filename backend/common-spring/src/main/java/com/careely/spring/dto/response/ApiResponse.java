package com.careely.spring.dto.response;

import com.careely.spring.error.ApiErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 성공 결과와 오류 정보를 같은 형식으로 반환하는 공통 API 응답이다.
 */
@Schema(description = "API 공통 응답")
public record ApiResponse<T>(
    @Schema(description = "처리 결과", example = "SUCCESS", allowableValues = {"SUCCESS", "ERROR"},
        requiredMode = Schema.RequiredMode.REQUIRED)
    String resultCode,
    @Schema(description = "사용자에게 표시할 메시지", example = "요청을 처리했습니다.",
        requiredMode = Schema.RequiredMode.REQUIRED)
    String message,
    @Schema(description = "성공 결과 또는 요청 검증 오류 목록")
    T data,
    @Schema(description = "실패 코드", example = "INVALID_REQUEST")
    String errorCode,
    @Schema(description = "응답 생성 시각", type = "string", format = "date-time",
        requiredMode = Schema.RequiredMode.REQUIRED)
    Instant timestamp
) {

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>("SUCCESS", message, data, null, Instant.now());
    }

    public static <T> ApiResponse<T> error(ApiErrorCode errorCode, T data) {
        return new ApiResponse<>("ERROR", errorCode.message(), data, errorCode.code(), Instant.now());
    }
}
