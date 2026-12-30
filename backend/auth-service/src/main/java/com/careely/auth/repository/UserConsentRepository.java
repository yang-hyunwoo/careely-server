package com.careely.auth.repository;

import com.careely.auth.domain.UserConsent;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * UserConsent 영속화를 담당한다.
 */
public interface UserConsentRepository extends JpaRepository<UserConsent, Long> {

}
