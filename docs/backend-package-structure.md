# 백엔드 서비스 패키지 구조

## 적용 범위

각 서비스의 `src/main/java/com/careely/<service>` 아래에 적용한다. 기능을 구현할 때
그 기능에 필요한 패키지와 클래스를 함께 만든다. 아직 사용하지 않는 계층을 위해 빈 패키지를
미리 만들지 않는다. Git은 빈 디렉터리를 추적하지 않는다.

## 기본 역할

| 패키지 | 역할 | 만드는 시점 |
| --- | --- | --- |
| `controller` | HTTP 경로, 요청·응답 변환, 서비스 호출 | HTTP API를 구현할 때 |
| `controller.docs` | 기능별 OpenAPI 문서 인터페이스 | HTTP API를 구현할 때 |
| `dto.request` | HTTP 요청 DTO와 입력 검증 | 요청 본문·쿼리 DTO가 필요할 때 |
| `dto.response` | HTTP 응답 DTO | 응답 DTO가 필요할 때 |
| `dto.response.mapper` | 서비스 결과를 응답 DTO로 변환하는 Mapper | 응답 DTO를 생성할 때 |
| `dto.enums` | HTTP 요청·응답에서만 쓰는 enum | 해당 API enum이 필요할 때 |
| `service` | 비즈니스 동작과 유스케이스 조정 | 서비스 동작을 구현할 때 |
| `domain` | 도메인 규칙과 모델 | 도메인 모델이 필요할 때 |
| `domain.enums` | 도메인 상태·유형 등 비즈니스 의미가 있는 enum | 해당 도메인 개념을 구현할 때 |
| `repository` | 데이터 접근 인터페이스·구현 | 영속 저장소를 사용할 때 |
| `repository.querydsl` | Querydsl 기반 조회 구현과 조회 결과 Row | Querydsl 조회가 필요할 때 |
| `config` | 서비스 고유 설정과 Bean 구성 | 설정 코드가 필요할 때 |

예를 들어 이력서 API를 구현한다면 다음처럼 배치한다.

```text
com/careely/resume/
├── ResumeApplication.java
├── controller/
│   ├── ResumeController.java
│   └── docs/ResumeApi.java
├── dto/
│   ├── request/CreateResumeRequest.java
│   └── response/
│       ├── ResumeResponse.java
│       └── mapper/ResumeResponseMapper.java
├── service/ResumeService.java
├── domain/
│   ├── Resume.java
│   └── enums/ResumeStatus.java
└── repository/
    ├── ResumeRepository.java
    ├── ResumeQueryRepository.java
    └── querydsl/
        ├── ResumeQueryRepositoryImpl.java
        └── ResumeRow.java
```

이 예시는 모든 기능에 모든 계층을 요구하지 않는다. DB를 사용하지 않는 기능에는
`repository`가 필요하지 않다. 기능이 커지면 `resume`, `interview` 같은 기능별 하위
패키지로 묶을 수 있으며, 이때도 각 클래스의 책임과 의존 방향을 유지한다.

## 배치 원칙

- 새 enum은 소유 계층의 `enums` 하위 패키지에 둔다. 도메인 상태·유형은 `domain.enums`,
  HTTP 요청·응답에만 쓰는 값은 `dto.enums`, 토큰·설정 등 특정 기능 내부의
  값은 해당 기능의 `enums` 하위 패키지에 둔다.
- 모든 enum을 모으는 서비스 최상위 `enums` 패키지는 만들지 않는다. 서비스 간에 이름이 같아도
  의미와 허용값이 다르면 각 서비스에서 별도로 정의한다.
- 사용자에게 표시할 이름이 필요한 새 enum은 `label` 필드를 둔다. Lombok을 도입한 모듈에서는
  `@AllArgsConstructor`, `@Getter`를 사용하고, 그 외 모듈에서는 Java 생성자와 접근자를 작성한다. 내부 처리 전용 enum에 불필요한
  표시 이름을 추가하지 않는다. enum 상수는 코드값으로 유지하고 화면용 문구는 `label`로 구분한다.

```java
@AllArgsConstructor
@Getter
public enum AuthProviderEnum {
    NORMAL("일반"),
    GOOGLE("구글");

    private final String label;
}
```

- `label`은 표시용이다. 외부 API에 enum을 노출할 때는 응답 계약에 맞는 값으로 변환하고,
  `label`을 식별자나 저장 값으로 사용하지 않는다.
