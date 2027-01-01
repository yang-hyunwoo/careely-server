package com.careely.spring.exception;

import com.careely.jpa.pagination.PageRequests;
import com.careely.core.exception.DomainException;
import com.careely.spring.dto.response.Response;
import com.careely.spring.error.enums.CommonApiErrorCode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * MVC가 공통 응답 형식과 한국어 검증 메시지를 반환하는지 검증한다.
 */
@SpringBootTest(classes = ApiExceptionHandlerTests.TestApplication.class)
@AutoConfigureMockMvc(addFilters = false)
class ApiExceptionHandlerTests {

    @Test
    void mapsDomainExceptionThroughServiceMapper() throws Exception {
        mvc.perform(post("/domain-error"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.httpCode").value(400))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));
    }

    @Test
    void returnsSafeInternalErrorForUnmappedDomainException() throws Exception {
        mvc.perform(post("/unmapped-domain-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errCode").value("INTERNAL_ERROR"));
    }

    @Test
    void mapsInvalidPageOffsetToBadRequest() throws Exception {
        mvc.perform(post("/invalid-page"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));
    }

    private final MockMvc mvc;

    @Autowired
    ApiExceptionHandlerTests(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    void returnsFieldErrorsWithoutRejectedInput() throws Exception {
        mvc.perform(post("/examples")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.resultCode").value("ERROR"))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.data[0].field").value("name"))
                .andExpect(jsonPath("$.data[0].message").value("필수 입력 항목입니다."));
    }

    @Test
    void interpolatesValidationConstraintArguments() throws Exception {
        mvc.perform(post("/names")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"a\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data[0].message").value("길이는 2자 이상 4자 이하여야 합니다."));
    }

    @Test
    void resolvesServiceSpecificValidationMessage() throws Exception {
        mvc.perform(post("/service-names")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data[0].message").value("서비스 필수 항목입니다."));
    }

    @Test
    void overridesCommonValidationMessageInService() throws Exception {
        mvc.perform(post("/emails")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"invalid\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data[0].message").value("서비스 이메일 형식을 확인해 주세요."));
    }

    @Test
    void returnsSafeMessageForMalformedJson() throws Exception {
        mvc.perform(post("/examples")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("요청 내용을 확인해 주세요."));
    }

    @Test
    void mapsApiExceptionToItsStatusAndCode() throws Exception {
        mvc.perform(post("/examples")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"forbidden\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errCode").value("FORBIDDEN"));
    }

    @Test
    void hidesUnexpectedExceptionDetails() throws Exception {
        mvc.perform(post("/examples")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"failure\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errCode").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("요청을 처리하지 못했습니다."));
    }

    @Test
    void preservesNotFoundStatus() throws Exception {
        mvc.perform(get("/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errCode").value("NOT_FOUND"));
    }

    @Test
    void preservesMethodNotAllowedStatus() throws Exception {
        mvc.perform(get("/examples"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.errCode").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void preservesUnsupportedMediaTypeStatus() throws Exception {
        mvc.perform(post("/examples").contentType(MediaType.TEXT_PLAIN).content("name"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.httpCode").value(415))
                .andExpect(jsonPath("$.errCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));
    }

    /**
     * 공통 MVC 자동 설정을 불러오는 테스트 애플리케이션이다.
     */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(ExampleController.class)
    static class TestApplication {

        @Bean
        DomainExceptionMapper domainExceptionMapper() {
            return exception -> exception.reason() == TestDomainReason.INVALID
                    ? Optional.of(CommonApiErrorCode.INVALID_REQUEST)
                    : Optional.empty();
        }
    }

    /** 테스트에서 사용하는 매핑 대상과 미등록 도메인 사유다. */
    enum TestDomainReason {
        INVALID,
        UNMAPPED
    }

    /**
     * 검증 오류와 API 예외를 재현하는 테스트용 요청 경로다.
     */
    @RestController
    static class ExampleController {

        @PostMapping("/domain-error")
        void domainError() {
            throw new DomainException(TestDomainReason.INVALID);
        }

        @PostMapping("/unmapped-domain-error")
        void unmappedDomainError() {
            throw new DomainException(TestDomainReason.UNMAPPED);
        }

        @PostMapping("/invalid-page")
        void invalidPage() {
            PageRequests.of(Integer.MAX_VALUE, 2, Sort.unsorted());
        }

        @PostMapping("/examples")
        ResponseEntity<Response<String>> createExample(@Valid @RequestBody ExampleRequest request) {
            if ("forbidden".equals(request.name())) {
                throw new ApiException(CommonApiErrorCode.FORBIDDEN);
            }
            if ("failure".equals(request.name())) {
                throw new IllegalStateException("sensitive failure detail");
            }
            return Response.ok("생성했습니다.", request.name());
        }

        @PostMapping("/names")
        ResponseEntity<Response<String>> createName(@Valid @RequestBody NameRequest request) {
            return Response.ok("생성했습니다.", request.name());
        }

        @PostMapping("/service-names")
        ResponseEntity<Response<String>> createServiceName(@Valid @RequestBody ServiceNameRequest request) {
            return Response.ok("생성했습니다.", request.name());
        }

        @PostMapping("/emails")
        ResponseEntity<Response<String>> createEmail(@Valid @RequestBody EmailRequest request) {
            return Response.ok("생성했습니다.", request.email());
        }
    }

    /**
     * 필수 입력 검증을 위한 요청이다.
     */
    record ExampleRequest(
        @NotBlank
        String name
    ) {
    }

    /**
     * 검증 메시지에 길이 제약이 보간되는지 확인하는 요청이다.
     */
    record NameRequest(
        @Size(min = 2, max = 4)
        String name
    ) {
    }

    /**
     * 서비스 전용 검증 메시지 키를 사용하는 요청이다.
     */
    record ServiceNameRequest(
        @NotBlank(message = "{validation.service.required}")
        String name
    ) {
    }

    /**
     * 서비스에서 공통 이메일 검증 메시지를 덮어쓰는지 확인하는 요청이다.
     */
    record EmailRequest(
        @Email
        String email
    ) {
    }
}
