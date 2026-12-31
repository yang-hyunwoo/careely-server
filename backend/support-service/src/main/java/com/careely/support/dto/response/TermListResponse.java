package com.careely.support.dto.response;

import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 관리자 약관 목록과 페이지 정보를 반환한다. */
@Schema(description = "관리자 약관 버전 목록")
public record TermListResponse(
    @Schema(description = "최신 등록순 약관 버전 목록")
    List<Item> items,

    @Schema(description = "0부터 시작하는 페이지 번호", example = "0")
    int page,

    @Schema(description = "페이지 크기", example = "20")
    int size,

    @Schema(description = "전체 약관 버전 수", example = "42")
    long totalElements,

    @Schema(description = "다음 페이지 존재 여부", example = "true")
    boolean hasNext
) {

    /** 약관의 식별 정보와 게시 상태를 나타낸다. */
    @Schema(description = "관리자 약관 목록 항목")
    public record Item(
        @Schema(description = "약관 버전 ID", example = "1")
        Long id,

        @Schema(description = "문서 종류", example = "TERMS")
        TermDocumentType documentType,

        @Schema(description = "문서 버전", example = "v1.0")
        String version,

        @Schema(description = "시행일", example = "2027-01-01")
        LocalDate effectiveDate,

        @Schema(description = "게시 상태", example = "PUBLISHED")
        TermStatus status,

        @Schema(description = "등록 시각", example = "2026-12-31T07:00:00Z")
        Instant createdAt
    ) {
    }
}
