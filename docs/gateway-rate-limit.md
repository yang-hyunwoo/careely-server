# Gateway 요청 횟수 제한

> 후속 설계입니다. 초기 설정의 Gateway는 라우팅을 제공합니다. 아래 제한 정책은 Redis와 요청 제한 필터를 연결한 뒤 적용하고, Compose 관련 설정은 해당 실행 구성을 도입한 뒤 적용합니다.

Gateway는 Redis의 원자적 고정 시간창 카운터로 IP별 요청 수를 제한한다. Redis 키에는 IP의 SHA-256 해시를 사용한다.

| 정책 | 대상 | 기본 한도 | Redis 장애 |
| --- | --- | --- | --- |
| 일반 | `/api/**` | IP별 60초에 300회 | 통과 |
| 로그인 | `POST /api/auth/app/login`, `POST /api/auth/web/login` | IP별 60초에 10회 | 503 |

로그인은 일반 정책과 로그인 정책을 모두 적용한다. OPTIONS와 `/api/` 밖의 health 요청은 제외한다.
한도 초과 시 공통 응답 형식의 HTTP 429 `TOO_MANY_REQUESTS`와 `Retry-After`를 반환한다.
`X-RateLimit-Limit`, `X-RateLimit-Remaining`은 적용한 정책의 값을 보여 준다.
거절된 요청은 카운트하거나 시간창을 연장하지 않는다.

로컬 Compose를 도입하면 호스트에서의 기본 Redis 주소는 `localhost:6382`로 설정한다. 컨테이너에서 실행할 때는 `REDIS_HOST=redis`,
`REDIS_PORT=6379`로 지정한다. `GATEWAY_RATE_LIMIT_KEY_PREFIX`는 환경마다 다르게 설정한다.
개발 Compose는 Redis 서비스에 연결하고 `dev` 접두어를 사용한다. 운영 Compose는
`GATEWAY_REDIS_HOST`, `GATEWAY_REDIS_PORT`, `GATEWAY_RATE_LIMIT_KEY_PREFIX`를 필수로 받아
Gateway 컨테이너에 전달한다. Redis 인증을 사용하면 `GATEWAY_REDIS_PASSWORD`도 설정한다.
한도는 `GATEWAY_RATE_LIMIT_GENERAL_MAX_REQUESTS`, `GATEWAY_RATE_LIMIT_LOGIN_MAX_REQUESTS`로 조절한다.
기능을 끌 때는 `GATEWAY_RATE_LIMIT_ENABLED=false`로 설정한다.

기본 클라이언트 IP는 직접 연결된 소켓 IP다. 프록시 뒤에서 운영하면
`GATEWAY_RATE_LIMIT_TRUSTED_PROXIES`에 실제 프록시 IP를 지정한다.
등록된 프록시가 보낸 `X-Forwarded-For`만 신뢰한다. 프록시는 원본 IP를 헤더에 추가해야 한다.

AUTH 서비스의 이메일 기준 로그인 시도 제한은 별도 정책이다. Gateway는 IP 기준 요청량만 제한한다.
