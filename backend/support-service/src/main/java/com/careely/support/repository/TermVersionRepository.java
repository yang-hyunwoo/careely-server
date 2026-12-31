package com.careely.support.repository;

import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 문서 종류별 최근 버전과 게시 중인 버전을 조회한다. */
public interface TermVersionRepository extends JpaRepository<TermVersion, Long> {

    Page<TermVersionSummary> findAllProjectedBy(Pageable pageable);

    @Query("select version.documentType from TermVersion version where version.id = :id")
    Optional<TermDocumentType> findDocumentTypeById(@Param("id") Long id);

    Optional<TermVersion> findFirstByDocumentTypeOrderByVersionNumberDesc(TermDocumentType documentType);

    Optional<TermVersion> findByDocumentTypeAndStatus(TermDocumentType documentType, TermStatus status);
}
