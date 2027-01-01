package com.careely.support.repository;

import com.careely.support.domain.FileGroup;
import com.careely.support.domain.enums.FileVisibility;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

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
}
