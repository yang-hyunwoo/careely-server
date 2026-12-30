package com.careely.member.repository;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL 기본 키 충돌 처리를 사용해 이벤트와 프로필을 원자적으로 삽입한다.
 */
@Repository
public class MemberProfileCreationRepository {

    private final EntityManager entityManager;

    public MemberProfileCreationRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public boolean recordEventIfAbsent(long eventId) {
        return entityManager.createNativeQuery("""
            INSERT INTO member_profile_creation_events (event_id)
            VALUES (:eventId)
            ON CONFLICT (event_id) DO NOTHING
            """)
            .setParameter("eventId", eventId)
            .executeUpdate() == 1;
    }

    public void insertProfileIfAbsent(long userId) {
        entityManager.createNativeQuery("""
            INSERT INTO member_profiles (user_id, account_status, created_at, updated_at)
            VALUES (:userId, 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON CONFLICT (user_id) DO NOTHING
            """)
            .setParameter("userId", userId)
            .executeUpdate();
    }
}
