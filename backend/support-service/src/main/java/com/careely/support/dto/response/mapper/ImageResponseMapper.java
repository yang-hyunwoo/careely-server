package com.careely.support.dto.response.mapper;

import com.careely.support.controller.docs.ImageApi;
import com.careely.support.domain.FileDetail;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.dto.response.ImageUploadResponse;
import com.careely.support.dto.response.PrivateImageUrlResponse;
import com.careely.support.service.ImageObjectStorage.SignedImageUrl;

/** 이미지 메타데이터를 외부 업로드 응답으로 변환한다. */
public final class ImageResponseMapper {

    private ImageResponseMapper() {
    }

    public static ImageUploadResponse toUploadResponse(FileDetail image) {
        String url = image.visibility() == FileVisibility.PUBLIC
                ? ImageApi.BASE_PATH + ImageApi.PUBLIC_PATH + "/" + image.getId()
                : ImageApi.BASE_PATH + ImageApi.ADMIN_PATH + "/" + image.getId() + "/url";
        return new ImageUploadResponse(image.getId(), image.groupId(), image.visibility(), image.getContentType(),
                image.getByteSize(), url);
    }

    public static PrivateImageUrlResponse toPrivateUrlResponse(SignedImageUrl signed) {
        return new PrivateImageUrlResponse(signed.url(), signed.expiresAt());
    }
}
