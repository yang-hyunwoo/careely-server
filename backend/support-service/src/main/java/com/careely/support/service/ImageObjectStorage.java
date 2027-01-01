package com.careely.support.service;

import com.careely.support.domain.FileDetail;
import com.careely.support.domain.enums.FileVisibility;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;

/** 이미지 바이트를 저장하고 조회하는 객체 저장소 계약이다. */
public interface ImageObjectStorage {

    void put(FileDetail image, byte[] bytes);

    byte[] read(FileDetail image);

    SignedImageUrl signPrivateRead(FileDetail image, Duration validity);

    void delete(String objectKey, FileVisibility visibility);

    /** 임시 이미지 조회 URL과 서명 만료 시각이다. */
    record SignedImageUrl(URI url, Instant expiresAt) {
    }
}
