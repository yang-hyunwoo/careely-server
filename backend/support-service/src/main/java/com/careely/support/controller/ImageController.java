package com.careely.support.controller;

import com.careely.spring.dto.response.Response;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.controller.docs.ImageApi;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.dto.response.ImageUploadResponse;
import com.careely.support.dto.response.PrivateImageUrlResponse;
import com.careely.support.dto.response.mapper.ImageResponseMapper;
import com.careely.support.security.CurrentAdminAuthorization;
import com.careely.support.service.StoredImageService;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 활성 관리자의 이미지 업로드와 공개 범위별 조회를 처리한다. */
@RestController
@RequestMapping(ImageApi.BASE_PATH)
@RequiredArgsConstructor
public class ImageController implements ImageApi {

    private final StoredImageService images;
    private final CurrentAdminAuthorization administrators;

    @Override
    @PostMapping(value = ADMIN_PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Response<List<ImageUploadResponse>>> uploadImages(
        @AuthenticationPrincipal Jwt jwt,
        @RequestPart("files") List<MultipartFile> files,
        @RequestParam(name = "visibility", defaultValue = "PRIVATE") FileVisibility visibility
    ) {
        if (files.isEmpty() || files.size() > StoredImageService.MAX_FILES) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
        Long administratorId = administrators.requireActiveAdmin(jwt);
        var response = images.uploadImages(administratorId, visibility,
                files.stream().map(ImageController::readFile).toList())
                .stream().map(ImageResponseMapper::toUploadResponse).toList();
        return Response.create("이미지를 업로드했습니다.", response);
    }

    @Override
    @GetMapping(ADMIN_PATH + "/{id}/url")
    public ResponseEntity<Response<PrivateImageUrlResponse>> createPrivateImageUrl(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("id") Long id
    ) {
        administrators.requireActiveAdmin(jwt);
        var signed = images.createPrivateImageUrl(id);
        var headers = new HttpHeaders();
        headers.setCacheControl(CacheControl.noStore());
        return Response.ok(headers, "비공개 이미지 조회 URL을 발급했습니다.",
                ImageResponseMapper.toPrivateUrlResponse(signed));
    }

    @Override
    @GetMapping(value = PUBLIC_PATH + "/{id}", produces = {"image/jpeg", "image/png", "image/webp"})
    public ResponseEntity<byte[]> getPublicImage(@PathVariable("id") Long id) {
        var image = images.getPublicImage(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.bytes());
    }

    private static byte[] readFile(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException failure) {
            throw new ApiException(CommonApiErrorCode.INVALID_REQUEST);
        }
    }
}
