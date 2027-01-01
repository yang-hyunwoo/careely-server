package com.careely.support.controller.docs;

import com.careely.spring.dto.response.Response;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.dto.response.ImageUploadResponse;
import com.careely.support.dto.response.PrivateImageUrlResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.multipart.MultipartFile;

/** Support 공통 이미지 API의 OpenAPI 계약이다. */
@Tag(name = "Support 이미지")
public interface ImageApi {

    String BASE_PATH = "/api/support/v1";
    String ADMIN_PATH = "/admin/images";
    String PUBLIC_PATH = "/images";

    @Operation(summary = "이미지 단건·다건 업로드",
            description = "활성 관리자만 업로드할 수 있습니다. JPEG, PNG, WebP를 파일당 5MiB까지 1~5개 받습니다.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "201", description = "업로드 완료")
    @ApiResponse(responseCode = "400", description = "형식·파일 개수·입력 오류")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "활성 관리자 권한 필요")
    @ApiResponse(responseCode = "413", description = "업로드 용량 초과")
    @ApiResponse(responseCode = "500", description = "저장 실패")
    ResponseEntity<Response<List<ImageUploadResponse>>> uploadImages(
        @Parameter(hidden = true) Jwt jwt,
        List<MultipartFile> files,
        @Parameter(description = "공개 범위. 기본값은 PRIVATE입니다.") FileVisibility visibility
    );

    @Operation(summary = "비공개 이미지 임시 조회 URL 발급", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "서명된 조회 URL과 만료 시각")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "활성 관리자 권한 필요")
    @ApiResponse(responseCode = "404", description = "비공개 이미지가 없음")
    ResponseEntity<Response<PrivateImageUrlResponse>> createPrivateImageUrl(
        @Parameter(hidden = true) Jwt jwt,
        Long id
    );

    @Operation(summary = "공개 이미지 조회")
    @ApiResponse(responseCode = "200", description = "원본 이미지 바이트", content = {
        @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
        @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
        @Content(mediaType = "image/webp", schema = @Schema(type = "string", format = "binary"))
    })
    @ApiResponse(responseCode = "404", description = "공개 이미지가 없음")
    ResponseEntity<byte[]> getPublicImage(Long id);
}
