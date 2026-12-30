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

Auth 회원가입·로그인을 실행하려면 PostgreSQL, Redis, Kafka를 준비합니다. 저장소 루트에서 `.env.example`을 `.env`로 복사하고 PostgreSQL 비밀번호 자리표시자를 로컬 값으로 바꿉니다. 예제는 `127.0.0.1:5438/careely_auth`에 사용자 `careely`로 연결하도록 구성되어 있습니다. Auth 시작 시 Flyway가 테이블을 생성합니다.

Auth는 작업 디렉터리의 `.env`를 Java Properties 형식으로 읽습니다. 각 줄을 `KEY=value`로 작성합니다. 실제 프로세스 환경변수가 같은 이름의 `.env` 값보다 우선합니다. `.env`는 Git 추적에서 제외됩니다.

비밀번호에 백슬래시(`\`)가 하나 들어 있다면 `.env`에는 백슬래시를 두 번(`\\`) 적습니다. 예를 들어 가짜 비밀번호 `demo\test`는 `.env`에 `AUTH_DB_PASSWORD=demo\\test`로 적습니다.

| 용도 | 설정 |
| --- | --- |
| Auth PostgreSQL | `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD` |
| 로그인 제한 Redis | `AUTH_REDIS_HOST`, `AUTH_REDIS_PORT`, 필요 시 `AUTH_REDIS_PASSWORD`, `AUTH_REDIS_SSL_ENABLED` |
| Member 이벤트 Kafka | `AUTH_KAFKA_BOOTSTRAP_SERVERS` (기본값 `localhost:9092`). `member-profile-creation-requested` 토픽을 준비합니다. |
| 회원가입 필수 동의 문서 버전 | `AUTH_AGE_CONFIRMATION_VERSION`, `AUTH_TERMS_VERSION`, `AUTH_PRIVACY_VERSION` |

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
