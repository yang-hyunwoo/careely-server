package com.careely.support.controller.docs;

import com.careely.spring.dto.response.Response;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.dto.response.PublishedTermResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

/** 비회원도 조회할 수 있는 공개 약관 API 계약이다. */
@Tag(name = "공개 약관")
public interface PublicTermsApi {

    @Operation(summary = "문서 종류별 게시 중인 약관 조회")
    @ApiResponse(responseCode = "200", description = "게시 중인 약관 본문")
    @ApiResponse(responseCode = "400", description = "잘못된 문서 종류")
    @ApiResponse(responseCode = "404", description = "게시 중인 약관이 없음")
    ResponseEntity<Response<PublishedTermResponse>> getPublishedTerm(
        @Parameter(description = "조회할 문서 종류", example = "TERMS") TermDocumentType documentType
    );
}
