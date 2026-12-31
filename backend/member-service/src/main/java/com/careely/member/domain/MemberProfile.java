package com.careely.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;

/**
 * Member가 소유하는 기본 회원 프로필의 영속성 모델이다.
 */
@Entity
@Table(name = "member_profiles")
@Getter
public class MemberProfile {

    @Id
    private Long userId;

    @Column(length = 20)
    private String nickname;

    @Getter(AccessLevel.NONE)
    private Long profileImageId;

    protected MemberProfile() {
    }
}
