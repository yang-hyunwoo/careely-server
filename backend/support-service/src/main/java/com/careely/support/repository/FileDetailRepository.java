package com.careely.support.repository;

import com.careely.support.domain.FileDetail;
import com.careely.support.domain.enums.FileVisibility;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** 첨부파일을 그룹의 접근 범위와 저장 키 접두사로 조회한다. */
public interface FileDetailRepository extends JpaRepository<FileDetail, Long> {

    @EntityGraph(attributePaths = "group")
    Optional<FileDetail> findByIdAndGroupVisibilityAndObjectKeyStartingWith(
        Long id,
        FileVisibility visibility,
        String keyPrefix
    );
}
