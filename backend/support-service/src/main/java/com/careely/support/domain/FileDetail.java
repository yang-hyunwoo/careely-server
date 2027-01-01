package com.careely.support.domain;

import com.careely.support.domain.enums.FileVisibility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 첨부파일 하나의 저장 위치, 형식, 크기 및 그룹 내 순서다. */
@Entity
@Table(name = "file_details")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FileDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    @Getter(AccessLevel.NONE)
    private FileGroup group;

    @Column(nullable = false, unique = true, length = 80)
    private String objectKey;

    @Column(nullable = false, length = 127)
    private String contentType;

    @Column(nullable = false)
    private long byteSize;

    @Column(nullable = false)
    @Getter(AccessLevel.NONE)
    private int sortOrder;

    FileDetail(FileGroup group, String objectKey, String contentType, long byteSize, int sortOrder) {
        this.group = group;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.byteSize = byteSize;
        this.sortOrder = sortOrder;
    }

    public Long groupId() {
        return group.getId();
    }

    public FileVisibility visibility() {
        return group.getVisibility();
    }
}
