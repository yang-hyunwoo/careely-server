package com.careely.support.controller;

import com.careely.jpa.dto.response.PageDto;
import com.careely.jpa.pagination.PageRequests;
import com.careely.spring.dto.response.Response;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.support.controller.docs.AdminTermsApi;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.dto.request.TermDraftUpdateRequest;
import com.careely.support.dto.request.TermRegistrationRequest;
import com.careely.support.dto.response.TermDetailResponse;
import com.careely.support.dto.response.TermListItemResponse;
import com.careely.support.dto.response.TermRegistrationResponse;
import com.careely.support.dto.response.mapper.AdminTermsResponseMapper;
import com.careely.support.security.CurrentAdminAuthorization;
import com.careely.support.service.TermQueryService;
import com.careely.support.service.TermRegistrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 약관 조회, 등록 및 게시 요청을 처리한다. */
@RestController
@RequestMapping("/api/support/v1/admin/terms")
@RequiredArgsConstructor
public class AdminTermsController implements AdminTermsApi {

    private final TermRegistrationService registrations;
    private final TermQueryService queries;
    private final CurrentAdminAuthorization administrators;

    @Override
    @GetMapping
    public ResponseEntity<Response<PageDto<TermListItemResponse>>> listTerms(
        @AuthenticationPrincipal Jwt jwt,
        @RequestParam(name = "page", defaultValue = "0") int page,
        @RequestParam(name = "size", defaultValue = "20") int size,
        @RequestParam(name = "keyword", required = false) String keyword,
        @RequestParam(name = "documentType", required = false) TermDocumentType documentType,
        @RequestParam(name = "status", required = false) TermStatus status
    ) {
        var pageable = PageRequests.of(page, size, Sort.unsorted());
        administrators.requireActiveAdmin(jwt);
        var response = AdminTermsResponseMapper.toListResponse(queries.listTerms(pageable, keyword, documentType, status));
        return Response.ok("약관 목록을 조회했습니다.", response);
    }

    @Override
    @GetMapping("/{id}")
    public ResponseEntity<Response<TermDetailResponse>> getTerm(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("id") Long id
    ) {
        if (id <= 0) {
            return Response.error(CommonApiErrorCode.INVALID_REQUEST, null);
        }
        administrators.requireActiveAdmin(jwt);
        var response = AdminTermsResponseMapper.toDetailResponse(queries.getTerm(id));
        return Response.ok("약관 상세를 조회했습니다.", response);
    }

    @Override
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Response<TermRegistrationResponse>> registerTerms(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody TermRegistrationRequest request
    ) {
        if (request.publish() && request.bodyHtml().isBlank()) {
            return Response.error(CommonApiErrorCode.INVALID_REQUEST, null);
        }
        Long administratorId = administrators.requireActiveAdmin(jwt);
        var version = registrations.registerTerms(request.documentType(), request.bodyHtml(),
                request.effectiveDate(), request.publish(), administratorId);
        return Response.create("약관 버전을 등록했습니다.", AdminTermsResponseMapper.toRegistrationResponse(version));
    }

    @Override
    @PatchMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Response<TermDetailResponse>> updateDraft(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("id") Long id,
        @Valid @RequestBody TermDraftUpdateRequest request
    ) {
        if (id <= 0) {
            return Response.error(CommonApiErrorCode.INVALID_REQUEST, null);
        }
        administrators.requireActiveAdmin(jwt);
        var version = registrations.updateDraft(id, request.bodyHtml(), request.effectiveDate());
        return Response.update("약관 초안을 수정했습니다.", AdminTermsResponseMapper.toDetailResponse(version));
    }

    @Override
    @PostMapping("/{id}/publish")
    public ResponseEntity<Response<TermRegistrationResponse>> publishDraft(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("id") Long id
    ) {
        if (id <= 0) {
            return Response.error(CommonApiErrorCode.INVALID_REQUEST, null);
        }
        administrators.requireActiveAdmin(jwt);
        var version = registrations.publishDraft(id);
        return Response.update("약관 초안을 게시했습니다.", AdminTermsResponseMapper.toRegistrationResponse(version));
    }

    @Override
    @PostMapping("/{id}/discard")
    public ResponseEntity<Response<TermRegistrationResponse>> discardDraft(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("id") Long id
    ) {
        if (id <= 0) {
            return Response.error(CommonApiErrorCode.INVALID_REQUEST, null);
        }
        administrators.requireActiveAdmin(jwt);
        var version = registrations.discardDraft(id);
        return Response.update("약관 초안을 폐기했습니다.", AdminTermsResponseMapper.toRegistrationResponse(version));
    }
}
