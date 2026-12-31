package com.careely.community.service;

import com.careely.community.domain.QuestionPost;
import com.careely.community.domain.enums.QuestionPostStatus;
import com.careely.community.dto.request.QuestionPostDraftRequest;
import com.careely.community.dto.response.QuestionPostResponse;
import com.careely.community.dto.response.QuestionPostSummaryResponse;
import com.careely.community.repository.QuestionPostRepository;
import com.careely.spring.error.enums.CommonApiErrorCode;
import com.careely.spring.exception.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 질문 게시글의 공개 조회와 작성자·관리자 변경 작업의 트랜잭션을 관리한다.
 */
@Service
@Transactional(readOnly = true)
public class QuestionPostService {

    private final QuestionPostRepository posts;

    public QuestionPostService(QuestionPostRepository posts) {
        this.posts = posts;
    }

    @Transactional
    public QuestionPostResponse createQuestionPost(Long authorId, QuestionPostDraftRequest request) {
        QuestionPost draft = QuestionPost.draft(
            authorId, null, request.title(), request.category(), request.questionText(),
            request.contextText(), request.authorAnswerText()
        );
        return QuestionPostResponse.from(posts.save(draft));
    }

    public QuestionPostResponse getQuestionPost(Long id) {
        return posts.findByIdAndStatus(id, QuestionPostStatus.PUBLISHED)
            .map(QuestionPostResponse::from)
            .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
    }

    public List<QuestionPostSummaryResponse> listQuestionPosts(String category, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "publishedAt", "id"));
        List<QuestionPost> published = category == null
            ? posts.findAllByStatus(QuestionPostStatus.PUBLISHED, pageable)
            : posts.findAllByStatusAndCategory(QuestionPostStatus.PUBLISHED, category, pageable);
        return published.stream().map(QuestionPostSummaryResponse::from).toList();
    }

    @Transactional
    public void updateQuestionPost(Long id, Long authorId, QuestionPostDraftRequest request) {
        getOwnedPostForUpdate(id, authorId).reviseDraft(
            request.title(), request.category(), request.questionText(), request.contextText(), request.authorAnswerText()
        );
    }

    @Transactional
    public void publishQuestionPost(Long id, Long authorId) {
        getOwnedPostForUpdate(id, authorId).publish(Instant.now());
    }

    @Transactional
    public void hideQuestionPost(Long id) {
        getPostForUpdate(id).hide();
    }

    @Transactional
    public void deleteQuestionPost(Long id, Long authorId) {
        getOwnedPostForUpdate(id, authorId).delete();
    }

    private QuestionPost getOwnedPostForUpdate(Long id, Long authorId) {
        QuestionPost post = getPostForUpdate(id);
        if (!post.isAuthoredBy(authorId)) {
            throw new ApiException(CommonApiErrorCode.FORBIDDEN);
        }
        return post;
    }

    private QuestionPost getPostForUpdate(Long id) {
        return posts.findByIdForUpdate(id)
            .filter(post -> post.getStatus() != QuestionPostStatus.DELETED)
            .orElseThrow(() -> new ApiException(CommonApiErrorCode.NOT_FOUND));
    }
}
