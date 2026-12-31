package com.careely.support.controller;

import com.careely.spring.dto.response.ApiResponse;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.controller.docs.AdminTermsApi;
import com.careely.support.domain.TermVersion;
import com.careely.support.dto.request.TermRegistrationRequest;
import com.careely.support.dto.response.TermRegistrationResponse;
import com.careely.support.service.TermRegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** 관리자 약관 등록 요청을 처리한다. */
@RestController
public class AdminTermsController implements AdminTermsApi {

    private final TermRegistrationService registrations;

    public AdminTermsController(TermRegistrationService registrations) {
        this.registrations = registrations;
    }

    @Override
    @PostMapping(value = "/api/support/admin/terms", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<TermRegistrationResponse>> registerTerms(
        @AuthenticationPrincipal(expression = "subject") String subject,
        @Valid @RequestBody TermRegistrationRequest request
    ) {
        if (request.publish() && request.bodyHtml().isBlank()) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        TermVersion version = registrations.registerTerms(request.documentType(), request.bodyHtml(),
                request.effectiveDate(), request.publish(), Long.valueOf(subject));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("약관 버전을 등록했습니다.", toResponse(version)));
    }

    @Override
    @PostMapping("/api/support/admin/terms/{id}/publish")
    public ResponseEntity<ApiResponse<TermRegistrationResponse>> publishDraft(@PathVariable("id") Long id) {
        if (id <= 0) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        TermVersion version = registrations.publishDraft(id);
        return ResponseEntity.ok(ApiResponse.success("약관 초안을 게시했습니다.", toResponse(version)));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiResponse<Void>> handleInvalidPathVariable() {
        return ResponseEntity.badRequest().body(ApiResponse.error(CommonApiErrorCode.INVALID_REQUEST, null));
    }

    private TermRegistrationResponse toResponse(TermVersion version) {
        return new TermRegistrationResponse(version.getId(), version.getDocumentType(), version.getVersion(),
                version.getEffectiveDate(), version.getStatus());
    }
}
