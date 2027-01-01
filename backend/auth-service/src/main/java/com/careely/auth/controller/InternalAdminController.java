package com.careely.auth.controller;

import com.careely.auth.controller.docs.InternalAdminApi;
import com.careely.spring.dto.response.Response;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 필터 체인의 현재 계정 검증과 관리자 인가를 통과한 내부 호출에 응답한다. */
@Hidden
@RestController
public class InternalAdminController implements InternalAdminApi {

    public static final String PATH = "/internal/auth/admin-access";

    @Override
    @GetMapping(PATH)
    public ResponseEntity<Void> verifyCurrentAdmin() {
        return Response.noContent();
    }
}
