# careely-server

AI 이력서 기반 모의 면접 시스템 서버입니다.

| 모듈 | 기본 로컬 포트 | Gateway 라우팅 대상 환경변수 |
| --- | --- | --- |
| `gateway` | 8080 | 해당 없음 |
| `auth-service` | 8081 | `AUTH_SERVICE_URL` |
| `member-service` | 8082 | `MEMBER_SERVICE_URL` |
| `resume-service` | 8083 | `RESUME_SERVICE_URL` |
| `interview-service` | 8084 | `INTERVIEW_SERVICE_URL` |
| `ai-service` | 8085 | `AI_SERVICE_URL` |
| `community-service` | 8086 | `COMMUNITY_SERVICE_URL` |
| `support-service` | 8087 | `SUPPORT_SERVICE_URL` |

Java 21에서 Windows는 `.\gradlew.bat build`, Linux와 macOS는 `./gradlew build`로 전체 모듈을 빌드합니다. Windows에서 `.\gradlew.bat :support-service:bootRun`을 실행한 뒤 `http://localhost:8087/actuator/health`에서 상태를 확인할 수 있습니다.

Gateway는 서비스별 API 경로를 라우팅합니다. 각 서비스에는 실행 진입점과 상태 확인 설정이 있습니다.

서비스의 `SERVER_PORT`를 변경하면 Gateway를 실행하는 환경에서 표의 해당 서비스 URL도 변경합니다.
예를 들어 Auth를 9081 포트에서 실행하려면 별도의 PowerShell 창에서 각각 다음과 같이 실행합니다.

**Auth**

Auth, Member, Support, 커뮤니티의 로컬 SQL을 확인할 때는 JDBC URL을 `jdbc:p6spy:postgresql:`로 시작하도록 지정합니다. 아래는 Support 실행 예시입니다. 기존 로컬 DB 사용자와 비밀번호는 환경 설정에서 읽습니다.

```powershell
.\gradlew.bat :support-service:bootRun '--args=--spring.datasource.url=jdbc:p6spy:postgresql://127.0.0.1:5438/careely_support --spring.datasource.driver-class-name=com.p6spy.engine.spy.P6SpyDriver'
```

SQL 로그는 실행 시간과 바인딩 전 쿼리를 표시합니다. IntelliJ에서 Gradle 프로젝트를 다시 불러온 뒤 실행 구성에서 **Auth (P6Spy)**, **Member (P6Spy)**, **Support (P6Spy)**, **Community (P6Spy)** 중 하나를 선택하면 서비스를 직접 실행할 수 있습니다. 실행 구성은 저장소 루트의 `.env`를 사용합니다. P6Spy 설정과 드라이버는 개발 클래스패스에만 있습니다.

Auth 회원가입·로그인을 실행하려면 PostgreSQL, Redis, Kafka를 준비합니다. 저장소 루트에서 `.env.example`을 `.env`로 복사하고 PostgreSQL 비밀번호 자리표시자를 로컬 값으로 바꿉니다. 예제는 `127.0.0.1:5438/careely_auth`에 사용자 `careely`로 연결하도록 구성되어 있습니다. Auth 시작 시 Flyway가 테이블을 생성합니다.

Auth는 작업 디렉터리의 `.env`를 Java Properties 형식으로 읽습니다. 각 줄을 `KEY=value`로 작성합니다. 실제 프로세스 환경변수가 같은 이름의 `.env` 값보다 우선합니다. `.env`는 Git 추적에서 제외됩니다.

