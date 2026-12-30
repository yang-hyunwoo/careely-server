package com.careely.auth.token;

/**
 * Access와 Refresh 토큰의 용도를 구분한다.
 */
public enum TokenUse {
    ACCESS("access"),
    REFRESH("refresh");

    private final String claimValue;

    TokenUse(String claimValue) {
        this.claimValue = claimValue;
    }

    public String claimValue() {
        return claimValue;
    }
}
