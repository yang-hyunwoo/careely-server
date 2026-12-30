package com.careely.auth.repository;

import java.util.Optional;

import com.careely.auth.domain.AuthRefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Refresh 세션의 지문 조회와 폐기를 담당한다.
 */
public interface AuthRefreshSessionRepository extends JpaRepository<AuthRefreshSession, Long> {

    Optional<AuthRefreshSession> findByUserIdAndTokenHash(long userId, String tokenHash);

    @Modifying
    @Query("delete from AuthRefreshSession session where session.userId = :userId and session.consumedAt is null")
    void deleteUnconsumedSessions(long userId);
}
