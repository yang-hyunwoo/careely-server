# Careely MSA·ERD 설계 v0.1

기준: Spring Boot MSA, Next.js 웹, React Native Android 앱, Spring AI, PostgreSQL, Redis, Kafka. 각 서비스가 PostgreSQL 스키마와 쓰기 권한을 따로 소유하고 다른 서비스의 테이블을 직접 조회하지 않는다. Redis는 만료 가능한 임시 상태와 캐시, Kafka는 서비스 간 비동기 이벤트에 사용한다. 표의 영속 식별자 타입은 `BIGINT`로 통일한다.

Git 저장소는 서버, 프론트, 관리자 웹의 3개로 분리한다. 서버 저장소의 `docs/`에 이 기획·ERD와 웹·앱 화면 설계 PDF의 최신본을 한 벌만 보관한다. 프론트 저장소에는 Next.js 사용자 웹과 React Native Android 앱을, 관리자 저장소에는 별도 Next.js 관리자 웹을 둔다. 프론트·관리자 README는 서버 저장소의 문서 링크와 각 앱의 구현 안내를 제공하며 설계 원본을 중복 복사하지 않는다.

## 서비스 경계

| 서비스 | 소유 데이터 | 책임 |
|---|---|---|
| Gateway | 영속 데이터 없음 | 웹·앱 API 진입점, 라우팅, 인증 토큰 전달, 요청 제한 |
| Auth | 로그인 자격 증명, 비밀번호 재설정, 약관 동의, 휴대폰 인증 | 로그인, OCTOMO 인증, 토큰 발급, 인증된 번호의 불투명 식별키 발급 |
| Member | 프로필, 계정 상태 | 회원 정보와 탈퇴 요청의 기준 상태 관리 |
| Resume | 이력서와 승인 텍스트, 버전 | PDF 추출·개인정보 가림·승인 텍스트 보관 |
| Interview | 면접, 질문·답변, 피드백·총평, 일일 이용 한도 | 면접 상태와 기록의 최종 소유, AI 작업 요청·결과 반영 |
| AI | AI 호출 이력과 모델·프롬프트 설정 | Spring AI로 경험 추출·추천·질문·피드백·총평·전사 처리, OpenAI→Ollama 전환, 출력 검증과 비용 관측 |
| Community | 공지사항, 질문 게시글, 댓글, 신고, 공개 프로필 | 운영 공지와 사용자 간 면접 질문·답변 의견 교환. 목록·상세 화면은 별도 API로 조회 |
| Support | 미정 | 업무 범위 미정. 현재 Gradle 실행 모듈과 Gateway의 `/api/support/**` 라우팅만 구성 |

AI는 독립 서비스로 운영한다. Interview가 질문·답변·피드백·총평의 최종 상태를 소유하고 AI는 생성·전사 작업과 호출 메타데이터만 소유한다. 이력서 원본이나 사용자 계정은 AI 호출 로그에 저장하지 않는다. Resume 서비스에서 승인한 필요한 최소 문맥만 AI에 전달한다. 각 DB 절은 서비스의 물리 소유권을 나타낸다. 다른 서비스 테이블에 적힌 FK는 논리 참조이며 서비스 간 실제 DB 외래키를 만들지 않는다. `user_id`와 `phone_key`도 서비스 간 참조값이다.

## ERD

```mermaid
erDiagram
    USERS ||--o| MEMBER_PROFILES : registers
    USERS ||--o{ USER_CONSENTS : agrees
    USERS ||--o{ PASSWORD_RESET_TOKENS : requests
    USERS ||--o{ PHONE_VERIFICATION_ATTEMPTS : requests
    USERS ||--o{ RESUMES : owns
    RESUMES ||--o{ RESUME_VERSIONS : has
    RESUMES ||--o{ RESUME_USAGE_RESERVATIONS : reserves
    RESUME_VERSIONS ||--o{ RESUME_EXPERIENCES : extracts
    RESUME_VERSIONS ||--o{ EXPERIENCE_SELECTION_PREVIEWS : previews
    USERS ||--o{ INTERVIEW_SESSIONS : starts
    RESUME_VERSIONS o|--o{ INTERVIEW_SESSIONS : used_by
    INTERVIEW_SESSIONS ||--o{ INTERVIEW_TURNS : contains
    INTERVIEW_TURNS o|--o{ INTERVIEW_TURNS : parent_of
    INTERVIEW_TURNS ||--o| TURN_FEEDBACK : receives
    INTERVIEW_SESSIONS ||--o| INTERVIEW_SUMMARIES : concludes
    INTERVIEW_SESSIONS ||--o{ QUOTA_USAGES : counts
    QUOTA_COUNTERS ||--o{ QUOTA_USAGES : aggregates
    INTERVIEW_SESSIONS ||--o{ AI_INVOCATIONS : requests
    USERS ||--o{ QUESTION_POSTS : writes
    USERS ||--o{ QUESTION_COMMENTS : writes
    USERS ||--o| COMMUNITY_PROFILES : has
    QUESTION_POSTS ||--o{ QUESTION_COMMENTS : contains
    QUESTION_POSTS ||--o{ COMMUNITY_REPORTS : receives
    NOTICE_POSTS ||--o{ NOTICE_READS : viewed_by
```

Mermaid는 개념 관계를 보여준다. 서비스 경계를 넘는 관계는 실제 DB 외래키를 만들지 않는다. `NOTICE_READS`는 읽음 추적이 필요할 때만 사용한다.

## Auth DB

### 인증 계정 — `users`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| email | VARCHAR(254) | UNIQUE, NOT NULL. 이메일 아이디의 정규화 값, 입력 최대 254자 |
| nickname_claim | VARCHAR(64) | UNIQUE. 신규 가입 닉네임의 중복 판정용 해시 |
| password_hash | VARCHAR(255) | NOT NULL. 비밀번호 원문 저장 금지 |
| role | VARCHAR(20) | USER, ADMIN. 공지 작성·숨김 권한 확인 |
| status | VARCHAR(20) | ACTIVE, SUSPENDED, DELETING, DELETED. 인증 접근 상태이며 Member 상태 이벤트를 반영 |
| auth_version | INTEGER | 비밀번호 재설정 시 증가. 이전 로그인 토큰 무효화 기준 |
| verified_phone_key | VARCHAR(128) | NULL 허용. 번호 원문 대신 서버 비밀키로 만든 안정적 식별값 |
| phone_verified_at | TIMESTAMPTZ | NULL 허용 |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

`verified_phone_key`는 인증된 번호에 대해 같은 값을 재발급할 수 있어야 하루 한도 우회를 막을 수 있다. 일반 해시보다 서버 비밀키를 사용한 HMAC 등으로 생성하고, 비밀키 접근을 제한한다. 번호 변경·재사용 정책은 별도 확정한다.

회원가입·로그인은 이메일을 아이디로 사용한다. 이메일은 양끝 공백 제거 후 형식을 검증하고 최대 254자로 제한한다. 비밀번호는 8~128자로 받고 확인 입력은 동일해야 한다. 비밀번호는 원문을 DB·로그·Kafka에 저장하지 않고 `password_hash`에 검증용 해시만 둔다. 비밀번호 확인값은 저장하지 않는다. 화면의 길이 안내와 별개로 Auth 서버가 회원가입·로그인·비밀번호 변경 요청을 검증한다.

### 비밀번호 재설정 토큰 — `password_reset_tokens`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → users.id |
| token_hash | VARCHAR(255) | 일회용 재설정 토큰의 해시. 원문 저장 금지 |
| expires_at | TIMESTAMPTZ | 발급 후 15분 만료 |
| used_at, created_at | TIMESTAMPTZ | 사용·발급 시각 |

`POST /api/auth/password-reset/request`는 이메일 존재 여부와 관계없이 동일한 안내를 반환한다. 등록된 계정이면 일회용 링크를 이메일로 보내고, 새 요청 시 이전 미사용 링크를 무효화한다. `POST /api/auth/password-reset/confirm`은 유효한 링크와 새 비밀번호를 확인한 뒤 같은 트랜잭션에서 비밀번호 해시 변경·토큰 사용 처리·`auth_version` 증가를 수행한다. Redis에서 이메일 식별키와 IP별 재발송 속도를 제한하되 이메일 원문을 키나 로그에 넣지 않는다. 링크가 만료·사용 완료되면 재요청 경로를 제공한다. 로그인 화면의 ‘비밀번호 찾기’는 요청 화면으로 이동한다.

