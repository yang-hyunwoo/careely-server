# 서비스별 JWT 검증과 보안 오류 응답

> 공통 JWT 검증과 MVC 오류 응답은 `common-security`와 `common-spring`에서 제공합니다. 아래 서비스 연결 절차는 Auth JWKS와 각 서비스의 보호 API를 구현할 때 적용합니다.

`common-security`는 Auth의 JWKS 공개키로 Access JWT를 검증한다.
`common-spring`의 `ServletSecurityErrorHandler`는 Spring MVC 서비스의 인증 실패를 공통 응답 형식으로 반환한다.

## 서비스 연결

보호 API를 구현하는 서비스는 `common-security`와 `common-spring`에 의존하고, 자신의 `SecurityFilterChain`을 정의한다.
서비스가 공개 경로, 로그인 필요 경로, 관리자 경로를 직접 결정한다.

- `AccessJwtDecoders.fromJwkSet(jwksUri, issuer, audience)`로 `JwtDecoder`를 만든다.
- `AccessJwtAuthenticationConverter.create()`로 `role`을 `ROLE_USER` 또는 `ROLE_ADMIN`에 연결한다.
- `ServletSecurityErrorHandler` Bean을 일반 보안 예외 처리와 OAuth2 Resource Server 양쪽에 지정한다.
- Auth가 발급한 Access JWT만 허용한다. Refresh JWT는 API 인증에 사용하지 않는다.

보호 경로와 권한을 정의하는 서비스의 `SecurityFilterChain`에 다음 설정을 함께 적용한다.

```java
http.exceptionHandling(exceptions -> exceptions
        .authenticationEntryPoint(errorHandler)
        .accessDeniedHandler(errorHandler))
    .oauth2ResourceServer(resourceServer -> resourceServer
        .authenticationEntryPoint(errorHandler)
        .accessDeniedHandler(errorHandler)
        .jwt(jwt -> jwt.jwtAuthenticationConverter(AccessJwtAuthenticationConverter.create())));
```

`exceptionHandling`은 인증 정보가 없는 요청과 URL 권한 실패를 처리한다.
`oauth2ResourceServer`의 처리기는 Bearer 필터에서 토큰을 읽거나 검증하는 중 발생한 실패에도 공통 응답을 반환한다.
서비스에 `@EnableMethodSecurity`가 설정돼 있으면 URL 규칙이 `permitAll`이어도
`@PreAuthorize`가 메서드 호출을 제한할 수 있다. 이때 미인증 요청은 공통 401 응답과
`WWW-Authenticate`를, 권한이 부족한 인증 요청은 공통 403 응답을 받는다.

Auth의 JWKS 경로는 `/api/auth/.well-known/jwks.json`이다.
기본 발급자와 Access 대상은 각각 `careely-auth`, `careely-api`이며 환경별 설정과 일치해야 한다.
서비스 내부 JWKS 주소는 해당 환경의 Auth 서비스 주소로 설정한다.

## 응답 계약

인증 정보가 없거나 Access JWT 검증이 실패하면 HTTP 401과 `UNAUTHORIZED`를 반환한다.
인증됐지만 필요한 역할이 없으면 HTTP 403과 `FORBIDDEN`을 반환한다.
두 경우 모두 `Response` JSON 형식을 사용하며, Bearer 인증의 WWW-Authenticate 헤더를 유지한다.

오류 응답은 전환 기간에 `errCode`와 기존 `errorCode`를 같은 값으로 제공한다. 웹, 앱, 관리자 클라이언트가 `errCode`를 읽도록 먼저 배포하고 기존 키에 의존하는 클라이언트가 없는지 확인한 뒤 `errorCode`를 제거한다.

이 어댑터는 Spring MVC용이다. Gateway는 WebFlux이므로 별도 보안 응답 연결이 필요하다.
Gateway를 거친 요청도 최종 서비스에서 JWT와 권한을 검증해야 한다.
