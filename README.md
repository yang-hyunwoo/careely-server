# careely-server

AI 이력서 기반 모의 면접 시스템 서버입니다.

| 모듈 | 로컬 포트 |
| --- | --- |
| `gateway` | 8080 |
| `auth-service` | 8081 |
| `member-service` | 8082 |
| `resume-service` | 8083 |
| `interview-service` | 8084 |
| `ai-service` | 8085 |
| `community-service` | 8086 |
| `support-service` | 8087 |

Java 21에서 Windows는 `.\gradlew.bat build`, Linux와 macOS는 `./gradlew build`로 전체 모듈을 빌드합니다. Windows에서 `.\gradlew.bat :support-service:bootRun`을 실행한 뒤 `http://localhost:8087/actuator/health`에서 상태를 확인할 수 있습니다.

Gateway는 서비스별 API 경로를 라우팅합니다. 각 서비스에는 실행 진입점과 상태 확인 설정이 있습니다.
