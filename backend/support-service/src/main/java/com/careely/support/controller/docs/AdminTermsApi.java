package com.careely.support.controller.docs;

import com.careely.jpa.dto.response.PageDto;
import com.careely.spring.dto.response.Response;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.dto.request.TermDraftUpdateRequest;
import com.careely.support.dto.request.TermRegistrationRequest;
import com.careely.support.dto.response.TermDetailResponse;
import com.careely.support.dto.response.TermListItemResponse;
import com.careely.support.dto.response.TermRegistrationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

/** 관리자 약관 등록 API의 OpenAPI 계약이다. */
@Tag(name = "관리자 약관")
public interface AdminTermsApi {

    @Operation(summary = "관리자 약관 목록 조회",
        description = "검색과 필터를 적용한 약관 버전을 최신 등록순으로 조회합니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "목록 조회 완료")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 조회 파라미터")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "현재 활성 관리자 계정 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "관리자 권한 확인 불가")
    ResponseEntity<Response<PageDto<TermListItemResponse>>> listTerms(
        @Parameter(hidden = true) Jwt jwt,
        @Parameter(description = "0부터 시작하는 페이지 번호. 기본값은 0입니다.", example = "0") int page,
        @Parameter(description = "페이지 크기. 기본값은 20이며 1에서 100까지 허용합니다.", example = "20") int size,
        @Parameter(description = "화면 문서명 또는 버전의 부분 검색어", example = "v1.1") String keyword,
        @Parameter(description = "문서 종류 필터", example = "TERMS") TermDocumentType documentType,
        @Parameter(description = "게시 상태 필터. 생략하면 폐기 상태를 제외합니다.", example = "PUBLISHED") TermStatus status
    );

    @Operation(summary = "관리자 약관 상세 조회",
        description = "게시 상태와 관계없이 지정한 약관 버전의 메타데이터와 HTML 본문을 조회합니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "상세 조회 완료")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 약관 버전 ID")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "현재 활성 관리자 계정 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않는 약관 버전")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "관리자 권한 확인 불가")
    ResponseEntity<Response<TermDetailResponse>> getTerm(
        @Parameter(hidden = true) Jwt jwt,
        @Parameter(description = "조회할 약관 버전 ID", example = "1") Long id
    );

    @Operation(summary = "관리자 약관 버전 등록",
        description = "문서 종류별로 버전을 할당합니다. 즉시 게시하면 같은 종류의 이전 게시본을 만료합니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "버전 등록 완료")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 입력")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "현재 활성 관리자 계정 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "관리자 권한 확인 불가")
    ResponseEntity<Response<TermRegistrationResponse>> registerTerms(
        @Parameter(hidden = true) Jwt jwt,
        TermRegistrationRequest request
    );

    @Operation(summary = "관리자 약관 초안 수정",
        description = "게시 전 초안의 본문과 시행일을 변경합니다. 약관 버전 ID, 문서 종류와 버전은 유지합니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "초안 수정 완료")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 수정 요청")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "현재 활성 관리자 계정 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않는 약관 버전")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "게시 전 초안이 아닌 버전")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "관리자 권한 확인 불가")
    ResponseEntity<Response<TermDetailResponse>> updateDraft(
        @Parameter(hidden = true) Jwt jwt,
        @Parameter(description = "수정할 약관 버전 ID", example = "1") Long id,
        TermDraftUpdateRequest request
    );

    @Operation(summary = "관리자 약관 초안 게시",
        description = "초안의 버전을 유지하고 같은 문서 종류의 기존 게시본을 만료합니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "초안 게시 완료")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 ID 또는 빈 본문")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "현재 활성 관리자 계정 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "관리자 권한 확인 불가")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않는 약관 버전")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
        description = "게시 전 초안이 아니거나 현재 게시 중인 버전보다 낮은 버전")
    ResponseEntity<Response<TermRegistrationResponse>> publishDraft(
        @Parameter(hidden = true) Jwt jwt,
        @Parameter(description = "게시할 초안의 양수 약관 버전 ID", example = "1") Long id
    );

    @Operation(summary = "관리자 약관 초안 폐기",
        description = "초안을 폐기 상태로 전환합니다. 폐기된 버전의 번호는 재사용하지 않습니다.",
        security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "초안 폐기 완료")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 약관 버전 ID")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "현재 활성 관리자 계정 필요")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않는 약관 버전")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "게시 전 초안이 아닌 버전")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "관리자 권한 확인 불가")
    ResponseEntity<Response<TermRegistrationResponse>> discardDraft(
        @Parameter(hidden = true) Jwt jwt,
        @Parameter(description = "폐기할 초안의 양수 약관 버전 ID", example = "1") Long id
    );
}