### 사용자 동의 기록 — `user_consents`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → users.id |
| consent_type | VARCHAR(40) | AGE_14_CONFIRMATION, TERMS, PRIVACY, PRIVACY_COLLECTION_CONSENT, MARKETING. 연령 확인은 자기 확인이며 생년월일은 받지 않음 |
| document_version | VARCHAR(30) | 동의한 문서 버전 |
| agreed | BOOLEAN | NOT NULL |
| recorded_at | TIMESTAMPTZ | NOT NULL |

### 휴대폰 인증 시도 — `phone_verification_attempts`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → users.id |
| provider | VARCHAR(30) | OCTOMO |
| provider_request_id | VARCHAR(128) | 제공사 요청 식별자, NULL 허용 |
| purpose | VARCHAR(20) | FIRST_INTERVIEW, PHONE_CHANGE |
| challenge_hash | VARCHAR(255) | 인증 문구 원문 대신 검증용 값 |
| status | VARCHAR(20) | PENDING, VERIFIED, EXPIRED, FAILED |
| expires_at, verified_at, created_at | TIMESTAMPTZ | 검증 및 만료 관리 |

인증 시도와 운영 로그에는 전화번호 원문을 남기지 않는다. OCTOMO API 계약상 원문이 필요한 순간에는 서버 메모리에서만 처리하는 방향으로 검토한다.

첫 버전 휴대폰 입력은 국내 `010` 번호로 한정하고 하이픈·공백을 제거해 숫자 11자리인지 검사한다. 화면에는 `010-0000-0000` 형식으로 보여주되 서버는 정규화 값으로 인증·중복 검사를 수행한다. 원문 번호를 계정 테이블에 두지 않고 성공한 번호의 불투명 키만 저장한다. 번호 길이·형식 검증은 발송·확인 요청 양쪽에서 적용한다.

계정 설정의 번호 변경은 로그인 후 새 번호를 인증하고 다른 활성 계정에 연결되지 않았는지 검사한 뒤 `verified_phone_key`를 교체한다. 기존 번호에 접근할 수 없어도 로그인과 새 번호 인증이 가능하면 변경할 수 있다. 사용자 ID 기준 하루 3회 집계는 번호를 바꿔도 유지된다. 이메일 접근 자체를 잃은 경우의 수동 계정 복구는 초기 범위에서 제외한다.

## Member DB

### 회원 프로필 — `member_profiles`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| user_id | BIGINT | 양수 PK. Auth 사용자 ID의 논리 참조, 서비스 간 DB FK 없음 |
| nickname | VARCHAR(20) | 기본 프로필 닉네임. 신규 가입에서 2~20자로 입력하며 기존 프로필은 NULL 허용 |
| profile_image_id | BIGINT | 첨부파일 ID. 신규 프로필은 Member 설정 `MEMBER_DEFAULT_PROFILE_IMAGE_ID`를 사용하며 미설정 시 NULL |
| account_status | VARCHAR(20) | ACTIVE, SUSPENDED, DELETING, DELETED. 회원 생명주기의 기준 |
| created_at, updated_at | TIMESTAMPTZ | 시각 |

회원가입 시 Auth가 인증 계정을 만들고 이벤트로 Member 프로필을 생성한다. Member가 탈퇴·정지 상태의 기준을 소유하고 Auth는 이를 반영해 토큰 발급과 쓰기를 차단한다. 비밀번호·휴대폰 키·약관 증적은 Auth에만 둔다.

사용자 웹·앱은 로그인 후 `GET /api/members/v1/me/profile-readiness`를 Access JWT로 호출한다. 일반 회원의 프로필 행이 없으면 `ready=false`를 반환하고, 프로필 생성 후에는 `ready=true`를 반환한다. 관리자에게는 프로필 없이도 `ready=true`를 반환한다.

`member-profile-creation-requested`의 JSON 필드 `event_id`와 `userId`는 양수 BIGINT 정수다. Kafka 파티션 키는 `userId`의 10진수 문자열이다. Member는 `member_profile_creation_events.event_id`를 양수 BIGINT 기본 키로 저장하고 프로필 생성과 같은 트랜잭션에서 커밋한다.

## Resume DB

이력서 관련 `resumes`, `resume_versions`, `resume_usage_reservations`, `resume_experiences`, `experience_selection_previews`는 Resume 서비스 소유다. 서비스 간 버전·경험 ID 연결은 논리 참조다.

### 이력서 목록 — `resumes`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | NOT NULL. Auth 서비스의 사용자 ID |
| title | VARCHAR(120) | 사용자가 구분할 제목 |
| status | VARCHAR(20) | ACTIVE, ARCHIVED, DELETING. 보관·삭제 중인 항목은 새 면접 선택과 사용 예약에서 제외 |
| current_version_id | BIGINT | NULL 허용. 현재 면접에 사용할 승인 버전 ID. 같은 이력서에 속한 버전인지 서비스에서 검증 |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

한 사용자에게 여러 `resumes`를 허용한다. 목록은 `user_id`, `status`, `updated_at DESC` 순으로 조회하며 제목, 현재 버전, 수정일, 사용한 면접 수를 표시한다. 이력서별 수정·새 버전 저장·보관·삭제 기능을 제공한다. 같은 제목도 허용하고 ID로 구분한다. 새 이력서 등록은 목록의 `이력서 추가`에서 시작한다.

### 이력서 버전 — `resume_versions`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| resume_id | BIGINT | FK → resumes.id |
| version_no | INTEGER | `(resume_id, version_no)` UNIQUE |
| approved_text_ciphertext | TEXT | NOT NULL. 사용자가 확인한 면접용 텍스트를 암호화해 저장 |
| created_at | TIMESTAMPTZ | NOT NULL |

수정 시 기존 승인 텍스트를 덮어쓰지 않고 새 버전을 추가한다. 새 면접은 `current_version_id`가 가리키는 승인 버전을 사용한다. 과거 면접은 시작 당시 선택한 `resume_version_id`를 유지한다. 제목과 상태만 `resumes`에서 관리한다.

원본 PDF와 추출 원문은 테이블에 저장하지 않는다. 임시 파일과 임시 추출 텍스트는 사용자 확인·저장 완료 후 삭제하고, 취소·오류로 남은 데이터도 정리한다.

### 이력서 사용 예약 — `resume_usage_reservations`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| resume_id | BIGINT | FK → resumes.id |
| resume_version_id | BIGINT | FK → resume_versions.id |
| interview_session_id | BIGINT | Interview의 세션 ID. `(interview_session_id)` UNIQUE, 서비스 간 DB FK 없음 |
| status | VARCHAR(20) | ACTIVE, RELEASED |
| created_at, released_at | TIMESTAMPTZ | 생성·해제 시각 |

Interview는 세션 ID를 확정한 후 질문 생성 전에 Resume에 사용 예약을 요청한다. Resume은 같은 DB 트랜잭션에서 이력서 행을 잠그고 ACTIVE 상태·소유권·버전을 확인한 뒤 예약을 생성한다. 예약 API는 세션 ID로 멱등 처리한다. 면접이 완료·종료·실패하고 이력서 문맥을 쓰는 대기 AI 작업도 없으면 Interview가 예약 해제를 요청한다. 피드백·총평이 PENDING이면 복구 또는 사용자의 종료 처리 전까지 예약을 유지한다. 실패한 해제는 outbox 재시도 대상으로 남긴다. 남은 ACTIVE 예약은 Interview 세션 상태와 주기적으로 대조해 불일치만 정리하며, Interview에 일시적으로 연결할 수 없다는 이유만으로 유효한 예약을 만료시키지 않는다.

### 추출된 이력서 경험 — `resume_experiences`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| resume_version_id | BIGINT | FK → resume_versions.id. 승인된 버전 기준으로만 추출 |
| kind | VARCHAR(20) | PROJECT, WORK, ACTIVITY. 프로젝트가 없을 때도 경험을 다룰 수 있게 함 |
| title_ciphertext | TEXT | 프로젝트·경험 제목. 민감 내용이 섞일 수 있어 암호화 |
| role_ciphertext | TEXT | 본인 역할. 근거가 없으면 비워 둠 |
| tech_ciphertext | TEXT | 사용 기술. 근거가 없으면 비워 둠 |
| problem_ciphertext | TEXT | 해결한 문제. 승인된 이력서에 근거가 없으면 비워 둠 |
| result_ciphertext | TEXT | 결과·수치. 추정값 생성 금지 |
| source_excerpt_ciphertext | TEXT | 승인된 이력서의 해당 근거 문장 |
| source_order | SMALLINT | 승인 텍스트 안에서의 순서 |
| extraction_version | VARCHAR(40) | 추출 규칙·모델 버전 |
| revision_no | INTEGER | 사용자 수정 시 증가. 기존 추천 미리보기 무효화 기준 |
| created_at | TIMESTAMPTZ | 생성 시각 |

