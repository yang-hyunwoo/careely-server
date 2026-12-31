package com.careely.community.domain;

import com.careely.community.domain.enums.QuestionPostStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 질문 게시글 초안의 초기 상태와 생성 제약을 검증한다.
 */
class QuestionPostTest {

    @Test
    void createsUnpublishedDraftWithoutSourceTurn() {
        QuestionPost post = QuestionPost.draft(1L, null, "질문 제목", "BACKEND", "질문 본문", null, null);

        assertEquals(1L, post.getAuthorUserId());
        assertEquals("질문 본문", post.getQuestionText());
        assertEquals(QuestionPostStatus.DRAFT, post.getStatus());
        assertNull(post.getPublishedAt());
    }

    @Test
    void rejectsBlankTitle() {
        assertThrows(IllegalArgumentException.class,
            () -> QuestionPost.draft(1L, null, " ", null, null, null, null));
    }

    @Test
    void rejectsQuestionTextBeyondMaximumLength() {
        assertThrows(IllegalArgumentException.class,
            () -> QuestionPost.draft(1L, null, "제목", null, "가".repeat(2_001), null, null));
    }
}
