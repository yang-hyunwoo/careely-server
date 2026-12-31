package com.careely.community.repository;

import com.careely.community.domain.QuestionPost;
import com.careely.community.domain.enums.QuestionPostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * 질문 게시글의 공개 조회와 상태 변경을 위한 영속성 접근을 제공한다.
 */
public interface QuestionPostRepository extends JpaRepository<QuestionPost, Long> {

    List<QuestionPost> findAllByStatus(QuestionPostStatus status, Pageable pageable);

    List<QuestionPost> findAllByStatusAndCategory(QuestionPostStatus status, String category, Pageable pageable);

    Optional<QuestionPost> findByIdAndStatus(Long id, QuestionPostStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select post from QuestionPost post where post.id = :id")
    Optional<QuestionPost> findByIdForUpdate(@Param("id") Long id);
}
