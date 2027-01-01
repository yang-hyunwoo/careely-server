package com.careely.support.service;

import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 실제 이미지 데이터의 형식과 크기를 검사한다. */
@Component
class ImageUploadValidator {

    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 16_000_000;
    private final Set<String> allowedContentTypes;

    ImageUploadValidator(@Value("${careely.support.images.allowed-content-types}") Set<String> allowedContentTypes) {
        this.allowedContentTypes = Set.copyOf(allowedContentTypes);
    }

    String detectContentType(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            throw invalidImage();
        }
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            var reader = readers.next();
            try {
                String contentType = switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "jpeg" -> "image/jpeg";
                    case "png" -> "image/png";
                    case "webp" -> "image/webp";
                    default -> throw invalidImage();
                };
                if (!allowedContentTypes.contains(contentType)) {
                    throw invalidImage();
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
                    throw invalidImage();
                }
                reader.addIIOReadWarningListener((source, warning) -> { throw invalidImage(); });
                reader.read(0);
                return contentType;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException exception) {
            throw invalidImage();
        }
    }

    private ApiException invalidImage() {
        return new ApiException(CommonApiErrorCode.INVALID_REQUEST);
    }
}
