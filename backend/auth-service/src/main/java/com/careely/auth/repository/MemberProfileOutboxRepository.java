package com.careely.auth.repository;

import java.time.Instant;
import java.util.List;

import com.careely.auth.domain.MemberProfileCreationRequested;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/**
 * Member 프로필 생성 요청의 발행 대기 목록과 상태 갱신을 제공한다.
 */
public interface MemberProfileOutboxRepository extends JpaRepository<MemberProfileCreationRequested, Long> {

    List<MemberProfileCreationRequested> findFirst20ByEventTypeAndStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
            String eventType, String status, Instant now);

    @Modifying
    @Transactional
    @Query("""
            update MemberProfileCreationRequested event
               set event.status = 'PUBLISHED', event.publishedAt = :publishedAt
             where event.id = :id and event.eventType = 'MemberProfileCreationRequested' and event.status = 'PENDING'
            """)
    int markPublished(long id, Instant publishedAt);

    @Modifying
    @Transactional
    @Query("""
            update MemberProfileCreationRequested event
               set event.nextAttemptAt = :retryAt
             where event.id = :id and event.status = 'PENDING' and event.nextAttemptAt <= :selectedAt
            """)
    void scheduleRetry(long id, Instant selectedAt, Instant retryAt);
}
