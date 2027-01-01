package com.careely.support.controller;

import com.careely.jpa.pagination.PageRequests;
import com.careely.spring.dto.response.ApiResponse;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.controller.docs.AdminTermsApi;
import com.careely.support.domain.TermVersion;
import com.careely.support.dto.request.TermRegistrationRequest;
import com.careely.support.dto.response.TermListResponse;
import com.careely.support.dto.response.TermRegistrationResponse;
import com.careely.support.security.CurrentAdminAuthorization;
import com.careely.support.service.TermQueryService;
import com.careely.support.service.TermRegistrationService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** 관리자 약관 조회, 등록 및 게시 요청을 처리한다. */
@RestController
public class AdminTermsController implements AdminTermsApi {

    private final TermRegistrationService registrations;
    private final TermQueryService queries;

    private final CurrentAdminAuthorization administrators;

    public AdminTermsController(
        TermRegistrationService registrations,
        TermQueryService queries,
        CurrentAdminAuthorization administrators
    ) {
        this.registrations = registrations;
        this.queries = queries;
        this.administrators = administrators;
    }

    @Override
    @GetMapping("/api/support/admin/terms")
    public ResponseEntity<ApiResponse<TermListResponse>> listTerms(
        @AuthenticationPrincipal Jwt jwt,
        @RequestParam(name = "page", defaultValue = "0") int page,
        @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        var pageable = PageRequests.of(page, size, Sort.unsorted());
        administrators.requireActiveAdmin(jwt);
        var versions = queries.listTerms(pageable);
        var items = versions.stream()
                .map(version -> new TermListResponse.Item(version.getId(), version.getDocumentType(),
                        TermVersion.formatVersion(version.getVersionNumber()), version.getEffectiveDate(),
                        version.getStatus(), version.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success("약관 목록을 조회했습니다.",
                new TermListResponse(items, page, size, versions.getTotalElements(), versions.hasNext())));
    }

    @Override
    @PostMapping(value = "/api/support/admin/terms", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<TermRegistrationResponse>> registerTerms(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody TermRegistrationRequest request
    ) {
        if (request.publish() && request.bodyHtml().isBlank()) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        Long administratorId = administrators.requireActiveAdmin(jwt);
        TermVersion version = registrations.registerTerms(request.documentType(), request.bodyHtml(),
                request.effectiveDate(), request.publish(), administratorId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("약관 버전을 등록했습니다.", toResponse(version)));
    }

    @Override
    @PostMapping("/api/support/admin/terms/{id}/publish")
    public ResponseEntity<ApiResponse<TermRegistrationResponse>> publishDraft(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("id") Long id
    ) {
        if (id <= 0) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        administrators.requireActiveAdmin(jwt);
        TermVersion version = registrations.publishDraft(id);
        return ResponseEntity.ok(ApiResponse.success("약관 초안을 게시했습니다.", toResponse(version)));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiResponse<Void>> handleInvalidParameterType() {
        return ResponseEntity.badRequest().body(ApiResponse.error(CommonApiErrorCode.INVALID_REQUEST, null));
    }

    private TermRegistrationResponse toResponse(TermVersion version) {
        return new TermRegistrationResponse(version.getId(), version.getDocumentType(), version.getVersion(),
                version.getEffectiveDate(), version.getStatus());
    }
}
