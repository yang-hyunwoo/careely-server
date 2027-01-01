package com.careely.support.repository.querydsl;

import com.careely.support.domain.QTermVersion;
import com.careely.support.domain.TermVersion;
import com.careely.support.domain.enums.TermDocumentType;
import com.careely.support.domain.enums.TermStatus;
import com.careely.support.repository.TermVersionSearchRepository;
import com.careely.support.repository.TermVersionSummary;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

/** 약관 검색 조건을 목록 조회와 전체 건수 조회에 동일하게 적용한다. */
@Repository
public class QuerydslTermVersionSearchRepository implements TermVersionSearchRepository {

    private static final Map<TermDocumentType, String> DOCUMENT_TITLES = Map.of(
            TermDocumentType.TERMS, "서비스 이용약관",
            TermDocumentType.PRIVACY_POLICY, "개인정보 처리방침",
            TermDocumentType.PRIVACY_COLLECTION_CONSENT, "개인정보 수집·이용 동의");

    private final JPAQueryFactory queries;

    public QuerydslTermVersionSearchRepository(EntityManager entityManager) {
        this.queries = new JPAQueryFactory(entityManager);
    }

    @Override
    public Page<TermVersionSummary> searchTerms(
        Pageable pageable,
        String keyword,
        TermDocumentType documentType,
        TermStatus status
    ) {
        var version = QTermVersion.termVersion;
        var filters = new BooleanBuilder();
        if (documentType != null) {
            filters.and(version.documentType.eq(documentType));
        }
        filters.and(status == null ? version.status.ne(TermStatus.DISCARDED) : version.status.eq(status));
        if (keyword != null && !keyword.isBlank()) {
            filters.and(matchesKeyword(version, keyword.strip()));
        }

        List<? extends TermVersionSummary> rows = queries
                .select(Projections.constructor(TermVersionSummaryRow.class, version.id, version.documentType,
                        version.versionNumber, version.effectiveDate, version.status, version.createdAt))
                .from(version)
                .where(filters)
                .orderBy(version.createdAt.desc(), version.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        return PageableExecutionUtils.getPage(List.copyOf(rows), pageable,
                () -> queries.select(version.count()).from(version).where(filters).fetchOne());
    }

    private BooleanBuilder matchesKeyword(QTermVersion version, String keyword) {
        var versionText = Expressions.stringTemplate(
                "concat('v', str(cast(({0} - mod({0}, {1})) / {1} as long) + 1), '.', str(mod({0}, {1})))",
                version.versionNumber, TermVersion.VERSIONS_PER_MAJOR);
        var matches = new BooleanBuilder(versionText.containsIgnoreCase(keyword));
        var matchingTypes = DOCUMENT_TITLES.entrySet().stream()
                .filter(entry -> entry.getValue().contains(keyword))
                .map(Map.Entry::getKey)
                .toList();
        if (!matchingTypes.isEmpty()) {
            matches.or(version.documentType.in(matchingTypes));
        }
        return matches;
    }
}