- Controller에서 Repository를 직접 호출하지 않는다. HTTP 처리와 비즈니스 규칙을 분리한다.
- 새 API DTO는 요청과 응답에 따라 `dto.request`와
  `dto.response`로 나눈다. 한 DTO를 요청·응답에 함께 사용하지 않는다.
- 응답 DTO를 생성할 때는 `dto.response.mapper`의 기능별
  `<Feature>ResponseMapper`를 호출한다. Controller나 Service에 응답 DTO의
  생성자 호출과 필드 매핑을 흩어 놓지 않는다. Mapper에는 비즈니스 규칙을 넣지 않는다.
- 응답 DTO마다 Mapper 클래스를 기계적으로 늘리지 않는다. 같은 기능의 변환은 기능별
  Mapper에 모으고, 구현하면서 중복과 파일 수가 과도해지는지 확인한다.
- API DTO를 도메인 모델이나 영속 엔티티로 그대로 사용하지 않는다.
- Repository는 저장 기술을 다루며, 도메인 규칙을 소유하지 않는다.
- Querydsl 구현 클래스는 `repository.querydsl`에 둔다. Repository 인터페이스와
  Querydsl 구현의 연결 방식은 해당 서비스의 기존 코드와 Spring Data 설정을 따른다.
- Querydsl 조회 결과는 조회 목적에 맞는 전용 Row 모델로 받는다. Row는
  `repository.querydsl`에 두고, 필요한 필드만 조회한다. 영속 엔티티나 Querydsl의
  `Tuple`을 Controller 또는 API 응답으로 직접 전달하지 않는다.
- Row를 반환하는 Repository 인터페이스는 `repository`에 둔다. Service는 Row를
  처리한 결과를 반환하고, Controller는 ResponseMapper로 API 응답 DTO를 만든다.
  Row에 비즈니스 규칙을 넣거나 Row를 Controller에 직접 전달하지 않는다.
- Service와 ResponseMapper 사이에는 도메인 모델이나 서비스 결과 모델을 사용한다.
  실제 기능에서 Row 타입이 Controller 또는 ResponseMapper의 인자로 새어 나오지 않는지 확인한다.
- `common-*` 모듈에는 여러 서비스가 실제로 공유하는 계약과 구현만 둔다. 서비스 고유 코드를 옮기지 않는다.
- 테스트는 `src/test/java`에 프로덕션 코드와 대응하는 패키지 경로로 둔다.
- 기존 패키지가 이미 역할에 맞게 구성되어 있다면 이름을 일괄 변경하지 않는다.

## 공통 모듈 배치

공통 모듈도 기능과 계층의 책임에 따라 패키지를 나눈다. 아래 경로는 각 모듈의
`src/main/java/com/careely/<모듈 패키지>`를 기준으로 한다.

| 모듈 | 패키지 | 역할 |
| --- | --- | --- |
| `common-core` | `trace` | 요청 ID처럼 Java만으로 처리하는 공통 규칙 |
| `common-core` | `exception` | 도메인 규칙 위반 사유를 전달하는 공통 예외 |
| `common-spring` | `dto.response` | 공통 응답 본문과 필드 검증 오류 DTO |
| `common-spring` | `error`, `error.enums` | 공통 오류 코드 계약과 오류 enum |
| `common-spring` | `exception` | API 예외, 서비스별 도메인 예외 매핑 계약과 공통 MVC 오류 응답 처리 |
| `common-spring` | `security` | MVC 인증·인가 실패 응답 처리와 인증 사용자 ID 인자 해석 |
| `common-spring` | `html` | 서비스가 지정한 허용 목록에 따른 HTML 정제 |
| `common-spring` | `config` | 공통 Bean과 자동 설정 등록 |
| `common-spring` | `trace` | Servlet 요청 ID와 HTTP 클라이언트 전파 |
| `common-kafka` | `event` | 서비스 간 Kafka 토픽 이름 |
| `common-security` | `jwt` | Access JWT 검증과 인증 권한 변환 |
| `common-jpa` | `pagination` | 페이지 요청 생성과 범위 검증 |
| `common-jpa` | `entity` | 여러 서비스에서 상속하는 공통 영속성 모델 |
| `common-jpa` | `dto.response`, `dto.response.mapper` | 페이지 응답 DTO와 Spring Data `Page` 변환 |

자동 설정 등록 파일은 `META-INF/spring`, 공통 한국어 검증 메시지는
`com/careely/spring/validation/messages_ko.properties`에 둔다. 테스트 패키지는 대상 구현과 맞춘다.
