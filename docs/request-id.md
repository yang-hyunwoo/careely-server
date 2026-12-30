# MVC 서비스 요청 ID

`common-spring`의 `RequestIdFilter`는 유효한 `X-Request-ID` 하나를 사용한다.
헤더가 없거나 중복되거나 형식이 잘못되면 새 ID를 생성한다. 요청 ID는 로그를 연결하는 값이며 인증이나 인가에는 사용하지 않는다.

## 서버 필터 등록

MVC 서비스의 `config`에서 필터 등록 Bean을 선언한다. Spring Security 앞에서 실행되므로 인증·인가 실패에도 같은 응답 헤더를 제공한다.
이 등록으로 Servlet 필터 체인에 한 번 연결한다.

```java
@Bean
FilterRegistrationBean<RequestIdFilter> requestIdFilterRegistration() {
    var registration = new FilterRegistrationBean<>(new RequestIdFilter());
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
}
```

`FilterRegistrationBean`은 `org.springframework.boot.web.servlet`,
`Ordered`는 `org.springframework.core`에서 가져온다.
서비스가 Boot 기본 보안 순서를 변경한다면 등록 순서도 실제 보안 필터보다 앞에 두도록 조정한다.
필터는 처리 중 MDC의 `requestId`를 설정하고 종료 시 이전 값을 복원한다.

## 내부 HTTP 클라이언트 연결

내부 호출에 사용하는 `RestClient.Builder`에 인터셉터를 등록한다.

```java
RestClient internalClient = builder
    .requestInterceptor(new RequestIdPropagationInterceptor())
    .build();
```

인터셉터는 현재 스레드의 요청 ID를 읽어 내부 HTTP 요청의 `X-Request-ID`에 기록한다.
이 구성은 MVC의 동기 호출에 적용한다. WebFlux Gateway와 별도 스레드로 실행되는 비동기 작업에는 각 실행 모델에 맞는 컨텍스트 전파가 필요하다.
