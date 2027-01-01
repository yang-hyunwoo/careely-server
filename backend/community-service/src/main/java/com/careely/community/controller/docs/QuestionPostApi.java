package com.careely.community.controller.docs;

import com.careely.community.dto.request.QuestionPostDraftRequest;
import com.careely.community.dto.response.QuestionPostResponse;
import com.careely.community.dto.response.QuestionPostSummaryResponse;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

/**
 * 공개 조회 및 작성자 작업용 질문 게시글 API 계약이다.
 */
@Tag(name = "질문 게시글")
public interface QuestionPostApi {

    @Operation(summary = "질문 게시글 초안 생성", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "201", description = "초안 생성 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "권한 부족")
    ResponseEntity<com.careely.spring.dto.response.ApiResponse<QuestionPostResponse>> createQuestionPost(
        @Parameter(hidden = true) Jwt jwt,
        @Valid QuestionPostDraftRequest request
    );

    @Operation(summary = "공개 질문 게시글 목록 조회")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    ResponseEntity<com.careely.spring.dto.response.ApiResponse<List<QuestionPostSummaryResponse>>> listQuestionPosts(
        @Size(max = 40) String category,
        @Min(0) @Max(10_000) int page,
        @Min(1) @Max(100) int size
    );

    @Operation(summary = "공개 질문 게시글 상세 조회")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    @ApiResponse(responseCode = "404", description = "게시글 없음")
    ResponseEntity<com.careely.spring.dto.response.ApiResponse<QuestionPostResponse>> getQuestionPost(@Positive Long id);

    @Operation(summary = "작성자의 질문 게시글 초안 수정", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "처리 성공")
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "권한 부족")
    @ApiResponse(responseCode = "404", description = "게시글 없음")
    @ApiResponse(responseCode = "409", description = "현재 상태 또는 내용으로 처리할 수 없음")
    ResponseEntity<Void> updateQuestionPost(
        @Positive Long id,
        @Parameter(hidden = true) Jwt jwt,
        @Valid QuestionPostDraftRequest request
    );

    @Operation(summary = "작성자의 질문 게시글 게시", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "처리 성공")
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "권한 부족")
    @ApiResponse(responseCode = "404", description = "게시글 없음")
    @ApiResponse(responseCode = "409", description = "현재 상태 또는 내용으로 처리할 수 없음")
    ResponseEntity<Void> publishQuestionPost(@Positive Long id, @Parameter(hidden = true) Jwt jwt);

    @Operation(summary = "작성자의 질문 게시글 삭제", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "처리 성공")
    @ApiResponse(responseCode = "400", description = "잘못된 요청")
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "권한 부족")
    @ApiResponse(responseCode = "404", description = "게시글 없음")
    ResponseEntity<Void> deleteQuestionPost(@Positive Long id, @Parameter(hidden = true) Jwt jwt);
}
