package com.careely.support.domain;

import com.careely.support.domain.enums.FileVisibility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 업로드가 완료되지 않은 R2 객체의 정리 예약이다. */
@Entity
@Table(name = "image_cleanup_tasks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class ImageCleanupTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String objectKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private FileVisibility visibility;

    @Getter(AccessLevel.NONE)
    @Column(nullable = false)
    private Instant retryAt;

    @Getter(AccessLevel.NONE)
    @Column(nullable = false)
    private boolean claimed;

    public ImageCleanupTask(FileDetail image, Instant retryAt) {
        this.objectKey = image.getObjectKey();
        this.visibility = image.visibility();
        this.retryAt = retryAt;
    }
}
