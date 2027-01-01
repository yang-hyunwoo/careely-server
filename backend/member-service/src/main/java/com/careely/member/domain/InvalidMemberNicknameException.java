package com.careely.member.domain;

/**
 * 회원 프로필 생성에 필요한 닉네임 규칙을 위반했음을 나타낸다.
 */
public class InvalidMemberNicknameException extends RuntimeException {

    public InvalidMemberNicknameException() {
        super("회원 프로필 닉네임은 공백이 아닌 2~20자여야 합니다.");
    }
}
