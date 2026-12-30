package com.careely.auth.controller;

import com.careely.auth.controller.docs.AccountApi;
import com.careely.auth.dto.request.RegisterRequest;
import com.careely.auth.dto.response.RegisterResponse;
import com.careely.auth.dto.response.mapper.AccountResponseMapper;
import com.careely.auth.service.AuthAccountService;
import com.careely.spring.dto.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auth 인증 계정의 회원가입 요청을 처리한다.
 */
@RestController
public class AccountController implements AccountApi {

    private final AuthAccountService accounts;

    public AccountController(AuthAccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    @PostMapping(value = "/api/auth/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<RegisterResponse>> registerAccount(@Valid @RequestBody RegisterRequest request) {
        var response = AccountResponseMapper.toRegisterResponse(accounts.registerAccount(request.toCommand()));
        return ResponseEntity.accepted().body(ApiResponse.success("인증 계정을 생성했습니다. 프로필 생성은 대기 중입니다.", response));
    }
}
