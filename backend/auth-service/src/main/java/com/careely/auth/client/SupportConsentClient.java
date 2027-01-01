package com.careely.auth.client;

import com.careely.auth.config.ConsentPolicy;
import com.careely.auth.domain.enums.ConsentType;
import com.careely.auth.service.AuthErrorCode;
import com.careely.auth.service.PublishedConsentDocuments;
import com.careely.spring.exception.ApiException;
import com.careely.spring.trace.RequestIdPropagationInterceptor;
import java.util.List;
import org.jsoup.Jsoup;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Support 공개 약관 응답을 가입 동의 문서로 변환한다. */
@Component
public class SupportConsentClient implements PublishedConsentDocuments {

    private final RestClient support;

    public SupportConsentClient(ConsentPolicy policy) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(2000);
        support = RestClient.builder()
                .baseUrl(policy.supportUrl())
                .requestFactory(factory)
                .requestInterceptor(new RequestIdPropagationInterceptor())
                .build();
    }

    @Override
    public List<Document> getPublishedDocuments() {
        try {
            return List.of(
                    getPublishedDocument("TERMS", ConsentType.TERMS),
                    getPublishedDocument("PRIVACY_POLICY", ConsentType.PRIVACY),
                    getPublishedDocument("PRIVACY_COLLECTION_CONSENT", ConsentType.PRIVACY_COLLECTION_CONSENT));
        } catch (RestClientException exception) {
            throw new ApiException(AuthErrorCode.CONSENT_POLICY_UNAVAILABLE);
        }
    }

    private Document getPublishedDocument(String documentType, ConsentType type) {
        var response = support.get()
                .uri("/api/support/v1/terms/{documentType}", documentType)
                .retrieve()
                .body(PublishedResponse.class);
        var term = response == null ? null : response.data();
        if (term == null || !documentType.equals(term.documentType())
                || term.version() == null || term.version().isBlank() || term.version().length() > 30
                || term.bodyHtml() == null) {
            throw new ApiException(AuthErrorCode.CONSENT_POLICY_UNAVAILABLE);
        }
        var body = Jsoup.parseBodyFragment(term.bodyHtml()).body();
        for (var block : body.select("p, li, h1, h2, h3, h4, blockquote, tr")) {
            block.appendText("\n");
        }
        String text = body.wholeText().strip();
        if (text.isBlank()) {
            throw new ApiException(AuthErrorCode.CONSENT_POLICY_UNAVAILABLE);
        }
        return new Document(type, term.version(), text);
    }

    private record PublishedResponse(PublishedTerm data) {
    }

    private record PublishedTerm(String documentType, String version, String bodyHtml) {
    }
}
