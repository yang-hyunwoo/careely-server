package com.careely.member.repository;

import com.careely.member.domain.MemberProfile;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * PostgreSQL 기본 키 충돌 처리를 사용해 이벤트와 프로필을 원자적으로 삽입한다.
 */
public interface MemberProfileCreationRepository extends Repository<MemberProfile, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO member_profile_creation_events (event_id)
            VALUES (:eventId)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int recordEventIfAbsent(long eventId);

    @Modifying
    @Query(value = """
            INSERT INTO member_profiles (user_id, nickname, profile_image_id, account_status, created_at, updated_at)
            VALUES (:userId, :nickname, :profileImageId, :accountStatus, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void insertProfileIfAbsent(long userId, String nickname, Long profileImageId, String accountStatus);
}
