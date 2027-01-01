package com.careely.member.repository;

import com.careely.member.domain.MemberProfile;
import org.springframework.data.repository.Repository;

/**
 * Member 프로필이 생성되었는지 기본 키로 확인한다.
 */
public interface MemberProfileRepository extends Repository<MemberProfile, Long> {

    boolean existsById(Long userId);
}
