package com.careely.community.security;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Auth에서 현재 활성 관리자 계정인지 확인한 후 게시글 숨김을 허용한다.
 */
@Component
public class CurrentAdminAuthorization {

    private final RestClient authAccountClient;

    public CurrentAdminAuthorization(RestClient authAccountClient) {
        this.authAccountClient = authAccountClient;
    }

    public void requireActiveAdmin(Jwt jwt) {
        long accountId = Long.parseLong(jwt.getSubject());
        CurrentAccountResponse response;
        try {
            response = authAccountClient.get()
                    .uri("/api/auth/v1/me")
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve()
                    .body(CurrentAccountResponse.class);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == 401 || status == 403) {
                throw new ApiException(CommonApiErrorCode.FORBIDDEN);
            }
            throw new ApiException(AdminAuthorizationErrorCode.AUTH_ACCOUNT_CHECK_UNAVAILABLE);
        } catch (RestClientException exception) {
            throw new ApiException(AdminAuthorizationErrorCode.AUTH_ACCOUNT_CHECK_UNAVAILABLE);
        }

        if (response == null || !"SUCCESS".equals(response.resultCode()) || response.data() == null) {
            throw new ApiException(AdminAuthorizationErrorCode.AUTH_ACCOUNT_CHECK_UNAVAILABLE);
        }
        if (response.data().accountId() != accountId || !"ADMIN".equals(response.data().role())) {
            throw new ApiException(CommonApiErrorCode.FORBIDDEN);
        }
    }

    /**
     * Auth 성공 응답에서 계정 확인에 사용하는 필드만 읽는다.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CurrentAccountResponse(String resultCode, CurrentAccount data) {
    }

    /**
     * Auth 계정의 식별자와 역할이다.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CurrentAccount(long accountId, String role) {
    }
}
