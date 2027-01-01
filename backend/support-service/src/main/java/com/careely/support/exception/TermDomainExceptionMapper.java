package com.careely.support.exception;

import com.careely.core.exception.DomainException;
import com.careely.spring.error.ApiErrorCode;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.DomainExceptionMapper;
import com.careely.support.domain.enums.TermError;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 약관 도메인 오류를 관리자 API의 오류 계약에 연결한다. */
@Component
public class TermDomainExceptionMapper implements DomainExceptionMapper {

    @Override
    public Optional<ApiErrorCode> map(DomainException exception) {
        if (!(exception.reason() instanceof TermError reason)) {
            return Optional.empty();
        }
        return Optional.of(switch (reason) {
            case PUBLISH_REQUIRES_DRAFT -> TermVersionErrorCode.TERM_VERSION_NOT_DRAFT;
            case PUBLISH_REQUIRES_BODY -> CommonApiErrorCode.INVALID_REQUEST;
            case PUBLISH_VERSION_BEHIND_CURRENT -> TermVersionErrorCode.TERM_VERSION_BEHIND_CURRENT;
            case EDIT_REQUIRES_DRAFT -> TermVersionErrorCode.TERM_DRAFT_EDIT_CONFLICT;
            case DISCARD_REQUIRES_DRAFT -> TermVersionErrorCode.TERM_DRAFT_DISCARD_CONFLICT;
        });
    }
}
