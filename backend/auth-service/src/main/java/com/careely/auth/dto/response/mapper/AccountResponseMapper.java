package com.careely.auth.dto.response.mapper;

import com.careely.auth.dto.enums.MemberProfileStatus;
import com.careely.auth.dto.response.CurrentAccountResponse;
import com.careely.auth.dto.response.RegisterResponse;
import com.careely.auth.dto.response.TokenResponse;
import com.careely.auth.dto.response.WebTokenResponse;
import com.careely.auth.service.TokenPair;
import com.careely.auth.token.AuthenticatedAccountJwt;

/**
 * Auth 유스케이스 결과를 회원가입과 로그인 응답으로 변환한다.
 */
public final class AccountResponseMapper {

    private AccountResponseMapper() {
    }

    public static CurrentAccountResponse toCurrentAccountResponse(AuthenticatedAccountJwt account) {
        return new CurrentAccountResponse(account.accountId(), account.email(), account.role());
    }

    public static RegisterResponse toRegisterResponse(long accountId) {
        return new RegisterResponse(accountId, MemberProfileStatus.PENDING);
    }

    public static TokenResponse toAppTokenResponse(TokenPair tokens) {
        return new TokenResponse(tokens.accessToken(), tokens.refreshToken(), "Bearer");
    }

    public static WebTokenResponse toWebTokenResponse(TokenPair tokens) {
        return new WebTokenResponse(tokens.accessToken(), "Bearer");
    }
}
