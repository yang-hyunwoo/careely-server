package com.careely.support;

import com.careely.core.exception.DomainException;
import com.careely.spring.exception.ApiException;
import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermError;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermVersionRepository;
import com.careely.support.service.TermRegistrationService;
import com.careely.support.service.TermQueryService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 실행마다 생성하는 전용 PostgreSQL 스키마에서 약관 트랜잭션을 검증한다. */
@EnabledIfEnvironmentVariable(named = "SUPPORT_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
    "spring.datasource.url=${SUPPORT_TEST_DB_URL}",
    "spring.datasource.username=${SUPPORT_TEST_DB_USERNAME}",
    "spring.datasource.password=${SUPPORT_TEST_DB_PASSWORD:}",
    "INTERNAL_SERVICE_TOKEN=support-internal-token-test-value-001"
})
class TermRegistrationPostgresTest {

    private static final LocalDate EFFECTIVE_DATE = LocalDate.of(2027, 1, 1);
    private static final String TEST_SCHEMA = "support_terms_test_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private TermRegistrationService registrations;

    @Autowired
    private TermQueryService queries;

    @Autowired
    private TermVersionRepository versions;

    @Autowired
    private EntityManager entities;

    @DynamicPropertySource
    static void configureTestSchema(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.schemas", () -> TEST_SCHEMA);
        properties.add("spring.flyway.default-schema", () -> TEST_SCHEMA);
        properties.add("spring.jpa.properties.hibernate.default_schema", () -> TEST_SCHEMA);
    }

    @BeforeEach
    void clearTermVersions() {
        versions.deleteAllInBatch();
    }

    @Test
    @Transactional
    void clearingVersionsLeavesSameNamedTableOutsideTestSchemaIntact() {
        register(TermDocumentType.TERMS, false);
        entities.createNativeQuery("create temporary table term_versions (id bigint) on commit drop").executeUpdate();
        entities.createNativeQuery("insert into pg_temp.term_versions (id) values (1)").executeUpdate();

        clearTermVersions();

        assertThat(versions.count()).isZero();
        assertThat(entities.createNativeQuery("select count(*) from pg_temp.term_versions", Long.class)
                .getSingleResult()).isEqualTo(1L);
    }