이 테이블은 이력서를 저장할 때 즉시 AI로 생성하지 않는다. 첫 실제 면접에서 휴대폰 인증을 마친 뒤 경험 선택 단계에 진입하면 해당 이력서 버전에서 1회 추출하고, 같은 버전에서는 재사용한다. 새 이력서 버전은 새로 추출한다. AI가 반환한 근거 문장이 승인된 이력서 텍스트에 존재하는지 서버에서 확인하고, 없는 경력·기술·성과는 저장하지 않는다. 사용자가 잘못 분리된 프로젝트를 수정할 수 있다. 이력서 삭제 시 함께 삭제한다.

경험 수정 화면에서 제목·역할·기술·문제·성과의 표현과 잘못 나뉜 항목을 고칠 수 있다. 서버는 수정된 사실이 승인된 이력서의 근거 문장으로 뒷받침되는지 검증한다. 이력서에 없는 새로운 사실을 넣으려면 먼저 이력서 본문을 수정해 새 버전을 저장한다. 경험 수정 시 `revision_no`를 올리고 해당 버전의 기존 추천 미리보기를 무효화한다. 사용자는 새 AI 추천을 요청하거나 후보를 직접 고를 수 있다.

### 경험 추천 미리보기 — `experience_selection_previews`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| user_id, resume_version_id | BIGINT | 소유권·버전 확인용 |
| target_role | VARCHAR(160) | 필수. 관련성 평가 기준 |
| job_posting_digest | VARCHAR(128) | 선택 공고의 서버 계산 해시. 공고 원문을 캐시 키에 넣지 않음 |
| selected_experience_ids | JSONB | AI가 추천한 ID 0~3개. 사용자 수정 전 초안 |
| experience_revision_digest | VARCHAR(128) | 후보 ID·수정 번호의 서버 계산 해시. 수정 후 오래된 추천 재사용 방지 |
| reason_ciphertext | TEXT | 각 추천의 직무·공고 관련 근거. 민감 내용 암호화 |
| status | VARCHAR(20) | READY, FAILED, CONFIRMED, EXPIRED |
| expires_at, created_at | TIMESTAMPTZ | 미확정 미리보기 정리 기준 |

면접 설정과 선택 공고 입력 후 미리보기를 만든다. 목표 직무와 공고의 주요 업무·요구 기술을 우선 비교하고 목표 회사명만으로 프로젝트를 고르지 않는다. AI는 최대 3개를 추천하되 이력서에 적합한 경험이 적으면 1~2개 또는 0개를 반환한다. 화면은 추천 이유와 근거를 표시하고 사용자가 후보 목록에서 선택을 바꿀 수 있게 한다. 같은 버전·직무·공고 조합은 유효한 결과를 재사용한다. 미확정 미리보기는 짧은 보관 기간 뒤 삭제하고, 이력서·계정 삭제 때 즉시 정리한다.

### 이력서 API 초안

| 목적 | API | 응답·동작 |
|---|---|---|
| 내 이력서 목록 | `GET /api/resumes?status=ACTIVE&cursor=&size=` | 제목, 현재 버전, 수정일, 면접 사용 횟수. 본문 제외 |
| 이력서 상세 | `GET /api/resumes/{resumeId}` | 승인된 현재 버전 텍스트와 버전 목록. 본인만 조회 |
| 이력서 등록 | `POST /api/resumes` | 확인한 텍스트와 제목으로 첫 버전 생성 |
| 이력서 수정 | `POST /api/resumes/{resumeId}/versions` | 새 승인 버전 생성 후 현재 버전 전환 |
| 이력서 보관 | `PATCH /api/resumes/{resumeId}` | 상태 변경. 과거 면접 연결은 유지 |
| 이력서 삭제 | `DELETE /api/resumes/{resumeId}` | ACTIVE 사용 예약이 없을 때 DELETING으로 전환. 예약이 있으면 `RESUME_IN_USE`와 해당 면접 목록 반환 |
| 이력서 사용 예약·해제 | `POST /internal/resumes/{resumeId}/usage-reservations`, `DELETE /internal/resume-usage-reservations/{sessionId}` | Interview 서비스만 호출. 세션 ID로 멱등 처리 |
| 경험 후보 조회·수정 | `GET /api/resumes/{resumeId}/versions/{versionId}/experiences`, `PATCH /api/resume-experiences/{experienceId}` | 버전과 소유권 확인. 수정 사실의 근거 검증·수정 번호 증가·추천 무효화 |
| 활용 경험 미리보기 | `POST /api/interview-previews` | 이력서 버전·직무·선택 공고로 추천 ID 최대 3개와 근거 반환. 휴대폰 인증 필요, 한도·캐시 적용 |
| 면접 시작 | `POST /api/interviews` | `resumeVersionId`는 선택. 값이 있으면 소유권과 상태 재검증 |

## Interview DB

### 면접 세션 — `interview_sessions`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | NOT NULL. Auth 서비스 사용자 ID |
| resume_version_id | BIGINT | NULL 허용. 선택한 경우 FK → resume_versions.id, 미선택 면접은 NULL |
| target_company | VARCHAR(160) | 선택 입력 |
| target_role | VARCHAR(160) | 필수 입력 |
| job_posting_text_ciphertext | TEXT | 선택 입력 공고 본문 |
| mode | VARCHAR(20) | TEXT, VOICE, MIXED |
| status | VARCHAR(20) | PREPARING, IN_PROGRESS, COMPLETED, ABANDONED, FAILED |
| question_source | VARCHAR(20) | AI 또는 TEMPLATE. 템플릿 연습은 AI 면접 일일 한도에서 제외 |
| ai_state | VARCHAR(20) | NOT_APPLICABLE, READY, PENDING, UNAVAILABLE. TEMPLATE은 NOT_APPLICABLE, AI 면접 장애로 결과 대기 중이면 PENDING |
| base_question_count | SMALLINT | 기본 질문 수 5개. 꼬리질문은 답변에 따라 0~5개 생성 |
| total_question_count | SMALLINT | 실제 생성된 질문 수. 진행 중 5~10, 완료 시 확정. 기본 질문과 꼬리질문 합계 |
| question_set_mode | VARCHAR(20) | NEW 또는 REUSE. 기본값 NEW |
| source_session_id | BIGINT | NULL 허용. REUSE일 때 본인 완료 세션 ID 참조 |
| selected_experience_ids | JSONB | 선택한 경험 ID 최대 3개. 이력서 없이 진행하면 빈 배열 |
| selection_context_ciphertext | TEXT | 질문 생성에 사용한 승인 경험의 요약 스냅샷. 이력서 삭제 시 제거 |
| answer_time_limit_seconds | SMALLINT | 60, 120, 180 중 선택. 기본 120. 기본·꼬리질문에 공통 적용 |
| start_idempotency_key | VARCHAR(128) | `(user_id, start_idempotency_key)` UNIQUE |
| started_at, completed_at, created_at | TIMESTAMPTZ | 시작·완료 시각 |

이력서 삭제와 사용 예약은 모두 Resume DB의 같은 이력서 행을 잠그고 순서대로 처리한다. ACTIVE 예약이 있으면 삭제를 거절하고 `RESUME_IN_USE`와 해당 세션 ID 목록을 반환한다. Interview가 본인 세션의 직무·목표 회사·시작일·상태를 조회해 모달에 보여준다. 삭제가 먼저 처리되면 Resume은 상태를 DELETING으로 바꾸고 이후의 새 사용 예약을 거절한다. 이 경계에는 서비스 간 DB 잠금을 사용하지 않는다.

ACTIVE 예약이 없으면 확인 모달 후 삭제를 접수하고 DELETING 상태로 새 예약을 차단한다. Resume의 삭제 이벤트를 받은 Interview는 완료·종료·실패한 과거 면접의 `resume_version_id`, 경험 ID, `selection_context_ciphertext` 연결을 제거하고 완료 이벤트를 보낸다. 그 뒤 Resume이 승인 텍스트와 모든 버전을 삭제한다. 삭제 처리 중에는 목록에 진행 상태를 표시하고, 실패하면 재시도한다. 과거 질문·답변에는 이력서 경험이 포함될 수 있으므로 확인 모달에서 면접 기록이 별도로 유지됨을 안내한다.

새 면접에서 이력서는 선택 사항이다. 사용자는 `ACTIVE` 이력서 중 하나를 고르거나 이력서 없이 진행할 수 있다. 선택한 경우 서버는 해당 버전의 소유권과 사용 가능 상태를 재검증한다. 선택하지 않으면 목표 직무(필수)와 채용 공고(선택)를 바탕으로 질문을 만든다. 이력서가 0개여도 면접 설정으로 이동할 수 있다. 클라이언트가 보낸 텍스트나 제목만으로 소유권을 판단하지 않는다.

