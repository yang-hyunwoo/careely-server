package com.careely.support.exception;

/** 이미지 객체 저장소가 요청을 완료하지 못했음을 나타낸다. */
public class ImageStorageException extends RuntimeException {

    public ImageStorageException() {
        super("이미지 저장소 요청을 완료하지 못했습니다.");
    }
}
