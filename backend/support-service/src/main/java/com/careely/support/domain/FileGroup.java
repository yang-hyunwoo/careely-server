package com.careely.support.domain;

import com.careely.support.domain.enums.FileVisibility;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 한 번의 업로드에 속한 파일의 접근 범위와 순서를 관리한다. */
@Entity
@Table(name = "file_groups")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FileGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Getter
    private FileVisibility visibility;

    @Column(nullable = false)
    private Long uploadedBy;

    @Column(nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "group", cascade = CascadeType.PERSIST)
    @OrderBy("sortOrder ASC")
    private List<FileDetail> files = new ArrayList<>();

    public FileGroup(FileVisibility visibility, Long uploadedBy, Instant createdAt) {
        this.visibility = visibility;
        this.uploadedBy = uploadedBy;
        this.createdAt = createdAt;
    }

    public FileDetail addFile(String objectKey, String contentType, long byteSize) {
        var file = new FileDetail(this, objectKey, contentType, byteSize, files.size());
        files.add(file);
        return file;
    }

    public List<FileDetail> files() {
        return List.copyOf(files);
    }
}
