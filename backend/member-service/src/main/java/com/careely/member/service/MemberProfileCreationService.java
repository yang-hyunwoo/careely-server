package com.careely.member.service;

import com.careely.member.repository.MemberProfileCreationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이벤트 처리 기록과 초기 회원 프로필을 하나의 트랜잭션에서 저장한다.
 */
@Service
public class MemberProfileCreationService {

    private final MemberProfileCreationRepository profiles;

    public MemberProfileCreationService(MemberProfileCreationRepository profiles) {
        this.profiles = profiles;
    }

    @Transactional
    public void createProfile(long eventId, long userId, String nickname) {
        if (profiles.recordEventIfAbsent(eventId) == 1) {
            profiles.insertProfileIfAbsent(userId, nickname);
        }
    }
}
