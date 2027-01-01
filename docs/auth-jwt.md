# AUTH JWT / JWKS 계약

> 현재 Auth는 회원가입, 앱·웹 로그인과 토큰 재발급, Access Bearer 검증, 공개 JWKS를 제공한다.

AUTH는 RS256으로 Access 및 Refresh JWT를 발급한다. 서버 내부 발급은 `JwtTokenService`를 사용한다.

| 항목 | 값 |
|---|---|
| JWKS | `GET /api/auth/.well-known/jwks.json` (인증 불필요) |
| 서명 알고리즘 | `RS256` |
| 헤더 | `kid`: 활성 공개키 식별자 |
| `iss` | `careely-auth` (환경별 `AUTH_JWT_ISSUER`) |
| Access `aud` | `careely-api` (환경별 `AUTH_JWT_ACCESS_AUDIENCE`) |
| Refresh `aud` | `careely-auth` (환경별 `AUTH_JWT_REFRESH_AUDIENCE`) |
| `sub` | 양수 Auth `users.id`(BIGINT)의 정규 10진수 문자열 |
| `role` | `USER` 또는 `ADMIN` |
| `token_use` | `access` 또는 `refresh` |
| `auth_version` | 계정의 인증 버전. 신규 계정은 0 |
| 만료 | Access 15분, Refresh 14일. `exp` 필수 |

검증 시 `kid`로 JWKS의 공개키를 고르고 RS256 서명, `iss`, 해당 토큰 용도의 `aud`, `token_use`, `sub`, `role`, `auth_version`, `exp`를 확인한다. Access만 API 요청에 허용한다. Refresh는 AUTH의 재발급 경로에서만 사용한다.

AUTH 로그인은 `ACTIVE` 계정만 허용한다. 이메일·비밀번호가 일치하지 않으면 `401 INVALID_CREDENTIALS`, 맞는 비밀번호로 비활성 계정에 로그인하면 `403 ACCOUNT_BLOCKED`를 반환한다. 로그인 시 Refresh 토큰의 원문은 응답에만 사용하고 해시와 발급 조건을 Auth DB에 저장한다.

재발급은 서명과 클레임을 검증한 Refresh JWT 및 `ACTIVE` 계정의 현재 세션에만 허용한다. Refresh 토큰은 해시만 DB에 저장하고 최초 사용 때 소비 처리하여 재사용을 차단한다. 재발급과 AUTH 보호 API는 현재 계정 상태·역할·`auth_version`을 다시 조회한다. 다른 서비스의 Access JWT 검증에는 아직 계정 상태·`auth_version`의 실시간 조회가 연결되지 않아 기존 Access 토큰은 만료 전까지 다른 서비스에서 통과할 수 있다. 공통 Security/Gateway 연동이 필요하다.

앱·웹 비밀번호 로그인은 계정 조회 전에 정규화한 이메일별 시도를 Redis Lua로 원자적으로 집계한다. 기본값은 5분 동안 10회 허용, 11번째부터 5분 차단이며 성공한 로그인도 시도 횟수에 포함한다. 한도 초과는 `429 LOGIN_RATE_LIMITED`와 `Retry-After` 초 단위 헤더를 반환한다. Redis를 사용할 수 없으면 로그인은 `503 LOGIN_LIMIT_UNAVAILABLE`로 중단한다. Redis 키에는 이메일 원문 대신 SHA-256 지문을 사용한다. `AUTH_LOGIN_LIMIT_MAX_ATTEMPTS`, `AUTH_LOGIN_LIMIT_WINDOW`, `AUTH_LOGIN_LIMIT_COOLDOWN`, `AUTH_LOGIN_LIMIT_KEY_PREFIX`로 정책을 조정한다. 운영에서는 `AUTH_REDIS_HOST`, `AUTH_REDIS_PORT`, 필요 시 `AUTH_REDIS_PASSWORD`를 설정하며 TLS 사용 여부는 `AUTH_REDIS_SSL_ENABLED`로 지정한다.

