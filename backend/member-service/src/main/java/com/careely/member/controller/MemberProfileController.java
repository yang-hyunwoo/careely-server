package com.careely.member.controller;

import com.careely.member.controller.docs.MemberProfileApi;
import com.careely.member.dto.response.MemberProfileReadinessResponse;
import com.careely.member.service.MemberProfileReadinessService;
import com.careely.spring.dto.response.Response;
import com.careely.spring.security.CurrentSubject;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 검증된 Access JWT를 사용해 본인의 프로필 준비 상태를 반환한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/v1/me")
public class MemberProfileController implements MemberProfileApi {

    private final MemberProfileReadinessService readiness;

    @Override
    @GetMapping("/profile-readiness")
    public ResponseEntity<Response<MemberProfileReadinessResponse>> getProfileReadiness(
        @CurrentSubject Long userId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        boolean admin = "ADMIN".equals(jwt.getClaimAsString("role"));
        var response = new MemberProfileReadinessResponse(readiness.isProfileReady(userId, admin));
        var headers = new HttpHeaders();
        headers.setCacheControl(CacheControl.noStore());
        return Response.ok(headers, "프로필 준비 상태를 조회했습니다.", response);
    }
}