이력서를 선택한 면접은 채용 공고 단계 다음에 `활용 경험 확인`으로 이동한다. 서버가 관련 경험을 최대 3개 추천하고 사용자가 후보를 바꾼 뒤 시작한다. 확정된 ID의 소유권·버전 일치를 다시 검증하여 세션에 저장하고, 질문 생성에는 그 경험의 근거와 목표 직무·공고의 필요한 부분만 전달한다. 전체 PDF 원본이나 무관한 프로젝트 상세를 질문 생성 호출마다 반복 전송하지 않는다. 이력서가 없거나 적합한 경험이 없으면 직무·공고 중심 질문으로 진행한다. 이력서 삭제 시 완료된 면접의 질문·답변은 유지하지만 `selection_context_ciphertext`와 경험 ID 연결은 제거한다.

답변 시간은 질문별 연습 타이머다. 시간이 끝나면 텍스트 초안을 보존하고 사용자가 확인해 제출하도록 한다. 음성은 녹음을 종료한 뒤 전사·수정을 거쳐 제출한다. 서버가 설정값을 검증하며 시간 종료만으로 답변을 자동 제출하지 않는다.

`NEW`는 시작 시 기본 질문 5개를 생성·저장한다. `REUSE`는 사용자가 소유한 완료 AI 면접의 기본 질문을 순서대로 새 세션에 복사하고 새 답변·피드백을 받는다. 기존 꼬리질문은 복사하지 않고 새 답변을 바탕으로 필요할 때 생성한다. 두 방식 모두 AI 면접 세션을 생성하며 하루 3회 시작 횟수와 동시 진행 5개 제한에 포함한다. TEMPLATE 연습은 별도 유형이며 하루 3회 AI 면접 한도에서는 제외한다. 재연습 전 원본 세션 소유권·상태를 검증한다.

OpenAI의 크레딧·사용 한도 오류는 일시적인 요청 속도 제한과 구분한다. 크레딧·사용 한도 오류 또는 제공사 장애가 확인되면 AI 서비스의 모델 라우터가 Ollama를 시도한다. 모델별 출력 형식을 AI 서비스에서 검증하고, 각 작업의 제공사·모델을 기록한다. 같은 면접은 가능하면 같은 제공사를 유지하되 중간 장애 시 Interview가 보존한 질문·답변으로 문맥을 재구성해 전환할 수 있다. Ollama 호스트는 운영 중 상시 접근 가능한 서버로 구성하고, 헬스 체크 실패 시 AI 호출을 반복하지 않는다.

두 모델 모두 사용할 수 없으면 새 면접 설정에서 `기본 질문 연습`을 선택할 수 있다. 직무 분류별 사전 검수된 질문 5개를 Interview 저장소에서 선택하며 `question_source=TEMPLATE`, `ai_state=NOT_APPLICABLE`로 기록한다. 템플릿 연습은 AI 맞춤 질문·즉시 AI 피드백·꼬리질문·AI 총평을 제공한다고 표시하지 않는다. 답변을 모두 마치면 `COMPLETED`이며 화면에는 `기본 질문 연습 완료`로 표시한다. 이 유형은 복구 후에도 AI 피드백 재시도 대상이 아니다. 실제 AI 호출이 없는 템플릿 연습은 계정·휴대폰 기준 하루 3회 AI 면접 한도와 AI 미리보기 한도를 차감하지 않는다. 남용 방지를 위한 일반 요청 제한과 동시 진행 5개 제한은 유지한다. 정상 AI 면접 중 두 모델이 중단되면 이미 생성된 기본 질문과 답변 초안을 보존하고 남은 질문 답변을 허용한다. 생성되지 않은 꼬리질문은 임의로 만들지 않으며 `question_source=AI`, `ai_state=PENDING`과 피드백·총평 대기 상태를 기록하고 복구 후 동일 작업 키로 재시도한다. 화면에는 `답변 저장됨 · AI 피드백 생성 대기`를 표시한다.

질문 수 선택 UI는 두지 않는다. 기본 질문은 5개로 고정하고 각 기본 질문에 꼬리질문을 최대 1개만 연결한다. 꼬리질문은 답변에 따라 생략할 수 있어 세션 전체 질문 수는 5~10개다. `total_question_count`는 실제 저장된 질문 행 수와 일치하도록 꼬리질문 생성 트랜잭션에서 갱신하며, 면접 내역에는 완료된 최종 수를 표시한다. 꼬리질문의 꼬리질문은 허용하지 않는다.

첫 출시는 텍스트 답변, 음성 답변 녹음·전사(STT), 질문 읽어주기 TTS를 모두 포함한다. 기본 질문과 꼬리질문에 ‘읽어주기·멈춤·다시 듣기’를 제공하며 사용자 동작으로 재생한다. Next.js 웹은 브라우저 SpeechSynthesis, React Native Android는 기기 TTS를 사용한다. 기기의 한국어 음성이 없거나 재생이 실패하면 텍스트 질문은 그대로 보이고 면접을 계속할 수 있다. 재생 중 다른 질문으로 이동하면 이전 읽기를 중단한다. TTS 오디오는 서버에 생성·저장하지 않고 AI 서비스 호출 횟수에도 포함하지 않는다. 음성 답변은 AI 서비스가 임시 파일로 받아 전사한다. 전사 응답 직후 성공·실패와 관계없이 서버 임시 파일을 삭제한다. 사용자 기기에도 전사 확인 화면으로 넘어가면 녹음 원본을 지우고, 확인·수정된 텍스트만 Interview에 제출·보관한다. 전사 실패 시 재녹음하거나 텍스트 입력으로 전환한다. 면접 내역에서 음성 원본 재생은 제공하지 않는다.

### 이력서 PDF에서 활용 경험까지의 처리 계약

1. 업로드 요청에서 파일 형식·크기·페이지 수를 검증한다. 서버가 읽을 수 있는 PDF 텍스트를 추출하고 문단·줄바꿈·중복 머리말을 정리한다. 텍스트가 없는 스캔 PDF는 초기 버전에서 OCR로 자동 처리하지 않고 직접 입력 경로를 보여준다. 업로드 원본과 추출 원문은 임시 데이터로만 다룬다.
2. 연락처·주소 등 질문에 필요 없는 개인정보를 탐지해 가림 후보를 표시한다. 사용자가 실제 AI 전송용 텍스트를 확인·수정하고 저장한다. 원본 PDF는 AI 서비스에 전달하지 않는다.
3. 인증된 첫 면접 준비에서 승인 텍스트를 프로젝트·경력·활동 단위로 분리한다. 긴 텍스트는 문단 경계를 기준으로 조각내어 각 조각에서 후보를 추출한 뒤 동일 프로젝트의 중복 후보를 합친다. 경험별 근거 문장을 승인 텍스트와 대조한다. 후보가 많더라도 이 단계에서 임의로 앞쪽 프로젝트만 남기지 않는다.
4. 목표 직무와 공고의 주요 업무·지원 조건을 사용해 후보를 관련성 순으로 평가한다. 회사명은 약한 보조 정보로만 취급한다. 추천은 최대 3개이며 동일한 경험만 반복되지 않게 역할·기술·문제 해결 관점을 고려한다. 추천 이유는 해당 직무·공고 문구와 이력서 근거를 연결해 짧게 반환한다. 점수는 내부 정렬용이며 사용자에게 객관적 역량 점수처럼 표시하지 않는다.
5. 웹·앱은 추천 경험과 이유, 전체 후보 목록을 보여준다. 사용자는 최대 3개를 직접 선택·해제할 수 있으며 선택만 바꿀 때는 AI를 다시 호출하지 않는다. 후보 내용이 잘못 추출되었다면 별도 경험 수정 화면에서 승인 텍스트를 근거로 고친다. 수정하면 기존 추천은 무효화되고 새 추천 요청은 별도 미리보기 한도에 집계된다. 한도가 부족하면 직접 선택해 진행할 수 있다.
6. `POST /api/interviews`는 선택한 ID가 해당 이력서 버전에 속하는지 재검증한다. 질문 생성 AI에는 확정된 경험의 제목·역할·기술·문제·성과 중 실제 근거가 있는 항목만 넣고 기본 질문 5개를 요청한다. 각 질문이 사용한 경험 ID를 내부 메타데이터로 남기며, 경험에 없는 수치나 역할을 사실로 전제하는 질문은 거절한다. 질문은 한 프로젝트에 과도하게 몰리지 않도록 검증한다.
7. 꼬리질문 생성에는 현재 질문의 관련 경험 근거와 직전 답변을 전달한다. 이력서 전체를 매번 보내지 않는다. 재연습 `REUSE`는 원래 기본 질문을 복사하므로 경험 자동 선정을 다시 실행하지 않는다.

