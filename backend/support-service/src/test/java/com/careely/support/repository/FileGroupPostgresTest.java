package com.careely.support.repository;

import com.careely.spring.exception.ApiException;
import com.careely.support.domain.FileDetail;
import com.careely.support.domain.FileGroup;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.exception.ImageStorageException;
import com.careely.support.service.ImageCleanupService;
import com.careely.support.service.ImageObjectStorage;
import com.careely.support.service.StoredImageService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** PostgreSQL에서 Flyway 첨부파일 테이블과 그룹 저장 규칙을 검증한다. */
@EnabledIfEnvironmentVariable(named = "SUPPORT_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
    "spring.datasource.url=${SUPPORT_TEST_DB_URL}",
    "spring.datasource.username=${SUPPORT_TEST_DB_USERNAME}",
    "spring.datasource.password=${SUPPORT_TEST_DB_PASSWORD:}",
    "INTERNAL_SERVICE_TOKEN=support-internal-token-test-value-001"
})
class FileGroupPostgresTest {

    private static final String SCHEMA = "support_files_test_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private FileGroupRepository groups;

    @Autowired
    private FileDetailRepository details;

    @Autowired
    private ImageCleanupTaskRepository cleanupTasks;

    @Autowired
    private StoredImageService uploads;

    @Autowired
    private ImageCleanupService cleanup;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private ImageObjectStorage storage;

    @DynamicPropertySource
    static void isolateSchema(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.schemas", () -> SCHEMA);
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @Test
    void persistsMultipleFilesAndKeepsNonImageFilesOutOfImageReads() {
        var group = new FileGroup(FileVisibility.PRIVATE, 1L, Instant.now());
        var image = group.addFile("images/test", "image/png", 100);
        var pdf = group.addFile("documents/test", "application/pdf", 6_000_000);

        groups.saveAndFlush(group);

        assertThat(image.getId()).isPositive();
        assertThat(pdf.getId()).isPositive();
        assertThat(details.findByIdAndGroupVisibilityAndObjectKeyStartingWith(
                image.getId(), FileVisibility.PRIVATE, "images/"))
                .hasValueSatisfying(file -> assertThat(file.groupId()).isEqualTo(group.getId()));
        assertThat(details.findByIdAndGroupVisibilityAndObjectKeyStartingWith(
                pdf.getId(), FileVisibility.PRIVATE, "images/")).isEmpty();
        assertThat(details.findByIdAndGroupVisibilityAndObjectKeyStartingWith(
                image.getId(), FileVisibility.PUBLIC, "images/")).isEmpty();
    }

    @Test
    void retriesPersistedCleanupUntilFailedUploadObjectsAreRemoved() throws Exception {
        var objects = new HashSet<String>();
        var firstDeleteFails = new AtomicBoolean(true);
        doAnswer(invocation -> {
            FileDetail image = invocation.getArgument(0);
            objects.add(image.getObjectKey());
            if (objects.size() == 2) {
                throw new ImageStorageException();
            }
            return null;
        }).when(storage).put(any(), any());
        doAnswer(invocation -> {
            if (firstDeleteFails.getAndSet(false)) {
                throw new ImageStorageException();
            }
            objects.remove(invocation.<String>getArgument(0));
            return null;
        }).when(storage).delete(anyString(), eq(FileVisibility.PRIVATE));

        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", png);
        byte[] bytes = png.toByteArray();
        long previousGroups = groups.count();
        assertThatThrownBy(() -> uploads.uploadImages(1L, FileVisibility.PRIVATE, List.of(bytes, bytes)))
                .isInstanceOf(ApiException.class);
        assertThat(groups.count()).isEqualTo(previousGroups);
        assertThat(cleanupTasks.findAll()).singleElement().satisfies(task -> {
            assertThat(objects).containsExactly(task.getObjectKey());
            assertThat(task.getVisibility()).isEqualTo(FileVisibility.PRIVATE);
        });
        String remainingKey = objects.iterator().next();

        cleanup.retryPending();
        assertThat(objects).containsExactly(remainingKey);

        jdbc.update("update " + SCHEMA + ".image_cleanup_tasks set retry_at = current_timestamp - interval '1 second'"
                + " where object_key = ?", remainingKey);
        cleanup.retryPending();

        verify(storage, times(2)).delete(remainingKey, FileVisibility.PRIVATE);
        assertThat(objects).isEmpty();
        assertThat(cleanupTasks.count()).isZero();
    }
}
