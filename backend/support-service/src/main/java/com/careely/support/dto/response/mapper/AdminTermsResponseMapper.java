package com.careely.support.dto.response.mapper;

import com.careely.jpa.dto.response.PageDto;
import com.careely.jpa.dto.response.mapper.PageResponseMapper;
import com.careely.support.domain.TermVersion;
import com.careely.support.dto.response.TermDetailResponse;
import com.careely.support.dto.response.TermListItemResponse;
import com.careely.support.dto.response.TermRegistrationResponse;
import com.careely.support.repository.TermVersionSummary;
import com.careely.support.security.TermBodyHtml;
import org.springframework.data.domain.Page;

/** 관리자 약관 조회·등록·게시 결과를 HTTP 응답 DTO로 변환한다. */
public final class AdminTermsResponseMapper {

    private AdminTermsResponseMapper() {
    }

    public static PageDto<TermListItemResponse> toListResponse(Page<TermVersionSummary> versions) {
        return PageResponseMapper.toPageResponse(versions,
                version -> new TermListItemResponse(version.getId(), version.getDocumentType(),
                        TermVersion.formatVersion(version.getVersionNumber()), version.getEffectiveDate(),
                        version.getStatus(), version.getCreatedAt()));
    }

    public static TermRegistrationResponse toRegistrationResponse(TermVersion version) {
        return new TermRegistrationResponse(version.getId(), version.getDocumentType(), version.getVersion(),
                version.getEffectiveDate(), version.getStatus());
    }

    public static TermDetailResponse toDetailResponse(TermVersion version) {
        return new TermDetailResponse(version.getId(), version.getDocumentType(), version.getVersion(),
                version.getEffectiveDate(), version.getStatus(), version.getCreatedAt(),
                TermBodyHtml.sanitize(version.getBodyHtml()));
    }
}
