package com.careely.support.dto.response.mapper;

import com.careely.support.domain.TermVersion;
import com.careely.support.dto.response.TermListResponse;
import com.careely.support.dto.response.TermRegistrationResponse;
import com.careely.support.repository.TermVersionSummary;
import org.springframework.data.domain.Page;

/** 관리자 약관 조회·등록·게시 결과를 HTTP 응답 DTO로 변환한다. */
public final class AdminTermsResponseMapper {

    private AdminTermsResponseMapper() {
    }

    public static TermListResponse toListResponse(Page<TermVersionSummary> versions) {
        var items = versions.stream()
                .map(version -> new TermListResponse.Item(version.getId(), version.getDocumentType(),
                        TermVersion.formatVersion(version.getVersionNumber()), version.getEffectiveDate(),
                        version.getStatus(), version.getCreatedAt()))
                .toList();
        return new TermListResponse(items, versions.getNumber(), versions.getSize(),
                versions.getTotalElements(), versions.hasNext());
    }

    public static TermRegistrationResponse toRegistrationResponse(TermVersion version) {
        return new TermRegistrationResponse(version.getId(), version.getDocumentType(), version.getVersion(),
                version.getEffectiveDate(), version.getStatus());
    }
}
