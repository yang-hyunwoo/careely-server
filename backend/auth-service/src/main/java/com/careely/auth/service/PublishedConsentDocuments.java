package com.careely.auth.service;

import com.careely.auth.domain.enums.ConsentType;
import java.util.List;

/** 게시 중인 필수 가입 문서를 제공한다. */
public interface PublishedConsentDocuments {

    List<Document> getPublishedDocuments();

    /** 가입 화면에 표시할 문서의 버전과 일반 텍스트 본문이다. */
    record Document(ConsentType type, String version, String body, String bodyHtml) {
    }
}