미리보기의 AI 호출은 실제 면접 시작 횟수에 포함하지 않지만 비용 남용을 막아야 한다. 같은 이력서 버전·경험 수정 번호·직무·공고 조합은 결과를 재사용하고, 새로운 AI 미리보기 호출은 인증된 계정과 휴대폰 키 각각 하루 3회로 제한한다. 실패한 호출은 제외한다. 이 상한은 면접 시작 3회와 다른 값으로 저장·집계한다. 한도 소진 시 이미 만든 유효한 미리보기 조회와 후보 수동 변경은 허용한다. 단, 수정 전의 오래된 추천은 재사용하지 않고 후보 직접 선택만 허용한다. AI 추출·추천 실패 시 입력을 보존하고 재시도하거나 이력서 경험 선택을 건너뛰어 직무·공고 중심으로 진행할 수 있게 한다. 실패한 면접 질문 생성은 기존 정책대로 하루 면접 시작 횟수를 차감하지 않는다.

### 동시 진행 면접 제한

한 계정에서 `PREPARING` 또는 `IN_PROGRESS` 상태인 면접은 최대 5개다. 새 면접 시작 직전에 이 두 상태를 합산해 5개이면 `ACTIVE_SESSION_LIMIT_REACHED`로 거절한다. `COMPLETED`, `ABANDONED`, `FAILED`는 제외한다. 기존 세션 이어하기·완료·종료와 피드백 재시도는 허용한다. 종료한 면접은 동시 진행 슬롯을 비우지만, 이미 차감된 하루 3회 시작 횟수는 돌려주지 않는다.

동시 시작 요청이 5개를 넘기지 않도록 Interview DB에서 사용자별 시작 요청을 직렬화하고, 같은 트랜잭션에서 상태 개수와 일일 한도를 확인한 뒤 세션을 만든다. `interview_sessions(user_id, status)` 인덱스를 둔다. 질문 생성 실패로 `FAILED`가 된 세션은 진행 개수에서 즉시 빠진다. `GET /api/interviews/quota`는 오늘 남은 시작 횟수와 진행 중 개수·최대 개수를 함께 반환한다. 클라이언트 표시값과 관계없이 서버가 최종 검사한다.

하루 3회 한도에 걸린 시작 요청은 `DAILY_QUOTA_EXHAUSTED`와 다음 시작 가능 시각(Asia/Seoul)을 반환한다. 웹·앱은 이를 받아 한도 소진 모달을 표시한다. 모달에서 진행 중 면접 목록으로 이동하거나 닫을 수 있다. 이 거절 요청으로 세션이나 추가 사용 기록을 만들지 않는다.

### 면접 질문·답변 — `interview_turns`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| session_id | BIGINT | FK → interview_sessions.id |
| parent_turn_id | BIGINT | FK → interview_turns.id, 기본 질문은 NULL |
| kind | VARCHAR(20) | BASE, FOLLOW_UP |
| sequence_no | SMALLINT | 세션 내 표시 순서. `(session_id, sequence_no)` UNIQUE |
| question_category | VARCHAR(20) | EXPERIENCE, ROLE_TECH, SITUATIONAL. 기본 질문의 배분 검증용 |
| related_experience_id | BIGINT | NULL 허용. 근거 경험 ID, 삭제 시 NULL. 직무·상황 질문은 NULL |
| question_text | TEXT | NOT NULL |
| answer_text_ciphertext | TEXT | 답변 확정 시 저장. 음성은 사용자가 수정한 전사 텍스트 |
| answer_mode | VARCHAR(20) | TEXT, VOICE |
| status | VARCHAR(20) | ASKED, ANSWERED, FEEDBACK_PENDING, FEEDBACK_READY. AI 장애 중에는 FEEDBACK_PENDING 유지 |
| answer_idempotency_key | VARCHAR(128) | 중복 제출 방지. 세션 단위 UNIQUE 정책 |
| answered_at, created_at | TIMESTAMPTZ | 시각 |

`FOLLOW_UP`은 같은 세션의 `BASE` turn 하나에만 연결하고, 꼬리질문의 꼬리질문은 허용하지 않는다. 꼬리질문은 부모 기본 질문의 분류와 관련 경험 ID를 이어받는다. `related_experience_id`는 같은 세션에서 선택한 이력서 버전의 경험이어야 한다. 이력서 삭제 시 완료된 면접의 질문은 남기고 이 연결만 NULL로 정리한다. DB 제약만으로 확인하기 어려운 조건은 서비스에서 검증한다.

기본 질문 5개의 초기 배분은 선택한 경험마다 1개씩 최대 3개의 `EXPERIENCE`, 최소 1개의 `ROLE_TECH`, 최소 1개의 `SITUATIONAL`이다. 선택 경험이 3개 미만이면 남는 자리는 공고·직무 관련 `ROLE_TECH` 질문으로 채운다. 경험이 없으면 직무·공고와 상황 질문으로 5개를 구성한다. AI 응답의 개수·분류·경험 ID의 유효성·유사 질문 중복을 서버에서 검증하며 실패하면 제한적으로 재생성한다. 선택 경험에 쓰이지 않은 경험 ID를 AI가 반환하면 저장하지 않는다.

### 질문별 피드백 — `turn_feedback`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| turn_id | BIGINT | FK → interview_turns.id, UNIQUE |
| strengths | JSONB | 강점 항목. 문장 목록 |
| improvements | JSONB | 보완점 항목 |
| evidence | JSONB | 실제 답변의 근거 문장·설명 |
| next_tip | TEXT | 다음 답변 제안 |
| model_version | VARCHAR(80) | 생성에 사용한 모델·프롬프트 버전 추적용 |
| created_at | TIMESTAMPTZ | NOT NULL |

### 면접 총평 — `interview_summaries`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| session_id | BIGINT | FK → interview_sessions.id, UNIQUE |
| overall_strengths | JSONB | 전체 강점 |
| priority_improvements | JSONB | 우선 개선점 |
| next_practice | JSONB | 다음 연습 제안 |
| status | VARCHAR(20) | PENDING, READY. AI 장애 시 PENDING 유지 |
| created_at | TIMESTAMPTZ | NOT NULL |

### 일일 면접 횟수 — `quota_counters`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| subject_type | VARCHAR(10) | USER, PHONE |
| subject_key | VARCHAR(128) | USER는 user_id 문자열, PHONE은 verified_phone_key |
| usage_date | DATE | Asia/Seoul 기준 날짜 |
| used_count | SMALLINT | 0~3 |
| updated_at | TIMESTAMPTZ | NOT NULL |

`(subject_type, subject_key, usage_date)` UNIQUE. `question_source=AI`인 면접 시작 시에만 USER와 PHONE 두 행을 같은 DB 트랜잭션에서 잠그고 둘 다 3 미만일 때만 증가시킨다. TEMPLATE 연습에는 카운터 행을 예약·증가하지 않는다. 단일 번호를 여러 계정이 써도 AI 면접 합계 3회를 넘지 않게 한다.

### 면접 횟수 사용 내역 — `quota_usages`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| counter_id | BIGINT | FK → quota_counters.id |
| session_id | BIGINT | FK → interview_sessions.id |
| status | VARCHAR(20) | RESERVED, CONSUMED, RELEASED |
| created_at, finalized_at | TIMESTAMPTZ | 시각 |

AI 면접 세션에만 USER·PHONE 사용 기록을 각각 1건씩 둔다. TEMPLATE 연습 세션에는 `quota_usages`를 만들지 않는다. AI 질문 생성 실패로 면접을 시작하지 못하면 두 예약을 해제하고 카운터를 되돌린다. 성공 시 CONSUMED로 확정한다. `UNIQUE(counter_id, session_id)`를 둔다.

### 경험 미리보기 횟수 — `preview_quota_counters`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| subject_type, subject_key | VARCHAR(10), VARCHAR(128) | USER 또는 PHONE. 실제 면접 한도와 같은 식별 기준 |
| usage_date | DATE | Asia/Seoul 기준 날짜 |
| used_count | SMALLINT | 새로운 AI 경험 추천 미리보기 성공 횟수. 초기 상한 3 |
| updated_at | TIMESTAMPTZ | 갱신 시각 |

