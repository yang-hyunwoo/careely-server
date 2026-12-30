package com.careely.spring.error;

/**
 * 서비스가 정의한 오류 코드와 공개 메시지 및 HTTP 상태를 제공한다.
 */
public interface ApiErrorCode {

    String code();

    String message();

    int httpStatus();
}
