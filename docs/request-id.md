# MVC 서비스 요청 ID

`common-spring`의 `RequestIdFilter`는 유효한 `X-Request-ID` 하나를 사용한다.
헤더가 없거나 중복되거나 형식이 잘못되면 새 ID를 생성한다. 요청 ID는 로그를 연결하는 값이며 인증이나 인가에는 사용하지 않는다.

## 서버 필터 등록과 HTTP 로그

`common-spring`은 Servlet 서비스에 요청 ID 필터와 HTTP 로깅 필터를 자동 등록한다.
기존에 `requestIdFilterRegistration` Bean을 선언한 서비스는 기존 등록을 사용한다.
요청 ID 필터는 로깅 필터보다 먼저, 로깅 필터는 Spring Security보다 먼저 실행한다.
요청 ID 필터는 처리 중 MDC의 `requestId`를 설정하고 종료 시 이전 값을 복원한다.

HTTP 로그에는 요청 ID, 메서드, 경로, HTTP 상태 코드, 처리 시간(ms)만 기록한다.
MVC가 매칭한 경로는 템플릿으로 기록한다. 인증 필터에서 먼저 종료되거나 매칭된 경로가 없으면 `<unmatched>`를 기록한다.
원본 요청 URI는 기록하지 않는다.
쿼리 문자열, 요청·응답 헤더 및 본문은 기록하지 않는다. Spring Security가 반환한 401·403도 기록한다.
이 로깅은 Servlet의 동기 요청에 적용한다.

## 내부 HTTP 클라이언트 연결

내부 호출에 사용하는 `RestClient.Builder`에 인터셉터를 등록한다.

```java
RestClient internalClient = builder
    .requestInterceptor(new RequestIdPropagationInterceptor())
    .build();
```

인터셉터는 현재 스레드의 요청 ID를 읽어 내부 HTTP 요청의 `X-Request-ID`에 기록한다.
이 구성은 MVC의 동기 호출에 적용한다. WebFlux Gateway와 별도 스레드로 실행되는 비동기 작업에는 각 실행 모델에 맞는 컨텍스트 전파가 필요하다.
