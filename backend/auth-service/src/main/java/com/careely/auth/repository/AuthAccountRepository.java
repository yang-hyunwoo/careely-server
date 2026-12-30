package com.careely.auth.repository;

import java.util.Optional;

import com.careely.auth.domain.AuthAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * AuthAccount 영속화를 담당한다.
 */
public interface AuthAccountRepository extends JpaRepository<AuthAccount, Long> {

    Optional<AuthAccount> findByEmail(String email);

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AuthAccount account where account.id = :id")
    Optional<AuthAccount> findByIdForAuthenticationUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AuthAccount account where account.email = :email")
    Optional<AuthAccount> findByEmailForAuthenticationUpdate(String email);
}
