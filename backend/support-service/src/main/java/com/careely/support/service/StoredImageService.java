package com.careely.support.service;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.domain.FileDetail;
import com.careely.support.domain.FileGroup;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.exception.ImageStorageException;
import com.careely.support.repository.FileDetailRepository;
import com.careely.support.repository.FileGroupRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 이미지 파일 검증, 객체 저장 및 메타데이터 저장을 조정한다. */
@Service
public class StoredImageService {

    public static final int MAX_FILES = 5;
    private static final String IMAGE_KEY_PREFIX = "images/";
    private static final Logger log = LoggerFactory.getLogger(StoredImageService.class);

    private final ImageUploadValidator validator;
    private final ImageObjectStorage storage;
    private final FileDetailRepository details;
    private final FileGroupRepository groups;
    private final Duration privateUrlValidity;

    StoredImageService(
        ImageUploadValidator validator,
        ImageObjectStorage storage,
        FileDetailRepository details,
        FileGroupRepository groups,
        @Value("${careely.support.images.private-url-ttl-minutes}") long privateUrlTtlMinutes
    ) {
        if (privateUrlTtlMinutes < 1 || privateUrlTtlMinutes > 10_080) {
            throw new IllegalArgumentException("비공개 이미지 URL의 유효 시간은 1분~7일이어야 합니다.");
        }
        this.validator = validator;
        this.storage = storage;
        this.details = details;
        this.groups = groups;
        this.privateUrlValidity = Duration.ofMinutes(privateUrlTtlMinutes);
    }

    public List<FileDetail> uploadImages(Long administratorId, FileVisibility visibility, List<byte[]> files) {
        if (files.isEmpty() || files.size() > MAX_FILES) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        var group = new FileGroup(visibility, administratorId, Instant.now());
        for (byte[] bytes : files) {
            group.addFile(IMAGE_KEY_PREFIX + UUID.randomUUID(), validator.detectContentType(bytes), bytes.length);
        }
        var pending = group.files();

        var attempted = new ArrayList<FileDetail>(pending.size());
        try {
            for (int index = 0; index < pending.size(); index++) {
                var image = pending.get(index);
                attempted.add(image);
                storage.put(image, files.get(index));
            }
            groups.saveAndFlush(group);
            return pending;
        } catch (RuntimeException failure) {
            attempted.forEach(this::removeFailedUpload);
            if (failure instanceof ImageStorageException) {
                throw new ApiException(CommonApiErrorCode.INTERNAL_ERROR);
            }
            throw failure;
        }
    }

    public ImageContent getPublicImage(Long id) {
        var image = findImage(id, FileVisibility.PUBLIC);
        try {
            return new ImageContent(image.getContentType(), storage.read(image));
        } catch (ImageStorageException failure) {
            throw new ApiException(CommonApiErrorCode.INTERNAL_ERROR);
        }
    }

    public ImageObjectStorage.SignedImageUrl createPrivateImageUrl(Long id) {
        var image = findImage(id, FileVisibility.PRIVATE);
        try {
            return storage.signPrivateRead(image, privateUrlValidity);
        } catch (ImageStorageException failure) {
            throw new ApiException(CommonApiErrorCode.INTERNAL_ERROR);
        }
    }

    private FileDetail findImage(Long id, FileVisibility visibility) {
        if (id <= 0) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        return details.findByIdAndGroupVisibilityAndObjectKeyStartingWith(id, visibility, IMAGE_KEY_PREFIX)
                .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
    }

    private void removeFailedUpload(FileDetail image) {
        try {
            storage.delete(image);
        } catch (ImageStorageException failure) {
            log.warn("실패한 이미지 업로드의 객체를 정리하지 못했습니다. objectKey={}", image.getObjectKey());
        }
    }

    /** 조회 인가를 통과한 이미지 바이트와 검증된 미디어 타입이다. */
    public record ImageContent(String contentType, byte[] bytes) {
    }
}