`(subject_type, subject_key, usage_date)` UNIQUE. USER·PHONE 두 행을 잠그고 새 AI 추천의 예약·확정을 원자적으로 처리한다. 같은 입력의 캐시 재조회와 경험의 수동 선택에는 적용하지 않는다. 실패한 추천은 예약을 해제한다. 한도 초과 시 `PREVIEW_QUOTA_EXHAUSTED`와 다음 가능 시각, 재사용할 수 있는 기존 미리보기 목록을 반환한다. 사용자는 기존 결과를 열거나 후보를 직접 골라 면접을 시작할 수 있다. 이 한도는 실제 면접 하루 3회와 별개이며 해당 화면에서 구분해 안내한다.

질문 생성 재시도는 원래 `start_idempotency_key`와 세션을 재사용한다. 실패를 재시도하더라도 새 면접이나 별도 사용 횟수를 만들지 않는다. 확정 전 실패한 세션은 `FAILED`로 끝나며 활성 면접 5개에도 포함되지 않는다.

## AI DB

### AI 호출 내역 — `ai_invocations`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| operation_key | VARCHAR(128) | 같은 세션·단계의 논리 작업을 식별해 중복 호출 방지 |
| attempt_no | SMALLINT | 논리 작업 안의 실제 호출 차수 |
| session_id, turn_id | BIGINT | Interview 서비스 참조 ID. 외래키 없음 |
| task_type | VARCHAR(30) | QUESTIONS, TURN_FEEDBACK, FOLLOW_UP, SUMMARY, TRANSCRIPTION |
| status | VARCHAR(20) | PENDING, SUCCEEDED, FAILED |
| provider, model_name | VARCHAR(80) | OPENAI, OLLAMA 및 실제 모델명. 비용·품질 분석용 |
| prompt_version | VARCHAR(40) | 호출 규칙 버전 |
| input_tokens, output_tokens | INTEGER | 제공되는 경우만 저장 |
| latency_ms | INTEGER | 지연 시간 |
| error_code | VARCHAR(80) | 민감한 응답 본문 제외 |
| created_at, finished_at | TIMESTAMPTZ | 시각 |

프롬프트 원문, 이력서 텍스트, 답변, 음성 원문은 AI 호출 로그에 저장하지 않는다.

### AI 호출 비용·재시도 정책

정상 완료 세션의 면접 진행 호출은 기본 질문 묶음 생성 1회, 기본 답변 5개의 피드백·꼬리질문 판단을 결합한 호출 5회, 실제 생성된 꼬리질문 답변 피드백 최대 5회, 마지막 총평 1회로 최대 12회다. 꼬리질문이 없으면 7회다. 경험 추출·추천은 면접 시작 전 별도 작업이며 이 수치에 넣지 않는다. TTS는 기기 재생이라 AI 호출에 넣지 않는다.

12회는 정상 흐름의 예상 최대치이며 사용자에게 적용하는 강제 종료 한도가 아니다. `operation_key`로 중복 클릭·새로고침·네트워크 재전송이 같은 작업을 중복 실행하지 않게 한다. 실패한 작업의 자동 재시도는 1회까지만 하고, 계속 실패하면 저장된 답변·세션 상태를 보존하여 사용자가 명시적으로 다시 시도할 수 있게 한다. 명시적 재시도에도 속도 제한을 적용하고 장애가 계속되면 운영자가 확인할 수 있는 상태로 둔다. 한 번에 보내는 문맥은 해당 질문의 관련 경험·답변으로 좁히고 작업별 입력·출력 토큰 예산을 설정한다. 정확한 토큰 상한과 제공사 비용 경보값은 모델 선정·실측 후 확정한다. 호출 수·토큰 수·지연·오류만 관측하며 원문 이력서·답변을 관측 로그에 넣지 않는다.

모든 제공사가 실패해도 이미 저장된 답변은 유지한다. 대기 중인 피드백·총평 작업은 `operation_key`로 중복 실행을 막으며 복구 후 재시도할 수 있다. 사용자 화면에는 AI 결과가 아직 생성되지 않았음을 명확히 표시한다. 템플릿 연습에서 생성하지 않은 AI 결과는 `PENDING`으로 위장하지 않고 제공 대상 아님으로 표시한다.

## Community DB

### 커뮤니티 공개 프로필 — `community_profiles`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| user_id | BIGINT | PK. Auth 서비스 사용자 ID |
| nickname | VARCHAR(20) | UNIQUE, NOT NULL. 게시글·댓글에 표시할 이름, 2~20자 |
| created_at, updated_at | TIMESTAMPTZ | 시각 |

이메일이나 실명을 공개하지 않는다. 닉네임 변경 시 과거 게시글의 표시 이름도 현재 닉네임으로 보일지 정책을 정한다.

### 공지사항 — `notice_posts`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| author_user_id | BIGINT | 관리자 사용자 ID. Auth 서비스 참조값 |
| title | VARCHAR(200) | NOT NULL. 최대 200자 |
| summary | VARCHAR(300) | 목록 카드에 표시할 짧은 설명, 최대 300자 |
| body | TEXT | NOT NULL. 운영 입력 최대 20,000자 |
| status | VARCHAR(20) | DRAFT, PUBLISHED, HIDDEN |
| is_pinned | BOOLEAN | 상단 고정 여부 |
| published_at, created_at, updated_at | TIMESTAMPTZ | 시각 |

공지 작성·수정은 관리자 권한에서만 허용한다. 공지 목록과 상세는 비로그인 읽기를 허용한다. 목록은 `summary`, 제목, 게시일만 반환하고 본문은 상세 API에서 조회한다.

### 공지사항 읽음 기록(선택) — `notice_reads`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| notice_id | BIGINT | FK → notice_posts.id |
| user_id | BIGINT | Auth 서비스 사용자 ID |
| read_at | TIMESTAMPTZ | 읽은 시각 |

`(notice_id, user_id)`를 PK 또는 UNIQUE로 둔다. 공지 읽음 표시가 필요하지 않으면 이 테이블은 만들지 않는다.

### 질문 커뮤니티 게시글 — `question_posts`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| author_user_id | BIGINT | Auth 서비스 사용자 ID |
| source_turn_id | BIGINT | 선택. Interview 서비스 질문 ID. 공개 API에 노출하지 않음 |
| title | VARCHAR(200) | NOT NULL. 최대 200자 |
| category | VARCHAR(40) | BACKEND, FRONTEND, COMMON 등 목록 필터용 분류 |
| question_text | TEXT | 사용자가 게시 전 확인·수정한 공개 질문, 최대 2,000자 |
| context_text | TEXT | 선택. 직무 등 공개하기로 한 배경, 최대 2,000자 |
| author_answer_text | TEXT | 선택. 본인 답변을 공유할 때만 저장, 최대 5,000자 |
| status | VARCHAR(20) | DRAFT, PUBLISHED, HIDDEN, DELETED |
| published_at, created_at, updated_at | TIMESTAMPTZ | 시각 |

면접 질문을 커뮤니티에 가져올 때 원본 질문·이력서·답변을 자동 게시하지 않는다. 사용자가 공개할 문장을 미리보기에서 수정하고 명시적으로 게시한다. `source_turn_id`는 작성 편의와 내부 추적용이며 게시글은 별도 스냅샷으로 저장한다. 원본 면접 기록을 삭제할 때 연결과 게시글 처리 방식을 사용자에게 안내한다.

계정 탈퇴 시 작성자의 게시글·댓글 본문과 작성자 연결을 삭제한다. 다른 회원 댓글의 맥락이 필요한 게시글은 내용 없는 삭제 표시만 남긴다. 탈퇴 처리 완료 후 본문이나 닉네임이 공개 조회·일반 검색에 나타나지 않아야 한다.

목록 카드의 미리보기는 `question_text`에서 길이를 제한해 만든다. 댓글 수는 처음에는 게시글 목록 조회 시 집계하고, 규모가 커지면 별도 카운터 컬럼을 검토한다.

### 질문 커뮤니티 댓글 — `question_comments`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| post_id | BIGINT | FK → question_posts.id |
| author_user_id | BIGINT | Auth 서비스 사용자 ID |
| body | TEXT | 답변 예시, 개선 의견 등. 최대 2,000자 |
| status | VARCHAR(20) | PUBLISHED, HIDDEN, DELETED |
| created_at, updated_at | TIMESTAMPTZ | 시각 |

### 커뮤니티 신고 — `community_reports`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| reporter_user_id | BIGINT | Auth 서비스 사용자 ID |
| target_type | VARCHAR(20) | POST, COMMENT |
| target_id | BIGINT | 대상 ID. 타입별 존재 여부는 서비스에서 검증 |
| reason | VARCHAR(40) | 개인정보 노출, 스팸, 부적절한 내용 등 |
| status | VARCHAR(20) | OPEN, REVIEWED, DISMISSED |
| created_at, reviewed_at | TIMESTAMPTZ | 시각 |

