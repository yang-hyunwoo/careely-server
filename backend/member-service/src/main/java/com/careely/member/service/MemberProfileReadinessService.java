package com.careely.member.service;

import com.careely.member.repository.MemberProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인 후 프로필 생성이 필요한 계정이 다음 화면으로 진행할 수 있는지 판단한다.
 */
@Service
public class MemberProfileReadinessService {

    private final MemberProfileRepository profiles;

    public MemberProfileReadinessService(MemberProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Transactional(readOnly = true)
    public boolean isProfileReady(long userId, boolean admin) {
        return admin || profiles.existsById(userId);
    }
}
