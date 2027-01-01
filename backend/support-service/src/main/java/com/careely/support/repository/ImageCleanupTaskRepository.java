package com.careely.support.repository;

import com.careely.support.domain.ImageCleanupTask;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** 정리 작업을 조회하고 조건부 갱신으로 여러 실행기의 중복 처리를 막는다. */
public interface ImageCleanupTaskRepository extends JpaRepository<ImageCleanupTask, Long> {

    List<ImageCleanupTask> findTop20ByRetryAtLessThanEqualOrderByRetryAtAscIdAsc(Instant now);

    @Modifying
    @Transactional
    @Query("""
            update ImageCleanupTask task set task.claimed = true, task.retryAt = :next
            where task.id = :id and task.retryAt <= :now
            """)
    int claimDue(@Param("id") Long id, @Param("now") Instant now, @Param("next") Instant next);

    @Modifying
    @Transactional
    @Query("""
            update ImageCleanupTask task set task.claimed = true, task.retryAt = :next
            where task.id = :id and task.claimed = false
            """)
    int claimFailedUpload(@Param("id") Long id, @Param("next") Instant next);

    @Modifying
    @Transactional
    @Query("delete from ImageCleanupTask task where task.id in :ids and task.claimed = false")
    int releaseUnclaimed(@Param("ids") List<Long> ids);

    @Modifying
    @Transactional
    @Query("delete from ImageCleanupTask task where task.id = :id")
    void removeCompleted(@Param("id") Long id);
}
