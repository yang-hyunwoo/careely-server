package com.careely.support.config;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** R2 S3 주소에 브라우저에서 사용할 수 있는 만료 GET URL을 서명하는지 검증한다. */
class R2ImageStorageConfigurationTest {

    @Test
    void signsBrowserReadablePathStyleGetWithTenMinuteExpiration() {
        var configuration = new R2ImageStorageConfiguration();
        var credentials = configuration.imageCredentials("test-access-key", "test-secret-key");
        String endpoint = "https://00000000000000000000000000000000.r2.cloudflarestorage.com";

        try (var presigner = configuration.imagePresigner(endpoint, credentials)) {
            var signed = presigner.presignGetObject(request -> request.signatureDuration(Duration.ofMinutes(10))
                    .getObjectRequest(object -> object.bucket("careely-private-dev").key("images/test")));

            assertThat(signed.isBrowserExecutable()).isTrue();
            assertThat(signed.url().toExternalForm()).startsWith(endpoint + "/careely-private-dev/images/test?")
                    .contains("X-Amz-Expires=600", "X-Amz-Signature=");
        }
    }
}
