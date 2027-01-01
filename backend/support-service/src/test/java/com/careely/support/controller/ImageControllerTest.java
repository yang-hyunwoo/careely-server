package com.careely.support.controller;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import com.careely.support.domain.FileDetail;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.exception.ImageStorageException;
import com.careely.support.repository.FileDetailRepository;
import com.careely.support.repository.FileGroupRepository;
import com.careely.support.repository.ImageCleanupTaskRepository;
import com.careely.support.security.CurrentAdminAuthorization;
import com.careely.support.service.ImageObjectStorage;
import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Support 이미지 업로드와 가시성에 따른 HTTP 접근을 검증한다. */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:support-images",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "INTERNAL_SERVICE_TOKEN=support-internal-token-test-value-001"
})
@AutoConfigureMockMvc
class ImageControllerTest {

    private static final String ADMIN_PATH = "/api/support/v1/admin/images";
    private static final String PUBLIC_PATH = "/api/support/v1/images";
    private static final String ADMIN_AUTH = "Bearer admin-token";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private FileDetailRepository images;

    @Autowired
    private FileGroupRepository groups;

    @Autowired
    private ImageCleanupTaskRepository cleanupTasks;

    @MockitoBean
    private ImageObjectStorage storage;

    @MockitoBean
    private CurrentAdminAuthorization administrators;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void uploadsOnePrivateImageAndRestrictsReadsToActiveAdministrators() throws Exception {
        var admin = adminJwt();
        given(administrators.requireActiveAdmin(admin)).willReturn(1L);
        byte[] png = image("png");
        var expiresAt = Instant.parse("2027-01-01T09:10:00Z");
        var signed = new ImageObjectStorage.SignedImageUrl(URI.create("https://example.test/image?signature=test"),
                expiresAt);
        given(storage.signPrivateRead(any(), eq(Duration.ofMinutes(10)))).willReturn(signed);

        var response = mvc.perform(multipart(ADMIN_PATH).file(file(png)).header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.data[0].contentType").value("image/png"))
                .andReturn().getResponse().getContentAsString();

        int id = JsonPath.read(response, "$.data[0].id");
        mvc.perform(get(PUBLIC_PATH + "/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get(ADMIN_PATH + "/{id}/url", id)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN_PATH + "/{id}/url", id).header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.url").value(signed.url().toString()))
                .andExpect(jsonPath("$.data.expiresAt").value(expiresAt.toString()))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));

        doThrow(new ApiException(CommonApiErrorCode.FORBIDDEN)).when(administrators).requireActiveAdmin(any(Jwt.class));
        mvc.perform(get(ADMIN_PATH + "/{id}/url", id).header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isForbidden());
        verify(storage).signPrivateRead(any(), eq(Duration.ofMinutes(10)));
    }

    @Test
    void uploadsMultiplePublicImagesInOrderAndAllowsAnonymousReads() throws Exception {
        var admin = adminJwt();
        given(administrators.requireActiveAdmin(admin)).willReturn(1L);
        byte[] png = image("png");
        byte[] jpeg = image("jpeg");
        byte[] webp = Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEAAUAmJaQAA3AA/v89WAAAAA==");
        given(storage.read(any())).willReturn(png);

        var response = mvc.perform(multipart(ADMIN_PATH).file(file(png)).file(file(jpeg)).file(file(webp))
                        .param("visibility", "PUBLIC").header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.data[0].contentType").value("image/png"))
                .andExpect(jsonPath("$.data[1].contentType").value("image/jpeg"))
                .andExpect(jsonPath("$.data[2].contentType").value("image/webp"))
                .andReturn().getResponse().getContentAsString();

        List<Integer> groupIds = JsonPath.read(response, "$.data[*].groupId");
        assertThat(groupIds).hasSize(3).containsOnly(groupIds.getFirst());
        assertThat(cleanupTasks.count()).isZero();
        int id = JsonPath.read(response, "$.data[0].id");
        mvc.perform(get(PUBLIC_PATH + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(content().bytes(png));
        mvc.perform(get(ADMIN_PATH + "/{id}/url", id).header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidImageAndRevokedAdministratorBeforeObjectStorage() throws Exception {
        var admin = adminJwt();
        given(administrators.requireActiveAdmin(admin)).willReturn(1L);

        mvc.perform(multipart(ADMIN_PATH).file(file(image("png"))).file(file("<svg/>".getBytes()))
                        .header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"));
        doThrow(new ApiException(CommonApiErrorCode.FORBIDDEN)).when(administrators).requireActiveAdmin(any(Jwt.class));
        mvc.perform(multipart(ADMIN_PATH).file(file(image("png"))).header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isForbidden());
        verifyNoInteractions(storage);
    }

    @Test
    void removesAttemptedObjectsAfterPartialUploadFailure() throws Exception {
        var admin = adminJwt();
        given(administrators.requireActiveAdmin(admin)).willReturn(1L);
        var attempted = ArgumentCaptor.forClass(FileDetail.class);
        doNothing().doThrow(new ImageStorageException()).when(storage).put(attempted.capture(), any());
        long previousCount = images.count();
        long previousGroupCount = groups.count();

        mvc.perform(multipart(ADMIN_PATH).file(file(image("png"))).file(file(image("jpeg")))
                        .header(HttpHeaders.AUTHORIZATION, ADMIN_AUTH))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errCode").value("INTERNAL_ERROR"));

        assertThat(images.count()).isEqualTo(previousCount);
        assertThat(groups.count()).isEqualTo(previousGroupCount);
        assertThat(attempted.getAllValues()).hasSize(2);
        attempted.getAllValues().forEach(image -> verify(storage).delete(image.getObjectKey(), FileVisibility.PRIVATE));
    }

    private Jwt adminJwt() {
        var admin = Jwt.withTokenValue("admin-token").header("alg", "RS256").subject("1").claim("role", "ADMIN").build();
        given(jwtDecoder.decode("admin-token")).willReturn(admin);
        return admin;
    }

    private static MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("files", "photo.png", "image/png", bytes);
    }

    private static byte[] image(String format) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, bytes);
        return bytes.toByteArray();
    }
}