    @Test
    void editsOnlyExistingDraftsWithoutAllocatingAnotherVersion() {
        var draft = register(TermDocumentType.TERMS, false);
        LocalDate newEffectiveDate = EFFECTIVE_DATE.plusDays(7);

        assertThatThrownBy(() -> registrations.updateDraft(draft.getId(), "<script>ignored()</script>", newEffectiveDate))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode().code()).isEqualTo("INVALID_REQUEST"));
        assertThat(queries.getTerm(draft.getId()).getBodyHtml()).isEqualTo("<p>약관</p>");

        registrations.updateDraft(draft.getId(), "<p onclick=\"ignored()\">수정</p>", newEffectiveDate);
        var updated = queries.getTerm(draft.getId());
        assertThat(updated.getDocumentType()).isEqualTo(draft.getDocumentType());
        assertThat(updated.getVersion()).isEqualTo("v1.0");
        assertThat(updated.getEffectiveDate()).isEqualTo(newEffectiveDate);
        assertThat(updated.getBodyHtml()).isEqualTo("<p>수정</p>");
        assertThat(updated.getStatus()).isEqualTo(TermStatus.DRAFT);
        assertThat(queries.listTerms(PageRequest.of(0, 10), null, null, null).getTotalElements()).isEqualTo(1);

        registrations.publishDraft(draft.getId());
        assertDraftEditConflict(draft.getId());
        register(TermDocumentType.TERMS, true);
        assertDraftEditConflict(draft.getId());
        assertThat(queries.getTerm(draft.getId()).getBodyHtml()).isEqualTo("<p>수정</p>");
        assertThatThrownBy(() -> registrations.updateDraft(Long.MAX_VALUE, "<p>약관</p>", newEffectiveDate))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode().httpStatus()).isEqualTo(404));
    }

    @Test
    void concurrentEditDoesNotChangeBodyAfterPublication() throws Exception {
        var draft = register(TermDocumentType.TERMS, false);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var publication = executor.submit(() -> {
                start.await();
                return registrations.publishDraft(draft.getId());
            });
            var edit = executor.submit(() -> {
                start.await();
                return registrations.updateDraft(draft.getId(), "<p>수정</p>", EFFECTIVE_DATE.plusDays(1));
            });
            start.countDown();

            var published = publication.get(15, TimeUnit.SECONDS);
            try {
                var updated = edit.get(15, TimeUnit.SECONDS);
                assertThat(published.getBodyHtml()).isEqualTo(updated.getBodyHtml());
                assertThat(published.getEffectiveDate()).isEqualTo(updated.getEffectiveDate());
            } catch (ExecutionException exception) {
                assertThat(exception.getCause()).isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.EDIT_REQUIRES_DRAFT));
                assertThat(published.getBodyHtml()).isEqualTo("<p>약관</p>");
            }
            assertThat(queries.getTerm(draft.getId()).getBodyHtml()).isEqualTo(published.getBodyHtml());
            assertThat(queries.getTerm(draft.getId()).getStatus()).isEqualTo(TermStatus.PUBLISHED);
        }
    }

    private void assertDraftEditConflict(Long id) {
        assertThatThrownBy(() -> registrations.updateDraft(id, "<p>변경 금지</p>", EFFECTIVE_DATE))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.EDIT_REQUIRES_DRAFT));
    }

    @Test
    void draftsKeepCurrentPublicationAndPublishingExpiresOnlySameDocumentType() {
        TermVersion initial = register(TermDocumentType.TERMS, true);
        TermVersion draft = register(TermDocumentType.TERMS, false);
        TermVersion privacy = register(TermDocumentType.PRIVACY_POLICY, true);

        assertThat(initial.getVersion()).isEqualTo("v1.0");
        assertThat(draft.getVersion()).isEqualTo("v1.1");
        assertThat(privacy.getVersion()).isEqualTo("v1.0");
        assertThat(statusOf(initial)).isEqualTo(TermStatus.PUBLISHED);

        TermVersion promoted = registrations.publishDraft(draft.getId());

        assertThat(promoted.getId()).isEqualTo(draft.getId());
        assertThat(promoted.getVersion()).isEqualTo("v1.1");
        assertThat(promoted.getEffectiveDate()).isEqualTo(EFFECTIVE_DATE);
        assertThat(statusOf(draft)).isEqualTo(TermStatus.PUBLISHED);
        assertThat(statusOf(initial)).isEqualTo(TermStatus.EXPIRED);
        assertThat(statusOf(privacy)).isEqualTo(TermStatus.PUBLISHED);

        TermVersion replacement = register(TermDocumentType.TERMS, true);
        assertThat(replacement.getVersion()).isEqualTo("v1.2");
        assertThat(statusOf(draft)).isEqualTo(TermStatus.EXPIRED);
        assertThat(statusOf(replacement)).isEqualTo(TermStatus.PUBLISHED);

        assertThatThrownBy(() -> registrations.publishDraft(draft.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_DRAFT));
        assertThatThrownBy(() -> registrations.publishDraft(replacement.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_DRAFT));
        assertThatThrownBy(() -> registrations.publishDraft(Long.MAX_VALUE))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getErrorCode().httpStatus())
                        .isEqualTo(404));

        TermVersion blankDraft = registrations.registerTerms(TermDocumentType.TERMS, " ", EFFECTIVE_DATE, false, 1L);
        assertThat(blankDraft.getVersion()).isEqualTo("v1.3");
        assertThatThrownBy(() -> registrations.publishDraft(blankDraft.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_BODY));
        assertThat(statusOf(replacement)).isEqualTo(TermStatus.PUBLISHED);
        assertThat(statusOf(blankDraft)).isEqualTo(TermStatus.DRAFT);

        var latest = queries.listTerms(PageRequest.of(0, 2), null, null, null);
        assertThat(latest.getContent()).extracting(version -> version.getId())
                .containsExactly(blankDraft.getId(), replacement.getId());
        assertThat(latest.getContent()).extracting(version -> version.getStatus())
                .containsExactly(TermStatus.DRAFT, TermStatus.PUBLISHED);
        assertThat(latest.hasNext()).isTrue();
        assertThat(queries.listTerms(PageRequest.of(1, 2), null, null, null).getContent()).hasSize(2);

        var expiredTerms = queries.listTerms(PageRequest.of(0, 1), "서비스 이용", TermDocumentType.TERMS,
                TermStatus.EXPIRED);
        assertThat(expiredTerms.getContent()).extracting(version -> version.getId())
                .containsExactly(draft.getId());
        assertThat(expiredTerms.getTotalElements()).isEqualTo(2);
        assertThat(expiredTerms.hasNext()).isTrue();
        var lastExpired = queries.listTerms(PageRequest.of(1, 1), "서비스 이용", TermDocumentType.TERMS,
                TermStatus.EXPIRED);
        assertThat(lastExpired.getContent()).extracting(version -> version.getId())
                .containsExactly(initial.getId());
        assertThat(lastExpired.getTotalElements()).isEqualTo(2);
        assertThat(lastExpired.hasNext()).isFalse();

        var matchedVersion = queries.listTerms(PageRequest.of(0, 1), " V1.1 ", TermDocumentType.TERMS,
                TermStatus.EXPIRED);
        assertThat(matchedVersion.getContent()).extracting(version -> version.getId()).containsExactly(draft.getId());
        assertThat(matchedVersion.getTotalElements()).isEqualTo(1);
        assertThat(queries.listTerms(PageRequest.of(0, 20), "v1.%", null, null)).isEmpty();

        assertSanitizedPublication(replacement);
    }

    @Test
    void rollsVersionFromOnePointNineToTwoPointZeroAndSearchesTheDisplayedVersion() {
        var type = TermDocumentType.TERMS;
        var lastMinor = versions.save(new TermVersion(type, 9, "<p>약관</p>", EFFECTIVE_DATE, 1L, Instant.now()));
        assertThat(lastMinor.getVersion()).isEqualTo("v1.9");

        var firstMajor = register(type, true);
        assertThat(firstMajor.getVersion()).isEqualTo("v2.0");
        assertThat(queries.listTerms(PageRequest.of(0, 20), "V2.0", type, TermStatus.PUBLISHED).getContent())
                .extracting(version -> version.getId()).containsExactly(firstMajor.getId());

        var nextDraft = register(type, false);
        assertThat(nextDraft.getVersion()).isEqualTo("v2.1");
        assertThat(registrations.publishDraft(nextDraft.getId()).getVersion()).isEqualTo("v2.1");
    }

    @Test
    void preservesDiscardedVersionAndRejectsDiscardingPublicationHistory() {
        var type = TermDocumentType.TERMS;
        var expired = register(type, true);
        var published = register(type, true);
        var draft = register(type, false);

        assertThat(registrations.discardDraft(draft.getId()).getVersion()).isEqualTo(draft.getVersion());
        assertThat(statusOf(draft)).isEqualTo(TermStatus.DISCARDED);
        assertThat(queries.listTerms(PageRequest.of(0, 10), null, type, TermStatus.DISCARDED).getContent())
                .extracting(version -> version.getId()).containsExactly(draft.getId());
        for (var version : List.of(expired, published, draft)) {
            assertThatThrownBy(() -> registrations.discardDraft(version.getId()))
                    .isInstanceOfSatisfying(DomainException.class,
                            error -> assertThat(error.reason()).isEqualTo(TermError.DISCARD_REQUIRES_DRAFT));
        }
        assertThatThrownBy(() -> registrations.publishDraft(draft.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_DRAFT));
        assertDraftEditConflict(draft.getId());
        assertThat(statusOf(expired)).isEqualTo(TermStatus.EXPIRED);
        assertThat(statusOf(published)).isEqualTo(TermStatus.PUBLISHED);
        assertThat(register(type, false).getVersionNumber()).isEqualTo(draft.getVersionNumber() + 1);
    }

    @Test
    void excludesDiscardedFromDefaultPagesAndSearchButAllowsExplicitStatusFilter() {
        var type = TermDocumentType.TERMS;
        for (int number = 0; number < 26; number++) {
            var version = register(type, number % 5 == 0);
            if (number == 1 || number == 12 || number == 24) {
                registrations.discardDraft(version.getId());
            }
        }
        register(TermDocumentType.PRIVACY_POLICY, false);
        var firstPage = PageRequest.of(0, 20);
        var nextPage = PageRequest.of(1, 20);

        var all = queries.listTerms(firstPage, null, null, null);
        assertThat(all.getContent()).hasSize(20)
                .extracting(version -> version.getStatus()).doesNotContain(TermStatus.DISCARDED);
        assertThat(all.getTotalElements()).isEqualTo(24);
        assertThat(all.getTotalPages()).isEqualTo(2);
        assertThat(all.hasNext()).isTrue();
        var remaining = queries.listTerms(nextPage, null, null, null);
        assertThat(remaining.getContent()).hasSize(4)
                .extracting(version -> version.getStatus()).doesNotContain(TermStatus.DISCARDED);
        assertThat(remaining.getTotalElements()).isEqualTo(24);
        assertThat(remaining.hasNext()).isFalse();

        var documentSearch = queries.listTerms(firstPage, "서비스 이용", type, null);
        assertThat(documentSearch.getContent()).hasSize(20)
                .extracting(version -> version.getStatus()).doesNotContain(TermStatus.DISCARDED);
        assertThat(documentSearch.getTotalElements()).isEqualTo(23);
        assertThat(documentSearch.getTotalPages()).isEqualTo(2);
        assertThat(documentSearch.hasNext()).isTrue();
        assertThat(queries.listTerms(firstPage, "v2.2", type, null)).isEmpty();

        var discarded = queries.listTerms(firstPage, "서비스 이용", type, TermStatus.DISCARDED);
        assertThat(discarded.getContent()).extracting(version -> version.getVersion())
                .containsExactly("v3.4", "v2.2", "v1.1");
        assertThat(discarded.getTotalElements()).isEqualTo(3);
        assertThat(discarded.getTotalPages()).isEqualTo(1);
        assertThat(discarded.hasNext()).isFalse();
        assertThat(queries.listTerms(firstPage, "v2.2", type, TermStatus.DISCARDED).getTotalElements()).isEqualTo(1);
        assertThat(queries.listTerms(firstPage, null, type, TermStatus.DRAFT).getTotalElements()).isEqualTo(17);
        assertThat(queries.listTerms(firstPage, null, type, TermStatus.PUBLISHED).getTotalElements()).isEqualTo(1);
        assertThat(queries.listTerms(firstPage, null, type, TermStatus.EXPIRED).getTotalElements()).isEqualTo(5);
    }

    @Test
    void concurrentDiscardAndPublishAllowOnlyOneTransition() throws Exception {
        var draft = register(TermDocumentType.TERMS, false);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var discard = executor.submit(() -> {
                start.await();
                return transitionOutcome(() -> registrations.discardDraft(draft.getId()));
            });
            var publication = executor.submit(() -> {
                start.await();
                return transitionOutcome(() -> registrations.publishDraft(draft.getId()));
            });
            start.countDown();

            var discardOutcome = discard.get(15, TimeUnit.SECONDS);
            var publicationOutcome = publication.get(15, TimeUnit.SECONDS);
            if (discardOutcome == TermStatus.DISCARDED) {
                assertThat(publicationOutcome).isEqualTo(TermError.PUBLISH_REQUIRES_DRAFT);
                assertThat(statusOf(draft)).isEqualTo(TermStatus.DISCARDED);
            } else {
                assertThat(discardOutcome).isEqualTo(TermError.DISCARD_REQUIRES_DRAFT);
                assertThat(publicationOutcome).isEqualTo(TermStatus.PUBLISHED);
                assertThat(statusOf(draft)).isEqualTo(TermStatus.PUBLISHED);
            }
        }
    }

    private Enum<?> transitionOutcome(Supplier<TermVersion> transition) {
        try {
            return transition.get().getStatus();
        } catch (DomainException error) {
            return error.reason();
        }
    }

    @Test
    void rejectsPublishingOlderDraftAcrossMajorVersionsWithoutChangingPublication() {
        var type = TermDocumentType.TERMS;
        var oldDraft = versions.save(new TermVersion(type, 89, "<p>이전 초안</p>", EFFECTIVE_DATE, 1L, Instant.now()));
        var current = register(type, true);
        assertThat(oldDraft.getVersion()).isEqualTo("v9.9");
        assertThat(current.getVersion()).isEqualTo("v10.0");

        registrations.updateDraft(oldDraft.getId(), "<p>수정한 초안</p>", EFFECTIVE_DATE);
        assertThatThrownBy(() -> registrations.publishDraft(oldDraft.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_VERSION_BEHIND_CURRENT));
        assertThat(queries.getTerm(oldDraft.getId()).getBodyHtml()).isEqualTo("<p>수정한 초안</p>");
        assertThat(statusOf(oldDraft)).isEqualTo(TermStatus.DRAFT);
        assertThat(queries.getPublishedTerm(type).getId()).isEqualTo(current.getId());

        var otherType = registrations.publishDraft(register(TermDocumentType.PRIVACY_POLICY, false).getId());
        assertThat(otherType.getStatus()).isEqualTo(TermStatus.PUBLISHED);
        assertThat(statusOf(current)).isEqualTo(TermStatus.PUBLISHED);

        var newerDraft = register(type, false);
        var published = registrations.publishDraft(newerDraft.getId());
        assertThat(published.getVersion()).isEqualTo("v10.1");
        assertThat(published.getStatus()).isEqualTo(TermStatus.PUBLISHED);
        assertThat(statusOf(current)).isEqualTo(TermStatus.EXPIRED);
    }

    private void assertSanitizedPublication(TermVersion published) {
        var type = TermDocumentType.TERMS;
        assertThatThrownBy(() -> registrations.registerTerms(type, "<script>ignored()</script>",
                EFFECTIVE_DATE, false, 1L))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getErrorCode().httpStatus())
                        .isEqualTo(400));

        var cleanDraft = registrations.registerTerms(type, "<p onclick=\"ignored()\"><strong>약관</strong></p>",
                EFFECTIVE_DATE, false, 1L);
        assertThat(cleanDraft.getVersion()).isEqualTo("v1.4");
        assertThat(versions.findById(cleanDraft.getId()).orElseThrow().getBodyHtml())
                .isEqualTo("<p><strong>약관</strong></p>");

        var emptyEditorDraft = registrations.registerTerms(type, "<p><br></p>", EFFECTIVE_DATE, false, 1L);
        assertThat(versions.findById(emptyEditorDraft.getId()).orElseThrow().getBodyHtml()).isEmpty();
        assertThatThrownBy(() -> registrations.publishDraft(emptyEditorDraft.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_BODY));
        assertThat(statusOf(emptyEditorDraft)).isEqualTo(TermStatus.DRAFT);
        assertThat(statusOf(published)).isEqualTo(TermStatus.PUBLISHED);

        var legacyDraft = versions.save(new TermVersion(type, 6, "<p>&nbsp;</p><script>ignored()</script>",
                EFFECTIVE_DATE, 1L, Instant.now()));
        assertThatThrownBy(() -> registrations.publishDraft(legacyDraft.getId()))
                .isInstanceOfSatisfying(DomainException.class,
                        error -> assertThat(error.reason()).isEqualTo(TermError.PUBLISH_REQUIRES_BODY));
        assertThat(statusOf(legacyDraft)).isEqualTo(TermStatus.DRAFT);
        assertThat(statusOf(published)).isEqualTo(TermStatus.PUBLISHED);

        var publishableLegacyDraft = versions.save(new TermVersion(type, 7,
                "<p onclick=\"ignored()\"><strong>약관</strong></p><script>ignored()</script>",
                EFFECTIVE_DATE, 1L, Instant.now()));
        registrations.publishDraft(publishableLegacyDraft.getId());

        var storedPublication = versions.findById(publishableLegacyDraft.getId()).orElseThrow();
        assertThat(storedPublication.getBodyHtml()).isEqualTo("<p><strong>약관</strong></p>");
        assertThat(storedPublication.getStatus()).isEqualTo(TermStatus.PUBLISHED);
        assertThat(statusOf(published)).isEqualTo(TermStatus.EXPIRED);
    }

    @Test
    void concurrentFirstPublicationsAllocateDistinctVersions() throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> register(TermDocumentType.PRIVACY_COLLECTION_CONSENT, true));
            var second = executor.submit(() -> register(TermDocumentType.PRIVACY_COLLECTION_CONSENT, true));
            TermVersion firstResult = first.get(15, TimeUnit.SECONDS);
            TermVersion secondResult = second.get(15, TimeUnit.SECONDS);

            assertThat(firstResult.getVersion()).isNotEqualTo(secondResult.getVersion());
            assertThat(statusOf(firstResult)).isNotEqualTo(statusOf(secondResult));
            assertThat(versions.findByDocumentTypeAndStatus(
                    TermDocumentType.PRIVACY_COLLECTION_CONSENT, TermStatus.PUBLISHED))
                    .get().extracting(TermVersion::getVersion).isEqualTo("v1.1");
        }
    }

    private TermVersion register(TermDocumentType documentType, boolean publish) {
        return registrations.registerTerms(documentType, "<p>약관</p>", EFFECTIVE_DATE, publish, 1L);
    }

    private TermStatus statusOf(TermVersion version) {
        return versions.findById(version.getId()).orElseThrow().getStatus();
    }
}
