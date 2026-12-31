package com.careely.support.security;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import org.springframework.http.HttpStatus;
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
        try {
            var response = authAccountClient.get()
                    .uri("/internal/auth/admin-access")
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve()
                    .toBodilessEntity();
            if (response.getStatusCode() != HttpStatus.NO_CONTENT) {
                throw new ApiException(AdminAuthorizationErrorCode.AUTH_ACCOUNT_CHECK_UNAVAILABLE);
            }
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == 401 || status == 403) {
                throw new ApiException(CommonApiErrorCode.FORBIDDEN);
            }
            throw new ApiException(AdminAuthorizationErrorCode.AUTH_ACCOUNT_CHECK_UNAVAILABLE);
        } catch (RestClientException exception) {
            throw new ApiException(AdminAuthorizationErrorCode.AUTH_ACCOUNT_CHECK_UNAVAILABLE);
        }
        return Long.valueOf(jwt.getSubject());
    }
}