커뮤니티를 공개한다면 삭제·신고·숨김 처리는 초기 버전부터 필요하다. 게시글·댓글에 이력서나 제3자 개인정보가 들어가지 않도록 작성 안내와 신고 경로를 둔다.

### 관리자 작업 기록 — `admin_action_logs`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK |
| actor_user_id | BIGINT | Auth의 ADMIN 사용자 ID |
| action | VARCHAR(40) | NOTICE_CREATE, NOTICE_PUBLISH, NOTICE_HIDE, POST_HIDE, COMMENT_HIDE, REPORT_RESOLVE 등 |
| target_type, target_id | VARCHAR(20), BIGINT | 작업 대상 유형·ID |
| reason_code | VARCHAR(40) | 숨김·신고 처리 사유 코드, 선택 |
| created_at | TIMESTAMPTZ | 작업 시각 |

관리자 기능은 별도 관리자 저장소의 Next.js 웹에서 제공하고 Android 관리자 앱은 두지 않는다. Auth의 `ADMIN` 역할을 서버가 매 요청 검증한다. 공지 출시 때 공지 목록·작성·수정·게시·숨김을 먼저 제공한다. 커뮤니티 출시 때 신고 목록·상세, 게시글·댓글 숨김, 신고 처리 상태 변경을 추가한다. 관리 작업은 `admin_action_logs`에 대상·행동·시각만 기록하고 이력서·답변 원문은 기록하지 않는다. 커뮤니티 서비스 소유 테이블을 다른 서비스가 직접 수정하지 않는다.

### 목록·상세 조회를 위한 인덱스

| 테이블 | 인덱스 | 용도 |
|---|---|---|
| notice_posts | `(status, is_pinned DESC, published_at DESC, id DESC)` | 공지 목록에서 고정 공지와 최신 글 조회 |
| question_posts | `(status, published_at DESC, id DESC)` | 전체 질문 목록 최신순 조회 |
| question_posts | `(status, category, published_at DESC, id DESC)` | 직무 분류별 질문 목록 |
| question_comments | `(post_id, status, created_at ASC, id ASC)` | 게시글 상세의 댓글 페이지 조회 |
| community_reports | `(status, created_at DESC)` | 운영자 신고 처리 목록 |

목록은 페이지 크기 제한과 커서 기반 다음 페이지 조회를 적용한다. 숨김·삭제 상태는 공개 목록과 상세에서 제외하고, 작성자·운영자에게만 필요한 상태를 별도 권한으로 보여준다. 상세 화면의 `id` 조회는 기본키를 사용한다.

### Community API 초안 — 목록과 상세 분리

| 화면·동작 | 엔드포인트 | 반환 범위 |
|---|---|---|
| 공지 목록 | `GET /api/notices?cursor=&size=` | 고정 여부, 제목, 요약, 게시일. 본문 제외 |
| 공지 상세 | `GET /api/notices/{noticeId}` | 제목, 본문, 게시일, 작성 주체 |
| 질문 목록 | `GET /api/community/questions?category=&cursor=&size=` | 제목, 분류, 짧은 미리보기, 댓글 수, 게시일 |
| 질문 상세 | `GET /api/community/questions/{postId}` | 질문 전체, 공개하기로 한 배경·본인 답변, 작성자 닉네임 |
| 댓글 목록 | `GET /api/community/questions/{postId}/comments?cursor=&size=` | 공개 댓글과 작성자 닉네임 |
| 질문 게시 | `POST /api/community/questions` | 사용자가 확인·수정한 공개 문구만 저장 |
| 댓글 작성 | `POST /api/community/questions/{postId}/comments` | 로그인 사용자만 작성 |
| 관리자 공지 | `POST/PATCH /api/admin/notices`, `POST /api/admin/notices/{id}/publish`, `POST /api/admin/notices/{id}/hide` | ADMIN 권한과 작업 기록 |
| 관리자 신고·숨김 | `GET /api/admin/reports`, `POST /api/admin/reports/{id}/resolve`, `POST /api/admin/community/{targetType}/{id}/hide` | 커뮤니티 출시 시 추가. ADMIN 권한과 작업 기록 |

공지의 목록과 상세, 질문의 목록과 상세는 **각각 독립 화면**이다. 목록에서 항목을 누르면 ID를 경로에 넣어 상세를 조회하고, 상세의 뒤로 가기는 목록의 필터·스크롤 위치를 복원한다. 이 복원 상태는 클라이언트 라우팅 상태이며 DB 테이블을 추가하지 않는다.

## 사용자 입력 길이와 파일 제한

| 입력 | 화면·API 검증 기준 | 저장 기준 |
|---|---|---|
| 이메일 아이디 | 최대 254자, 형식·중복 확인 | `users.email VARCHAR(254)` |
| 비밀번호·확인 | 8~128자, 두 값 일치 | 해시만 `VARCHAR(255)`, 확인값 저장 안 함 |
| 휴대폰 번호 | 국내 `010`으로 시작하는 숫자 11자리. 하이픈·공백 제거 후 검사 | 원문 대신 인증된 번호 키만 저장 |
| 커뮤니티 닉네임 | 2~20자 | `VARCHAR(20)` |
| 이력서 제목 | 최대 120자 | `VARCHAR(120)` |
| 확인한 이력서 본문 | 사용자 글자 수 `maxlength` 없음 | 암호화한 `TEXT`. 요청 본문 크기 2 MiB 제한 |
| 업로드 PDF | 파일 최대 10 MiB, 최대 50페이지 | 원본 임시 처리 후 삭제. 스캔 PDF는 직접 입력 안내 |
| 목표 회사·직무 | 각각 최대 160자 | `VARCHAR(160)` |
| 채용 공고 본문 | 최대 10,000자 | 암호화한 `TEXT` |
| 경험 카드 제목 | 최대 120자 | 암호화한 `TEXT` |
| 경험 카드 역할·기술·문제·성과 | 각 항목 최대 1,000자 | 암호화한 `TEXT` |
| 텍스트 면접 답변 | 최대 5,000자 | 암호화한 `TEXT` |
| 공지 제목·요약·본문 | 각각 200자·300자·20,000자 | `VARCHAR(200)`, `VARCHAR(300)`, `TEXT` |
| 커뮤니티 글 제목·질문 | 각각 200자·2,000자 | `VARCHAR(200)`, `TEXT` |
| 커뮤니티 글 배경·공개 답변 | 각각 2,000자·5,000자 | `TEXT` |
| 커뮤니티 댓글 | 최대 2,000자 | `TEXT` |
| 신고 사유 | 서버가 정의한 코드 중 선택 | `VARCHAR(40)` 코드, 자유 입력 없음 |

글자 수는 사용자에게 보이는 유니코드 문자 기준으로 계산하고, 공백만 있는 필수 입력은 거절한다. 웹·앱은 남은 글자 수를 보여주되 Auth·Resume·Interview·Community 서버가 각자 소유한 입력 규칙을 다시 검증한다. 이메일·휴대폰 번호는 정규화 후 길이와 형식을 확인한다. 이력서 본문은 글자 수 제한을 두지 않지만 요청 크기와 PDF 자원 제한을 적용한다. 한도 초과 시 내용을 조용히 자르지 않고 오류와 수정 방법을 안내한다. 긴 이력서는 저장 후 프로젝트·문단별로 분할해 AI에 보내며, PDF 전체나 이력서 전체를 질문·꼬리질문 생성 호출마다 반복 전송하지 않는다. AI가 만들어 돌려준 제목·질문·피드백도 서버의 길이·형식 검증 대상이다.

## MSA 호출 흐름

