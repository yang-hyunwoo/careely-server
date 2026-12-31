package com.careely.community.controller;

import com.careely.community.controller.docs.AdminQuestionPostApi;
import com.careely.community.security.CurrentAdminAuthorization;
import com.careely.community.service.QuestionPostService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자의 숨김 요청을 서비스로 전달한다.
 */
@RestController
@RequestMapping("/api/admin/community/question-posts")
public class AdminQuestionPostController implements AdminQuestionPostApi {

    private final QuestionPostService posts;
    private final CurrentAdminAuthorization administrators;

    public AdminQuestionPostController(QuestionPostService posts, CurrentAdminAuthorization administrators) {
        this.posts = posts;
        this.administrators = administrators;
    }

    @Override
    @PostMapping("/{id}/hide")
    public ResponseEntity<Void> hideQuestionPost(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        administrators.requireActiveAdmin(jwt);
        posts.hideQuestionPost(id);
        return ResponseEntity.noContent().build();
    }

}
