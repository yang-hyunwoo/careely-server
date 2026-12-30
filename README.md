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

```powershell
$env:SERVER_PORT = '9081'
.\gradlew.bat :auth-service:bootRun
```

**Gateway**

```powershell
$env:AUTH_SERVICE_URL = 'http://localhost:9081'
.\gradlew.bat :gateway:bootRun
```
