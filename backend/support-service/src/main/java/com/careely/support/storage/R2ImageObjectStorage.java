package com.careely.support.storage;

import com.careely.support.domain.FileDetail;
import com.careely.support.domain.enums.FileVisibility;
import com.careely.support.exception.ImageStorageException;
import com.careely.support.service.ImageObjectStorage;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** 이미지 가시성에 따라 지정된 R2 버킷에 접근한다. */
@Component
class R2ImageObjectStorage implements ImageObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(R2ImageObjectStorage.class);

    private final S3Client client;
    private final S3Presigner presigner;
    private final String publicBucket;
    private final String privateBucket;

    R2ImageObjectStorage(
        @Lazy S3Client client,
        @Lazy S3Presigner presigner,
        @Value("${SUPPORT_R2_PUBLIC_BUCKET:}") String publicBucket,
        @Value("${SUPPORT_R2_PRIVATE_BUCKET:}") String privateBucket
    ) {
        this.client = client;
        this.presigner = presigner;
        this.publicBucket = publicBucket;
        this.privateBucket = privateBucket;
    }

    @Override
    public void put(FileDetail image, byte[] bytes) {
        String bucket = bucketFor(image.visibility());
        execute(() -> client.putObject(request -> request.bucket(bucket)
                .key(image.getObjectKey())
                .contentType(image.getContentType())
                .cacheControl("no-store"), RequestBody.fromBytes(bytes)));
    }

    @Override
    public byte[] read(FileDetail image) {
        String bucket = bucketFor(image.visibility());
        try (var response = execute(() -> client.getObject(
                request -> request.bucket(bucket).key(image.getObjectKey())))) {
            byte[] bytes = response.readNBytes(Math.toIntExact(image.getByteSize()) + 1);
            if (bytes.length != image.getByteSize()) {
                throw new ImageStorageException();
            }
            return bytes;
        } catch (IOException failure) {
            throw new ImageStorageException();
        }
    }

    @Override
    public SignedImageUrl signPrivateRead(FileDetail image, Duration validity) {
        if (image.visibility() != FileVisibility.PRIVATE) {
            throw new ImageStorageException();
        }
        String bucket = bucketFor(image.visibility());
        var signed = execute(() -> presigner.presignGetObject(request -> request
                .signatureDuration(validity)
                .getObjectRequest(object -> object.bucket(bucket).key(image.getObjectKey()))));
        return new SignedImageUrl(URI.create(signed.url().toExternalForm()), signed.expiration());
    }

    @Override
    public void delete(String objectKey, FileVisibility visibility) {
        String bucket = bucketFor(visibility);
        execute(() -> client.deleteObject(request -> request.bucket(bucket).key(objectKey)));
    }

    private String bucketFor(FileVisibility visibility) {
        if (publicBucket.isBlank() || privateBucket.isBlank() || publicBucket.equals(privateBucket)) {
            throw new ImageStorageException();
        }
        return visibility == FileVisibility.PUBLIC ? publicBucket : privateBucket;
    }

    private <T> T execute(Supplier<T> request) {
        try {
            return request.get();
        } catch (SdkException | BeanCreationException failure) {
            log.warn("R2 이미지 요청 실패. type={}", failure.getClass().getSimpleName());
            throw new ImageStorageException();
        }
    }
}
