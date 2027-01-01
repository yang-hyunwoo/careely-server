package com.careely.support.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.EnableScheduling;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Support 이미지 저장용 Cloudflare R2 S3 클라이언트를 구성한다. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class R2ImageStorageConfiguration {

    @Bean
    @Lazy
    StaticCredentialsProvider imageCredentials(
        @Value("${SUPPORT_R2_ACCESS_KEY_ID:}") String accessKeyId,
        @Value("${SUPPORT_R2_SECRET_ACCESS_KEY:}") String secretAccessKey
    ) {
        if (accessKeyId.isBlank() || secretAccessKey.isBlank()) {
            throw new IllegalStateException("Support R2 자격 증명 설정을 확인해 주세요.");
        }
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey));
    }

    @Bean
    @Lazy
    S3Client imageS3Client(@Value("${SUPPORT_R2_ENDPOINT:}") String endpoint, StaticCredentialsProvider credentials) {
        return S3Client.builder()
                .endpointOverride(r2Endpoint(endpoint))
                .region(Region.of("auto"))
                .forcePathStyle(true)
                .credentialsProvider(credentials)
                .overrideConfiguration(config -> config
                        .apiCallTimeout(Duration.ofSeconds(10))
                        .apiCallAttemptTimeout(Duration.ofSeconds(4)))
                .build();
    }

    @Bean
    @Lazy
    S3Presigner imagePresigner(
        @Value("${SUPPORT_R2_ENDPOINT:}") String endpoint,
        StaticCredentialsProvider credentials
    ) {
        return S3Presigner.builder()
                .endpointOverride(r2Endpoint(endpoint))
                .region(Region.of("auto"))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true)
                        .checksumValidationEnabled(false).build())
                .credentialsProvider(credentials)
                .build();
    }

    private URI r2Endpoint(String endpoint) {
        if (!endpoint.matches("https://[a-f0-9]{32}(?:\\.(?:eu|fedramp))?\\.r2\\.cloudflarestorage\\.com/?")) {
            throw new IllegalStateException("Support R2 S3 API 엔드포인트 설정을 확인해 주세요.");
        }
        return URI.create(endpoint);
    }
}