비밀번호에 백슬래시(`\`)가 하나 들어 있다면 `.env`에는 백슬래시를 두 번(`\\`) 적습니다. 예를 들어 가짜 비밀번호 `demo\test`는 `.env`에 `AUTH_DB_PASSWORD=demo\\test`로 적습니다.

Auth는 Redis와 Kafka 연결에 공통 환경변수를 사용합니다. 해당 변수가 없으면 Redis는 `localhost:6379`, Kafka는 `localhost:9092`를 사용합니다.

배포 전에 기존 `AUTH_REDIS_PASSWORD`와 `AUTH_REDIS_SSL_ENABLED`의 값을 각각 `REDIS_PASSWORD`와 `REDIS_SSL_ENABLED`로 옮겨야 합니다. 기존 이름은 더 이상 적용되지 않습니다.

| 용도 | 설정 |
| --- | --- |
| Auth PostgreSQL | `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD` |
| 로그인 제한 Redis | 공통 `REDIS_HOST`, `REDIS_PORT`. 필요 시 `REDIS_PASSWORD`, `REDIS_SSL_ENABLED`를 설정합니다. |
| Member 이벤트 Kafka | 공통 `KAFKA_BOOTSTRAP_SERVERS`. `member-profile-creation-requested` 토픽을 준비합니다. |
| 회원가입 연령 확인 버전과 약관 조회 | `AUTH_AGE_CONFIRMATION_VERSION` (선택, 기본 `v1`), `SUPPORT_SERVICE_URL` |

Auth를 시작하기 전에 활성 키 ID(`AUTH_JWT_ACTIVE_KID`), 공개키만 담은 JWKS JSON(`AUTH_JWT_PUBLIC_JWKS_JSON`), 같은 키 ID에 대응하는 RSA 개인키를 설정합니다. 개인키는 PKCS#8 DER 바이트를 Base64로 인코딩한 값입니다. 키 설정이 없거나 활성 키 쌍이 일치하지 않으면 시작이 실패합니다.

로컬 개발에서는 저장소 루트의 PowerShell 7에서 다음 명령을 실행합니다. 개발용 키를 생성하고 현재 PowerShell 세션의 환경변수에 설정합니다.

```powershell
$rsa = [System.Security.Cryptography.RSA]::Create(2048)
try {
    $publicKey = $rsa.ExportParameters($false)
    $modulus = [Convert]::ToBase64String($publicKey.Modulus).TrimEnd('=').Replace('+', '-').Replace('/', '_')
    $exponent = [Convert]::ToBase64String($publicKey.Exponent).TrimEnd('=').Replace('+', '-').Replace('/', '_')

    $env:AUTH_JWT_ACTIVE_KID = 'careely-auth-local'
    $env:AUTH_JWT_PUBLIC_JWKS_JSON = @{
        keys = @(@{ kty = 'RSA'; alg = 'RS256'; use = 'sig'; kid = $env:AUTH_JWT_ACTIVE_KID; n = $modulus; e = $exponent })
    } | ConvertTo-Json -Depth 4 -Compress
    Remove-Item Env:AUTH_JWT_PRIVATE_KEY_FILE -ErrorAction SilentlyContinue
    $env:AUTH_JWT_PRIVATE_KEY_BASE64 = [Convert]::ToBase64String($rsa.ExportPkcs8PrivateKey())
} finally {
    $rsa.Dispose()
}

$env:SERVER_PORT = '9081'
.\gradlew.bat :auth-service:bootRun
```

Gradle의 `:auth-service:bootRun`은 저장소 루트를 작업 디렉터리로 사용합니다. IntelliJ에서 Java 21로 `com.careely.auth.AuthApplication`을 직접 실행할 때는 Run Configuration의 **Working directory**를 `settings.gradle`이 있는 저장소 루트로 지정합니다. **Environment variables**에 실행에 필요한 JWT 설정과 선택적인 연결값 override를 지정합니다. 포트를 9081로 실행하려면 `SERVER_PORT=9081`도 지정합니다.

이미 준비된 키를 사용할 때는 해당 키의 ID와 공개 JWKS를 설정하고, 개인키 Base64 텍스트를 담은 파일의 절대 경로를 `AUTH_JWT_PRIVATE_KEY_FILE`에 지정한 뒤 `bootRun`을 실행합니다. 파일 경로가 설정되면 `AUTH_JWT_PRIVATE_KEY_BASE64`보다 우선합니다. 개인키는 저장소나 로그에 남기지 않습니다.

**Gateway**

```powershell
$env:AUTH_SERVICE_URL = 'http://localhost:9081'
.\gradlew.bat :gateway:bootRun
```

**Support**

로컬 PostgreSQL에 `careely_support` 데이터베이스를 준비하고 `.env.example`의 `SUPPORT_DB_*` 설정을
`.env`에 추가합니다. Support가 시작될 때 Flyway가 약관 테이블을 생성합니다.

개발 환경의 Auth JWKS 기본 주소는 `http://localhost:8081/api/auth/.well-known/jwks.json`입니다.
위 예제처럼 Auth 포트를 `9081`로 바꾸면 Support를 실행하는 PowerShell에서 주소를 지정합니다.

```powershell
$env:SUPPORT_JWT_JWKS_URI = 'http://localhost:9081/api/auth/.well-known/jwks.json'
.\gradlew.bat :support-service:bootRun
```

운영에서는 Support 프로세스에 `SPRING_PROFILES_ACTIVE=prod`를 설정하고,
`SUPPORT_JWT_JWKS_URI`에 운영 Auth의 내부 JWKS 전체 URL을 지정합니다. `prod` 프로필에서는 이 변수가 필수입니다.
약관 쓰기 요청의 현재 관리자 권한을 확인할 수 있도록 운영 Support의 `AUTH_SERVICE_URL`에 내부 Auth의 HTTPS 주소를
지정합니다. Support가 신뢰하는 인증서로 TLS를 제공해야 하며, `prod`에서 HTTP 주소를 지정하면 시작이 실패합니다.
로컬 기본 주소는 `http://localhost:8081`입니다. Auth를 `9081`로 실행하면 Support를 실행하는 PowerShell에서도
`$env:AUTH_SERVICE_URL = 'http://localhost:9081'`을 설정합니다.

운영 배포는 다음 순서로 진행합니다.

1. Auth와 Support 양쪽에 동일한 `INTERNAL_SERVICE_TOKEN`을 비밀 설정으로 주입합니다.
2. Auth를 먼저 배포합니다. 운영 내부 HTTPS 주소로 `GET /internal/auth/admin-access`를 호출해
   내부 서비스 토큰과 현재 활성 관리자의 Access JWT로 `204 No Content`를 받는지 확인합니다.
3. Auth 내부 API의 정상 응답을 확인한 뒤 Support를 배포합니다.

#### 약관 버전 라벨 마이그레이션

이 배포에서는 구버전 Support가 `version_label` 없이 약관을 등록할 수 있으므로, V6의 `NOT NULL`
제약을 적용하기 전에 약관 쓰기를 일시 중단합니다. 다음 순서로 배포합니다.

1. Support Flyway V3·V4·V4.1이 적용됐는지 확인합니다. Gateway에서 약관 등록 `POST /api/support/v1/admin/terms`,
   초안 수정 `PATCH /api/support/v1/admin/terms/{id}`, 게시·폐기 `POST /api/support/v1/admin/terms/{id}/publish`와
   `POST /api/support/v1/admin/terms/{id}/discard`를 차단합니다. Support로 직접 들어오는 약관 쓰기 경로도 차단합니다.
2. 구버전 Support의 진행 중인 약관 쓰기 요청과 DB 트랜잭션이 모두 끝났는지 확인합니다. 모든 쓰기 경로가 차단된 상태에서
   신버전으로 Flyway V5·V6을 적용하고 마이그레이션 성공을 확인합니다.
3. 약관 쓰기를 처리할 수 있는 모든 Support 인스턴스를 신버전으로 전환합니다. 각 인스턴스의 상태와 약관 API 응답,
   기존 게시본의 공개 버전 값이 배포 전과 같은지 확인합니다. 등록·수정·게시·폐기는 검증 환경에서 신버전과 같은
   마이그레이션 조합으로 확인합니다.
4. 구버전 인스턴스가 쓰기 트래픽을 받을 수 없고, 신버전 전환 및 검증이 끝났음을 확인한 뒤 차단을 해제합니다.
   전환이나 검증에 실패하면 약관 쓰기 차단을 유지합니다.

로컬에서는 다음 명령을 실행한 PowerShell에서 두 서비스를 시작하거나, 생성한 값을 Git에서 제외된
`.env`에 설정합니다.

```powershell
$env:INTERNAL_SERVICE_TOKEN = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Support는 Auth의 `GET /internal/auth/admin-access`에 내부 서비스 토큰, 관리자 Access JWT와 `X-Request-ID`를
전달합니다. 이 엔드포인트는 Gateway와 공개 OpenAPI에 노출되지 않습니다.
운영 DB 접속 정보는 `SUPPORT_DB_URL`, `SUPPORT_DB_USERNAME`, `SUPPORT_DB_PASSWORD`로 설정합니다.
Auth에서 `AUTH_JWT_ISSUER` 또는 `AUTH_JWT_ACCESS_AUDIENCE`를 변경했다면 Support에도 같은 값을 설정합니다.

관리자 Access JWT로 `POST /api/support/v1/admin/terms`를 호출해 새 버전을 등록합니다.
요청은 `documentType`(`TERMS`, `PRIVACY_POLICY`, `PRIVACY_COLLECTION_CONSENT`), `bodyHtml`,
`effectiveDate`(`YYYY-MM-DD`), `publish`를 받습니다. 버전은 문서 종류마다 `v1.0`부터 시작해
`v1.9` 다음 순번부터는 새 형식인 `v2.0`, `v2.1` 등을 사용합니다. 기존 약관에 발급된 버전 문자열과
그 버전을 참조하는 가입 동의 이력은 그대로 보존합니다.
`publish=false`는 `DRAFT`를 저장합니다. `publish=true`는 즉시 `PUBLISHED`로 등록하고
같은 종류의 기존 게시본을 `EXPIRED`로 변경합니다. 시행일은 문서에 표시하는 날짜입니다.

저장한 초안은 관리자 Access JWT로 `POST /api/support/v1/admin/terms/{id}/publish`를 호출해 게시합니다.
요청 본문은 필요 없으며, `id`는 등록 응답의 약관 버전 ID입니다. 초안의 버전과 시행일을 유지하고
같은 문서 종류의 기존 게시본을 만료합니다. 이미 게시했거나 만료된 버전은 `409`를 반환합니다.
현재 게시 중인 버전보다 낮은 초안을 게시하려고 하면 `409 TERM_VERSION_BEHIND_CURRENT`를 반환합니다.

활성 관리자는 `POST /api/support/v1/admin/terms/{id}/discard`로 초안을 폐기할 수 있습니다.
본문 없이 호출하며, 응답은 기존 ID·버전과 `DISCARDED` 상태를 반환합니다. 게시 중·만료·이미 폐기된
버전은 `409 TERM_DRAFT_DISCARD_CONFLICT`를 반환합니다. 폐기한 버전 번호는 재사용하지 않으며
관리자 목록에서 `status=DISCARDED`로 조회할 수 있습니다. 상태를 생략한 목록과 검색에서는 폐기본을 제외합니다.

약관의 문단과 제목은 `data-align`의 `center`, `right`, `justify`를 지원합니다. 왼쪽 정렬은 속성을 생략합니다.

개발 환경에서 `SUPPORT_OPENAPI_ENABLED=true`를 지정하면 `/v3/api-docs`와 `/scalar`를 확인할 수 있습니다.
PostgreSQL 통합 테스트를 실행하려면 빈 테스트 DB의 `SUPPORT_TEST_DB_URL`, `SUPPORT_TEST_DB_USERNAME`과
필요 시 `SUPPORT_TEST_DB_PASSWORD`를 설정하고 `:support-service:test`를 실행합니다.

**Support 이미지 저장소**

로컬에서는 `.env.example`의 `SUPPORT_R2_*`를 `.env`에 추가하고 dev 버킷과 dev R2 자격 증명을 사용합니다.
운영에서는 같은 키를 배포 설정에 주입하고 `careely-public-prod`, `careely-private-prod` 및 prod R2 자격 증명을
사용합니다. `SUPPORT_R2_ENDPOINT`에는 계정의 HTTPS S3 API 엔드포인트를 지정합니다. 액세스 키와 시크릿은 환경별
비밀 설정에 보관하고 토큰 범위는 해당 환경의 두 버킷으로 지정합니다. Support가 R2에서 읽어 응답하므로 버킷의
`r2.dev` 주소나 커스텀 도메인을 활성화할 필요가 없습니다.

- `POST /api/support/v1/admin/images`는 활성 관리자에게만 허용합니다. multipart의 `files` 파트에 JPEG, PNG, WebP를
  1~5개 전달합니다. 파일당 최대 5MiB, 최대 1,600만 픽셀입니다. `visibility` 쿼리는 생략 시 `PRIVATE`이며
  공개할 이미지는 `PUBLIC`으로 지정합니다.
- 성공 응답은 201이며 `data`는 입력 순서의 배열입니다. 각 항목에 `id`, `visibility`, `contentType`,
  `byteSize`, `url` 및 같은 요청의 파일을 묶는 `groupId`를 반환합니다. Flyway는 공통 첨부파일 메타데이터를
  저장하는 `file_groups`와 `file_details`를 생성합니다. 이미지 허용 타입은 `application.yml`의
  `careely.support.images.allowed-content-types`에서 설정합니다.
- `GET /api/support/v1/admin/images/{id}/url`은 활성 관리자에게 비공개 이미지의 R2 조회용 서명 URL과
  `expiresAt`을 반환합니다. 기본 유효 시간은 10분이며 `SUPPORT_IMAGE_PRIVATE_URL_TTL_MINUTES`로 설정합니다.
  화면에서 만료되면 발급 API를 다시 호출합니다. `GET /api/support/v1/images/{id}`는 공개 이미지에만 인증 없이
  접근할 수 있습니다.

관리자 에디터에서는 업로드 응답의 이미지 ID로 비공개 이미지 미리보기 URL을 발급받을 수 있습니다.

R2에 쓰기 전에 Flyway V4.1의 `image_cleanup_tasks`에 정리 예약을 저장합니다.
파일 메타데이터가 저장되면 같은 트랜잭션에서 예약을 해제합니다. 실패한 업로드의 R2 객체는 즉시 정리하며,
삭제에 실패한 객체는 남은 예약으로 다시 삭제합니다.
