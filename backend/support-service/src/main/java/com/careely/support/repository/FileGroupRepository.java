package com.careely.support.repository;

import com.careely.support.domain.FileGroup;
import org.springframework.data.jpa.repository.JpaRepository;

/** 업로드 그룹과 포함된 파일의 메타데이터를 저장한다. */
public interface FileGroupRepository extends JpaRepository<FileGroup, Long> {
}
