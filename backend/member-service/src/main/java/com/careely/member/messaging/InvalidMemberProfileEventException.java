package com.careely.member.messaging;

/**
 * 재시도해도 처리할 수 없는 회원 프로필 생성 이벤트의 계약 위반을 나타낸다.
 */
public class InvalidMemberProfileEventException extends RuntimeException {

    public InvalidMemberProfileEventException(String message) {
        super(message);
    }

    public InvalidMemberProfileEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
