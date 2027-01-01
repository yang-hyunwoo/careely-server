package com.careely.spring.exception;

import com.careely.core.exception.DomainException;
import com.careely.spring.error.ApiErrorCode;
import java.util.Optional;

/**
 * 서비스의 도메인 예외를 API 오류 코드로 변환한다. 처리 범위 밖의 예외에는 빈 값을 반환한다.
 */
@FunctionalInterface
public interface DomainExceptionMapper {

    Optional<ApiErrorCode> map(DomainException exception);
}
