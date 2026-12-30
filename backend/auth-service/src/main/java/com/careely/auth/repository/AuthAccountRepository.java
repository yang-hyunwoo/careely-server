package com.careely.auth.repository;

import java.util.Optional;

import com.careely.auth.domain.AuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * AuthAccount 영속화를 담당한다.
 */
public interface AuthAccountRepository extends JpaRepository<AuthAccount, Long> {

    Optional<AuthAccount> findByEmail(String email);

    boolean existsByEmail(String email);
}
