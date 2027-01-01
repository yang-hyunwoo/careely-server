package com.careely.member.service;

import com.careely.member.domain.InvalidMemberNicknameException;
import com.careely.member.repository.MemberProfileCreationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이벤트 처리 기록과 초기 회원 프로필을 하나의 트랜잭션에서 저장한다.
 */
@Service
public class MemberProfileCreationService {

    private static final String INITIAL_ACCOUNT_STATUS = "ACTIVE";

    private final MemberProfileCreationRepository profiles;
    private final Long defaultProfileImageId;

    public MemberProfileCreationService(
        MemberProfileCreationRepository profiles,
        @Value("${careely.member.default-profile-image-id}") Long defaultProfileImageId
    ) {
        if (defaultProfileImageId != null && defaultProfileImageId <= 0) {
            throw new IllegalArgumentException("기본 프로필 이미지 ID는 양수여야 합니다.");
        }
        this.profiles = profiles;
        this.defaultProfileImageId = defaultProfileImageId;
    }

    @Transactional
    public void createProfile(long eventId, long userId, String nickname) {
        if (nickname == null || nickname.isBlank() || nickname.length() < 2 || nickname.length() > 20) {
            throw new InvalidMemberNicknameException();
        }
        if (profiles.recordEventIfAbsent(eventId) == 1) {
            profiles.insertProfileIfAbsent(userId, nickname, defaultProfileImageId, INITIAL_ACCOUNT_STATUS);
        }
    }
}