회원가입 비밀번호는 8~128자이며 영문, 숫자와 유니코드 문장부호 또는 기호를 각각 하나 이상 포함해야 한다. 회원가입은 필수 `AGE_14_CONFIRMATION`, `TERMS`, `PRIVACY`, `PRIVACY_COLLECTION_CONSENT` 동의와 선택 `MARKETING` 동의를 Auth DB에 기록한다. 같은 트랜잭션에서 `MemberProfileCreationRequested` outbox 이벤트를 저장한다. 응답 `202`의 `memberProfileStatus=PENDING`은 응답 시점에 Auth 계정만 생성됐음을 뜻한다. AUTH는 미발행 이벤트를 Kafka `member-profile-creation-requested` 토픽으로 전송하고 broker 확인 후 발행 완료로 표시한다. 이벤트 JSON의 `event_id`와 `userId`는 BIGINT 정수, `schema_version`은 1, `occurred_at`은 UTC 시각 문자열이다. Kafka 파티션 키는 `userId`의 10진수 문자열이다. Member는 이벤트의 `userId`로 프로필을 생성하며 중복 전송은 단일 프로필로 처리한다. Kafka 전송에 실패한 이벤트는 미발행 상태로 유지하고 30초 후 다시 시도한다. 같은 배치의 나머지 이벤트는 계속 발행한다. 운영 토픽은 배포 전에 생성해야 한다.

Refresh 토큰은 1회만 사용한다. 기존 토큰 소비와 새 세션 저장은 한 트랜잭션에서 처리한다. 로그인은 비밀번호 검증이 성공한 뒤에만 계정 행을 잠그고 비밀번호 해시와 상태를 다시 확인한다. 같은 계정의 세션 발급과 재발급은 이 행 잠금으로 직렬화한다. 이미 사용한 현재 버전의 유효한 Refresh 토큰이 다시 들어오면 해당 계정의 남은 Refresh 세션을 폐기하고 `auth_version`을 증가시킨 뒤 `401 INVALID_REFRESH_TOKEN`을 반환한다. 동시에 같은 토큰으로 요청해도 한 건만 교체에 성공하며 뒤 요청은 재사용으로 처리된다. 클라이언트는 재발급을 한 번씩 요청해야 한다. Auth의 Access 검증은 이전 버전을 거부하며 재로그인이 필요하다. 다른 서비스의 Access 검증에 계정 상태·버전 확인을 연동하는 작업은 별도다.

이메일은 양끝 공백을 제거하고 소문자로 정규화한다. 동일한 정규화 이메일이 있으면 `409 DUPLICATE_EMAIL`을 반환한다.

`GET /api/auth/v1/registration-consents`는 가입 화면에 사용할 필수 동의 본문과 버전을 반환한다. 게시 약관의 `bodyHtml`은 해당 버전의 링크와 표 구조를 유지한다. 연령 확인은 기본 버전 `v1`을 사용한다. `AUTH_AGE_CONFIRMATION_VERSION`이 비어 있거나 미설정이면 기본 버전을 반환하며, 유효한 설정값이 있으면 그 값을 반환한다. 이용약관, 개인정보처리방침, 개인정보 수집·이용 동의는 `SUPPORT_SERVICE_URL`의 공개 약관 조회 API에서 현재 게시본을 가져온다. 필수 문서를 조회할 수 없으면 503을 반환한다. 가입 시 제출한 필수 동의 버전이 현재 버전과 다르면 `409 CONSENT_VERSION_CHANGED`를 반환하고, 클라이언트는 새 문서를 표시하고 다시 동의를 받는다.

가입 약관 변경 배포 순서

1. Support를 배포하고 이용약관, 개인정보처리방침, 개인정보 수집·이용 동의가 모두 게시되어 있는지 조회 API로 확인한다.
2. Auth의 가입 약관 조회와 버전 검증을 배포한다. 필수 게시본을 읽을 수 없으면 가입 요청은 503을 반환한다.
3. 새 계약을 사용하는 웹을 적용하고 Android 업데이트를 배포한다. 이전 앱에서 신규 가입을 하려면 최신 버전으로 업데이트해야 한다. 기존 회원의 로그인과 동의 기록은 유지한다.

| 경로 | 인증/토큰 전달 |
|---|---|
| `GET /api/auth/.well-known/jwks.json` | 공개 |
| `POST /api/auth/v1/register` | 공개, 2~20자의 닉네임 및 필수 동의 버전 필요 |
| `POST /api/auth/v1/app/login` | 공개, Access·Refresh JWT는 응답 본문 |
| `POST /api/auth/v1/app/refresh` | 공개, 현재 Refresh JWT는 요청 본문, 새 Access·Refresh JWT는 응답 본문 |
| `GET /api/auth/v1/csrf` | 공개, 웹 CSRF 토큰과 HttpOnly CSRF 쿠키 발급 |
| `POST /api/auth/v1/web/login` | 공개, CSRF 헤더·쿠키 필수. Refresh JWT는 HttpOnly 쿠키 |
| `POST /api/auth/v1/web/refresh` | 공개, CSRF 헤더·쿠키 필수. 현재·새 Refresh JWT는 HttpOnly 쿠키 |
| `GET /api/auth/v1/me` | Access Bearer JWT 필요. 현재 계정의 `accountId`, `email`, `role` 반환 |