1. 사용자가 Auth 서비스에 로그인하고, 첫 실제 AI 면접 전에 OCTOMO 번호 인증을 마친다.
2. Interview 서비스는 인증 토큰의 `user_id`와 Auth 서비스가 확인한 불투명 `phone_key`를 받아 새 면접을 요청한다. 클라이언트가 보낸 `phone_key`는 신뢰하지 않는다.
3. Interview가 사용자별 진행 중 면접 5개 제한을 확인하고 세션 ID를 만든다. AI 면접이면 USER·PHONE 기준 하루 3회 한도를 같은 Interview DB 트랜잭션에서 예약한다. TEMPLATE 연습이면 AI 면접 횟수 예약을 만들지 않는다.
4. 이력서를 선택했다면 Interview가 세션 ID로 Resume에 사용 예약을 요청한다. Resume은 이력서 상태 확인과 예약 생성을 자기 DB에서 원자적으로 처리한다. 예약을 거절하면 세션을 FAILED로 전환하고 AI 면접 횟수 예약도 해제한다. 이력서가 없으면 이 단계를 건너뛴다.
5. `NEW`는 Interview가 Resume에서 승인된 경험 문맥을 받아 AI 서비스에 면접 설정과 함께 전달해 기본 질문 5개를 생성한다. `REUSE`는 본인 완료 AI 세션의 기본 질문을 복사한다. AI 두 제공사가 모두 불가하면 사용자가 선택한 TEMPLATE 연습에 사전 검수 질문 5개를 배정한다.
6. AI 면접의 기본 질문 준비에 성공했을 때만 하루 3회 횟수를 확정한다. AI 질문 생성 실패 시 세션을 FAILED로 만들고 횟수 예약과 이력서 사용 예약을 해제한다. TEMPLATE 질문 준비에는 하루 횟수를 차감하지 않는다.
7. 음성 답변은 AI 서비스의 STT 결과를 사용자가 수정·확인한 뒤 Interview에 저장한다. 텍스트 답변은 바로 Interview에 저장한다. AI 서비스의 피드백·꼬리질문 결과를 검증해 해당 turn에 연결한다.
8. 모든 답변이 끝나면 AI 서비스가 총평을 생성하고 Interview 서비스가 저장한다. 면접 완료·종료·실패 뒤 이력서 문맥을 쓰는 대기 작업이 없을 때 사용 예약을 해제한다.
9. 사용자가 내역에서 “이 질문을 커뮤니티에 물어보기”를 선택하면 Interview 서비스가 본인 질문인지 확인하고 작성 화면에 초안만 제공한다. 사용자가 질문·배경·본인 답변의 공개 범위를 직접 수정하고 게시를 확정하면 Community 서비스에 저장한다.

TEMPLATE 세션은 질문·답변을 완료해도 AI 피드백·총평 작업을 만들지 않는다. AI 질문 세션만 AI 장애 시 피드백·총평을 PENDING으로 두고 복구 후 재시도한다. 두 유형은 화면 문구와 API 상태값으로 구분한다.

AI 작업이 길어지면 요청 ID와 상태 조회 API를 사용한다. 질문 생성, 답변 제출과 질문별 피드백 요청은 사용자가 결과를 기다리는 흐름이므로 Interview → AI 서비스의 요청 ID 기반 호출로 처리한다. Kafka는 이 동작의 성공 여부나 면접 시작 한도 판단을 대신하지 않는다.

## PostgreSQL·Redis·Kafka 배치

| 구성 요소 | 책임 | 저장하지 않는 것 |
|---|---|---|
| 서비스별 PostgreSQL | Auth·Member·Resume·Interview·AI·Community의 소유 데이터, 트랜잭션과 최종 상태. Interview DB가 하루 3회·진행 중 5개를 확정 | 다른 서비스 테이블의 직접 쓰기·조인 |
| Redis | 휴대폰 인증 시도·재발송 간격, API 속도 제한, 짧은 TTL의 조회 캐시 | 이력서·답변 원문, 일일 면접 한도의 유일한 기준값 |
| Kafka | 면접 완료, 계정 탈퇴 등 서비스 간 후속 처리 이벤트 | 이력서·답변·전화번호 원문이 포함된 이벤트 본문 |

Redis 키에는 목적별 접두사와 TTL을 둔다. 캐시가 사라지거나 Redis가 일시적으로 중단되어도 PostgreSQL에 저장된 면접 기록과 사용 횟수가 바뀌지 않아야 한다. 인증 시도와 속도 제한은 서비스 정책에 맞게 장애 시 동작을 별도로 정한다.

Kafka 이벤트 예시는 `InterviewCompleted`와 `AccountDeletionRequested`다. 이벤트에는 `event_id`, `schema_version`, `occurred_at`, 불투명 식별자, 필요한 최소 상태만 넣는다. 사용자·세션 ID를 파티션 키로 사용해 같은 대상의 이벤트 순서를 유지한다. 소비자는 `event_id`로 중복 수신을 무시하고, 실패한 메시지는 재시도 후 격리해 운영자가 확인할 수 있게 한다. 이벤트 보관 기간과 접근 권한은 별도로 정한다.

### 서비스별 이벤트 발행함 — `event_outbox`

| 컬럼 | 타입 | 제약·설명 |
|---|---|---|
| id | BIGINT | PK, 이벤트 ID |
| aggregate_type, aggregate_id | VARCHAR(40), BIGINT | 이벤트 대상 유형·식별자 |
| event_type, schema_version | VARCHAR(80), SMALLINT | 소비자 계약과 스키마 버전 |
| payload_json | JSONB | 민감한 원문 없이 필요한 식별자·상태만 포함 |
| status | VARCHAR(20) | PENDING, PUBLISHED |
| created_at, published_at | TIMESTAMPTZ | 생성·발행 시각 |

각 서비스의 `event_outbox`는 해당 서비스 PostgreSQL에 둔다. 상태 변경과 outbox 기록을 같은 DB 트랜잭션에서 커밋하고, 별도 발행자가 Kafka로 보내면서 재시도한다. Kafka 발행은 중복될 수 있으므로 소비 서비스는 처리한 `event_id`를 자신의 DB에 기록하는 inbox 또는 동등한 중복 방지 장치를 둔다. outbox·inbox에는 이력서와 답변 원문을 넣지 않는다.

## 오류 복구와 계정 탈퇴

| 상황 | API 결과와 데이터 처리 | 화면 동작 |
|---|---|---|
| PDF 추출 실패 | 원본·추출 임시 데이터 정리, 기존 입력 보존 | 다른 PDF 업로드 또는 텍스트 직접 입력 |
| 휴대폰 인증 실패 | 만료·재시도 제한 상태 반환, 번호 원문을 일반 로그에 남기지 않음 | 번호 확인, 재시도, 인증 문자 재발송 |
| AI 기본 질문 생성 실패 | 세션을 FAILED로 마무리하고 USER·PHONE 한도 예약 해제. 멱등 키로 중복 시작 방지 | 설정·공고 입력을 유지하고 다시 시도 |
| 음성 전사 실패 | 서버 임시 음성 파일을 전사 응답 직후 삭제. 음성 원본을 보관하거나 같은 파일로 재시도하지 않음 | 재녹음 또는 텍스트 입력 전환 |

탈퇴는 Auth의 비밀번호 재확인 후 Member가 계정을 `DELETING` 상태로 바꾸고 같은 트랜잭션에서 `AccountDeletionRequested` outbox 이벤트를 기록한다. Gateway·Auth는 새 로그인과 쓰기를 차단한다. Resume은 이력서와 모든 버전을, Interview는 세션·질문·답변·피드백·총평·한도 기록을, AI는 해당 계정의 호출 메타데이터와 보관 중인 음성 임시 파일을 삭제한다. Community는 작성한 게시글·댓글의 내용과 작성자 연결을 삭제하고 필요한 자리만 빈 삭제 표시로 남긴다. 각 서비스는 삭제 요청 ID를 중복 처리하지 않고 완료 이벤트를 발행한다. Member는 서비스별 완료를 확인한 뒤 Auth에 인증 정보와 휴대폰 연결 키 삭제를 요청하고 계정 삭제를 완료한다. 발행·소비 실패는 재시도하고 미완료 요청은 운영 알림 대상으로 둔다. 첫 버전은 탈퇴 번호의 재가입을 허용하며 번호 키를 재가입 차단 목적으로 계속 보관하지 않는다. 법령상 별도 보존이 필요한 정보가 생기면 목적·기간을 고지하고 별도 보관 정책을 적용한다. 백업 삭제 반영 주기는 운영 정책에서 확정한다.

## 저장소 결정

PostgreSQL, Redis, Kafka를 초기 구성에 포함한다. 사용자·이력서 버전·세션·질문·피드백·커뮤니티 게시글의 관계와 한도 집계는 PostgreSQL에서 관리한다. 가변적인 피드백 항목은 `JSONB`로 다룬다. Redis는 TTL 기반 임시 상태·속도 제한·캐시에만 사용하며 하루 3회 한도의 최종 기준은 Interview DB다. Kafka는 서비스 간 비동기 후속 작업에 사용한다. 별도 문서형 DB나 검색 엔진은 초기 범위에 넣지 않고 커뮤니티 검색은 PostgreSQL에서 시작한다.

## 구현 전에 확정할 항목

- 음성 업로드 최대 크기·길이와 전사 시간 제한은 실제 STT 모델을 정한 뒤 테스트로 확정한다. 음성 원본은 전사 응답 직후 삭제한다.
- AI 제공사·모델과 한국어 품질·비용·개인정보 처리 조건.
- MSA 간 인증 방식, 시간 제한, 재시도·중복 요청 규칙.
- 공지 읽음 표시가 필요한지, 닉네임 변경 정책, 면접 기록 삭제 시 연결된 공개 게시글을 유지할지 결정한다.
