package com.careely.support.repository;

import com.careely.support.domain.TermDocument;
import com.careely.support.domain.enums.TermDocumentType;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

/** 첫 버전부터 문서 종류별 등록 트랜잭션을 잠근다. */
public interface TermDocumentRepository extends JpaRepository<TermDocument, TermDocumentType> {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TermDocument> findById(TermDocumentType documentType);
}
