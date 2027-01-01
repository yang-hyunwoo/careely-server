package com.careely.support.controller;

import com.careely.spring.dto.response.Response;
import com.careely.support.controller.docs.PublicTermsApi;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.dto.response.PublishedTermResponse;
import com.careely.support.dto.response.mapper.PublishedTermResponseMapper;
import com.careely.support.service.TermQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 웹과 앱에 현재 게시 중인 약관을 제공한다. */
@RestController
@RequestMapping("/api/support/v1/terms")
@RequiredArgsConstructor
public class PublicTermsController implements PublicTermsApi {

    private final TermQueryService queries;

    @Override
    @GetMapping("/{documentType}")
    public ResponseEntity<Response<PublishedTermResponse>> getPublishedTerm(
        @PathVariable("documentType") TermDocumentType documentType
    ) {
        var headers = new HttpHeaders();
        headers.setCacheControl(CacheControl.noStore());
        var term = queries.getPublishedTerm(documentType);
        return Response.ok(headers, "게시 중인 약관을 조회했습니다.", PublishedTermResponseMapper.toResponse(term));
    }
}
