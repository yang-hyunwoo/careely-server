package com.careely.support.security;

import com.careely.spring.dto.response.ApiResponse;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Auth에서 현재 활성 관리자 계정인지 확인한 후 약관 쓰기를 허용한다. */
@Component
public class CurrentAdminAuthorization {

    private final RestClient authAccountClient;

    public CurrentAdminAuthorization(RestClient authAccountClient) {
        this.authAccountClient = authAccountClient;
    }

    public Long requireActiveAdmin(Jwt jwt) {
        long accountId = Long.parseLong(jwt.getSubject());
        ApiResponse<CurrentAccount> response;
        try {
            response = authAccountClient.get()
                    .uri("/api/auth/me")
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve()
                    .body(new ParameterizedTypeReference<ApiResponse<CurrentAccount>>() { });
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
        return accountId;
    }

    /** Auth 응답에서 관리자 확인에 필요한 필드다. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CurrentAccount(long accountId, String role) {
    }
}
