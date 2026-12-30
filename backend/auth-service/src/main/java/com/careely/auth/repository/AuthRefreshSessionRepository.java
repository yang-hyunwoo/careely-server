package com.careely.auth.repository;

import com.careely.auth.domain.AuthRefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * AuthRefreshSession 영속화를 담당한다.
 */
public interface AuthRefreshSessionRepository extends JpaRepository<AuthRefreshSession, Long> {

}