회원가입, 앱·웹 로그인과 재발급, CSRF 발급, 내 계정 조회는 `/api/auth/v1` 접두사 경로를 사용한다. 공개 JWKS와 내부 API는 별도 경로 계약을 따른다.

내 계정 조회는 Access JWT의 `sub`로 Auth 계정을 조회한다. 계정이 없거나 비활성 상태이거나 토큰의 역할 또는 인증 버전이 현재 계정과 다르면 `401 UNAUTHORIZED`를 반환한다.

웹은 `/api/auth/v1/csrf` 응답의 토큰을 `X-XSRF-TOKEN` 헤더에 보내고 CSRF 쿠키를 함께 전송한다. 웹 로그인·재발급 응답 본문에는 Access JWT만 담고 Refresh JWT는 쿠키로만 제공한다. 앱 경로는 쿠키를 사용하지 않는다. 두 재발급 경로 모두 Access Bearer 헤더와 관계없이 Refresh 자격 증명을 사용한다. 앱 본문 필드 오류는 `400 INVALID_REQUEST`, 유효하지 않거나 알 수 없는 Refresh 토큰과 웹 Refresh 쿠키 누락은 `401 INVALID_REFRESH_TOKEN`, 비활성 계정 또는 웹 CSRF 실패는 403을 반환한다.

신규 가입은 닉네임의 양끝 공백을 제거하고 대소문자와 유니코드 정규 표기의 차이를 무시해 중복을 확인한다. 동일한 닉네임은 `409 DUPLICATE_NICKNAME`을 반환한다. Auth는 계정과 함께 중복 판정용 해시를 고유하게 저장한다.

프로필 생성 이벤트는 `schema_version=1`을 유지하며 공백만으로 이루어지지 않은 2~20자의 `nickname` 문자열이 필수다. Member는 이 값과 설정된 기본 이미지의 첨부파일 ID를 저장한다.

닉네임 필수 검증을 배포하기 전에 Auth가 닉네임을 포함해 발행하는지 확인한다. 닉네임 없는 기존 v1 레코드가 Auth outbox에 남아 있으면 기존 Member 소비자가 처리할 수 있도록 먼저 발행한다. 기존 소비자 그룹이 브로커의 닉네임 없는 레코드를 모두 처리한 뒤 Member를 교체한다. 교체 후에는 닉네임 없는 이벤트가 DLT로 격리된다.

## 키 설정

서버 시작 전에 다음 환경변수를 비밀 관리 시스템에서 제공한다. 키를 저장소나 로그에 기록하지 않는다.

- `AUTH_JWT_ACTIVE_KID`: 활성 키 ID. 예: `careely-auth-2026-01`.
- `AUTH_JWT_PRIVATE_KEY_BASE64`: 로컬 개발용. 활성 RSA 개인키의 PKCS#8 DER 바이트를 Base64로 인코딩한 값.
- `AUTH_JWT_PRIVATE_KEY_FILE`: 운영용. 같은 Base64 텍스트를 담은 Docker secret 파일 경로.
- `AUTH_JWT_PUBLIC_JWKS_JSON`: 활성 키와 검증 기간이 남은 이전 키의 **공개키만** 담은 JWKS JSON. 각 키에 `kty=RSA`, `alg=RS256`, 고유한 `kid`, 2048비트 이상의 `n`, `e`를 제공한다.

활성 개인키와 JWKS의 같은 `kid` 공개키가 일치하지 않거나 키 설정이 빠지면 서버 시작이 실패한다. 교체 시 새 공개키를 JWKS에 추가하고 활성 `kid`·개인키를 바꾼다. 이전 키로 서명된 토큰의 최장 수명이 지난 뒤 이전 공개키를 제거한다.

인증 실행 스크립트를 도입한 뒤에는 `scripts/New-LocalAuthJwtKeys.ps1`로 Git에서 제외되는 `.env.auth.local`을 생성하고, `scripts/Start-LocalAuth.ps1`로 호스트에서 Auth를 실행한다. 개발 Compose를 도입한 뒤에는 `.env`와 `.env.auth.local`을 `--env-file`로 전달한다. 운영 Compose에서는 비밀 관리 시스템이 `AUTH_JWT_ACTIVE_KID`, `AUTH_JWT_PUBLIC_JWKS_JSON`과 개인키 파일 경로를 제공한다. 개인키 파일 내용은 환경변수로 전달하지 않는다.

`AUTH_OPENAPI_ENABLED=true`인 환경에서 `/v3/api-docs`와 `/scalar`를 연다. 기본값은 `false`이며 운영 환경에서 문서 노출 여부를 별도로 결정한다.
