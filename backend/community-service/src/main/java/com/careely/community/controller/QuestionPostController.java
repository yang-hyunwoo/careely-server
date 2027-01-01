package com.careely.community.controller;

import com.careely.community.controller.docs.QuestionPostApi;
import com.careely.community.dto.request.QuestionPostDraftRequest;
import com.careely.community.dto.response.QuestionPostResponse;
import com.careely.community.dto.response.QuestionPostSummaryResponse;
import com.careely.spring.dto.response.Response;
import com.careely.spring.security.CurrentSubject;
import com.careely.community.service.QuestionPostService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 질문 게시글의 공개 조회와 작성자 요청을 서비스로 전달한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/community/question-posts", "/api/community/v1/question-posts"})
public class QuestionPostController implements QuestionPostApi {

    private final QuestionPostService posts;

    @Override
    @PostMapping
    public ResponseEntity<Response<QuestionPostResponse>> createQuestionPost(
        @CurrentSubject Long actorId,
        @RequestBody QuestionPostDraftRequest request
    ) {
        return Response.create(
            "질문 게시글 초안을 생성했습니다.", posts.createQuestionPost(actorId, request)
        );
    }

    @Override
    @GetMapping
    public ResponseEntity<Response<List<QuestionPostSummaryResponse>>> listQuestionPosts(
        @RequestParam(required = false) String category,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return Response.ok("질문 게시글 목록을 조회했습니다.", posts.listQuestionPosts(category, page, size));
    }

    @Override
    @GetMapping("/{id}")
    public ResponseEntity<Response<QuestionPostResponse>> getQuestionPost(@PathVariable Long id) {
        return Response.ok("질문 게시글을 조회했습니다.", posts.getQuestionPost(id));
    }

    @Override
    @PutMapping("/{id}")
    public ResponseEntity<Void> updateQuestionPost(
        @PathVariable Long id,
        @CurrentSubject Long actorId,
        @RequestBody QuestionPostDraftRequest request
    ) {
        posts.updateQuestionPost(id, actorId, request);
        return Response.noContent();
    }

    @Override
    @PostMapping("/{id}/publish")
    public ResponseEntity<Void> publishQuestionPost(
        @PathVariable Long id,
        @CurrentSubject Long actorId
    ) {
        posts.publishQuestionPost(id, actorId);
        return Response.noContent();
    }

    @Override
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteQuestionPost(
        @PathVariable Long id,
        @CurrentSubject Long actorId
    ) {
        posts.deleteQuestionPost(id, actorId);
        return Response.noContent();
    }
}
