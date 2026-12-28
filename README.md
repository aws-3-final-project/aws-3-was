# VitaPet WAS (REST API)

동물병원 입점, 반려동물 예약, 진료 기록을 처리하는 모놀리스입니다.

## WEB 요청 경로

```text
브라우저 → NLB → Envoy Gateway ┬─ /api/** → WAS:8080 → RDS Proxy → MySQL
                              └─ /       → WEB:8080 (Nginx + React)
```

Envoy가 경로를 그대로 전달합니다. 브라우저는 같은 출처에서 상대 경로 `/api/...`로 요청합니다.
WAS의 내부 상태 확인 경로는 `/actuator/health`, Prometheus 지표 경로는 `/actuator/prometheus`입니다. 둘 다 클러스터 안에서만 쓰며 Envoy는 WAS로 `/api/**`만 보냅니다. Java 21, Spring Boot 4.1.1, Hibernate, MySQL 8.4를 사용합니다.
하나의 JAR 안에서 Router가 Facade를 호출하고, Facade가 여러 Service의 업무와 트랜잭션을 조합합니다.

## WEB 인증 연동

**Spring Session Data Redis로 로그인 상태와 CSRF 토큰을 공유합니다.** 모든 Pod가 같은 Redis primary와 네임스페이스를 사용하면 로그인한 Pod가 종료되어도 다른 Pod에서 인증할 수 있습니다. JWT와 MySQL 세션 테이블은 사용하지 않습니다.
기존 로컬 세션과 버전 정보가 없는 Redis 세션은 사용할 수 없으므로 전환 시 한 번 다시 로그인해야 합니다.

| 항목 | 정책 |
|---|---|
| 세션 쿠키 | `VITAPET_SESSION`, Path=/api, HttpOnly, Secure, SameSite=Lax, 비활동 30분 후 만료 |
| 로컬 HTTP 개발 | 로컬에서만 `VITAPET_COOKIE_SECURE=false` 설정. 프론트 개발 서버에서 /api 프록시 사용 |
| CSRF | `GET /api/auth/csrf` 응답의 `headerName`과 `token`을 사용. 가입·로그인·입점 신청 등 모든 POST·PUT·PATCH·DELETE에 `X-CSRF-TOKEN` 헤더 필요. URL·폼의 `_csrf`만 보내면 403 |
| 사용자 | 로그인과 /me는 `{userId, role, hospitalId}`를 반환. ADMIN·CUSTOMER의 hospitalId는 null |
| 세션 갱신 | 활성 계정의 로그인 시각 갱신이 커밋된 뒤 세션 교체. 다음 변경 요청 전 CSRF 토큰을 새로 조회. 로그아웃 후 이전 쿠키와 토큰 폐기 |
| 오류 처리 | 미인증·잘못된 자격 증명 401. CSRF 오류·역할 불일치 403. Redis 연결 실패·시간 초과 503. 세션 만료가 의심되면 /me로 확인. 변경 요청은 자동 재전송하지 않음 |

### 브라우저 예제

```js
async function change(path, method, data) {
  const csrf = await fetch('/api/auth/csrf', { credentials: 'same-origin', cache: 'no-store' });
  if (!csrf.ok) throw new Error('CSRF 발급 실패');
  const { headerName, token } = await csrf.json();
  return fetch('/api' + path, {
    method, credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [headerName]: token },
    body: JSON.stringify(data)
  });
}
const login = await change('/auth/login', 'POST', { loginId, password });
if (!login.ok) throw new Error('로그인 실패');
const user = await login.json();
const me = await fetch('/api/auth/me', { credentials: 'same-origin' });
// 로그아웃할 때 await change('/auth/logout', 'POST') 호출. 성공 시 204.
```

보호 요청마다 계정 상태·역할·병원 소속·세션 버전을 MySQL과 대조합니다. 정지·탈퇴 또는 소속·역할 불일치가 확인되면 세션을 무효화합니다.
`/verify-credentials`는 기존 비밀번호 검증 전용입니다. 로그인에는 `/login`을 사용하세요.

### 세션 만료와 로그아웃

- `POST /api/auth/logout`은 현재 쿠키를 공유하는 브라우저 탭만, `POST /api/auth/logout-all`은 로그인한 본인의 모든 브라우저를 로그아웃합니다. 두 요청 모두 CSRF 헤더가 필요하고 성공 시 204입니다. 전체 로그아웃은 사용자 ID를 입력받지 않습니다.
- 사용자 ID의 문자열을 Spring Session 인덱스에 등록합니다. 관리자와 병원 운영자가 계정 상태를 실제로 변경할 때만 MySQL 트랜잭션 안에서 `users.session_version`을 증가시킵니다. 같은 상태를 다시 저장해도 로그인은 유지됩니다.
- 커밋 후 변경 전 버전까지의 세션을 정리합니다. 정지와 해제 시 Redis 삭제가 모두 실패해도 이전 버전으로는 인증할 수 없습니다. 이전 쿠키로 접근해도 재로그인한 새 버전이나 변경된 권한의 세션은 유지됩니다. Redis 연결 실패·시간 초과 시 폐기만 한 번 재시도합니다. 503이어도 DB 변경은 이미 커밋됐을 수 있으므로 상태를 먼저 조회하세요.
- 세션별 비활동 제한은 30분이고 별도 절대 만료는 없습니다. 세션 속성에는 `CurrentUser(userId, role, hospitalId)`, 로그인 시점의 세션 버전, 인덱스용 사용자 ID, CSRF 토큰만 기록합니다. JDK 역직렬화는 허용한 타입으로 제한합니다. 배포 시 호환성이 깨지면 모든 Pod를 새 네임스페이스로 전환해 재로그인을 유도합니다.

### Redis 키 확인

Spring Session 4.1.1의 `RedisIndexedSessionRepository`가 아래 키를 관리합니다. 애플리케이션은 별도 사용자 Set을 만들지 않으며 세션 조회와 삭제에 저장소 API를 사용합니다.

| 키 | 용도 |
|---|---|
| `<ns>:sessions:<sid>` | 세션 Hash. 비활동 30분 설정에서 초기 TTL 약 2,100초. 정리용 5분 동안 인증은 거부 |
| `<ns>:index:org.springframework.session.FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME:<userId>` | 사용자별 세션 ID Set. 로그인 전 CSRF 세션은 제외 |
| `<ns>:sessions:expires:<sid>` | 세션별 만료 감지 키. 초기 TTL 약 1,800초 |
| `<ns>:expirations:<minuteEpochMs>` | 분 단위 만료 후보 관리 |

[세션 통합 테스트](src/test/java/org/springframework/samples/petclinic/SessionHttpTest.java)에서 실제 HTTP 요청과 Redis를 사용해 인스턴스 교체, 쿠키 분리, 인덱스 정리, 시간 초과와 복구를 검증합니다.

## 화면용 조회와 권한

- `GET /api/public/hospitals/{id}`와 병원 운영자의 `GET /api/hospital/profile`은 `{id,name,address,phone}`을 반환합니다.
- `GET /api/public/hospitals?name=서울&specialtyId=1`은 두 조건을 함께 적용합니다. 과목은 해당 과목에 연결된 활성 수의사가 있는 병원으로 제한합니다. 조건은 각각 생략 가능합니다.
- 고객은 `GET /api/customer/profile`과 `PUT /api/customer/profile`로 본인의 `{name,phone}`만 조회·수정합니다. 로그인 ID·권한·소속은 변경할 수 없습니다.
- 예약과 진료기록 응답에 `hospitalId`, `hospitalName`, `vetId`, `vetName`을 제공합니다. 이름은 현재 등록된 값입니다. 병원 운영자에게는 예약과 연결된 동물 정보만 제공하고 진단·처방 열람은 허용하지 않습니다.
- `GET /api/customer/appointments/available-slots?hospitalId=1&vetId=2&petId=3&date=2030-05-10`은 고객 소유 동물과 해당 병원 소속 활성 수의사를 확인한 뒤 `["2030-05-10T09:00:00", ...]` 형식으로 반환합니다. 모든 병원에 매일 같은 운영 시간을 적용하며, 09:00부터 17:30까지 30분 간격으로 현재 시각 이후의 빈 시간만 반환합니다(기본 최대 18개). 취소 건을 제외하고 수의사 또는 동물의 예약이 있는 시간은 빠집니다. 조회와 예약 사이에 선점되면 409가 발생하므로 다시 조회합니다.

## API

경로 앞에 `/api`를 붙입니다. 생성 응답은 201과 `{"id":...}`, 본문 없는 성공은 204입니다.
역할 불일치는 403, 소유 범위 밖 단건 조회·수정은 404, 상태나 예약 충돌은 409입니다.
기존 /owners, /appointments, /vets, /hospitals, /pettypes, visits 경로와 일괄 삭제 기능은 제거했습니다.
기존 WEB도 경로와 DTO 변경이 필요합니다. 브라우저 오류 보고는 로그인한 사용자만 `POST /api/client-errors`로 전송합니다.

- 비로그인 상태에서는 오류 보고를 위한 `GET /api/auth/csrf`와 오류 전송을 모두 생략합니다. 회원가입·로그인·병원 입점 신청에 필요한 CSRF 발급은 유지합니다.
- 세션이 없는 오류 보고는 새 세션을 만들지 않고 401로 거부합니다. 로그인 전 발급된 CSRF 토큰만 제시해도 401입니다.
- 로그인 후에는 현재 세션의 CSRF 헤더가 필요합니다. 유효한 보고는 204, CSRF 검증 실패는 403입니다. 오류 보고 실패를 다시 오류로 전송하지 않습니다.

| 경로 | 기능 |
|---|---|
| /auth | GET /csrf, POST /login, POST /logout, POST /logout-all, GET /me, POST /signup, POST /verify-credentials (비밀번호·활성 상태 확인만 수행) |
| /public | GET /hospitals?name=&specialtyId=, GET /hospitals/{id}, GET /hospitals/{hospitalId}/vets?name=, GET /specialties, POST /applications |
| /admin | GET /applications, POST /applications/{id}/approve 또는 /reject, GET /accounts?after=0 (최대 100명), PATCH /accounts/{id}/status, GET /dashboard |
| /admin | GET·POST /types, PUT /types/{id}, GET·POST /specialties, PUT /specialties/{id} |
| /hospital | GET·PUT /profile, GET·POST /vets, PUT /vets/{id}, PATCH /vets/{id}/status (활성·정지) |
| /hospital | GET /appointments, POST /appointments/{id}/approve, PATCH /appointments/{id}/schedule |
| /customer | GET·PUT /profile, GET /types, GET·POST /pets, PUT /pets/{id}, GET /pets/{petId}/records |
| /customer | GET /appointments/available-slots, GET·POST /appointments, POST /appointments/{id}/cancel |
| /vet | GET /appointments, POST /appointments/{id}/records |

[요청 DTO](src/main/java/org/springframework/samples/petclinic/dto/Requests.java)와
[통합 테스트 예시](src/test/java/org/springframework/samples/petclinic/ApiJourneyTest.java)를 참고하세요.
가입 시 credentials(loginId, password), name, phone을 보내면 CUSTOMER가 생성됩니다.
입점 승인 시 운영자용 credentials를 전달합니다. 병원과 운영자 계정은 한 트랜잭션에서 생성됩니다.

예약 조회·생성·시간 변경은 한국 시간(`Asia/Seoul`) 기준입니다. 기본 운영 시간은 매일 09:00~18:00이며 점심시간과 휴무일은 따로 두지 않습니다.
예약은 현재 시각 이후 정각 또는 30분에 시작해야 하며, 17:30이 마지막 시작 시각입니다. 운영 시간 밖의 생성·시간 변경은 400을 반환합니다.

모든 WAS Pod에 동일한 `VITAPET_OPEN_TIME`(기본 `09:00`)과 `VITAPET_CLOSE_TIME`(기본 `18:00`)을 설정해 공통 운영 시간을 변경할 수 있습니다.
두 값은 같은 날의 정각 또는 30분 단위여야 하며 시작 시각이 종료 시각보다 빨라야 합니다.


동일 시각에 수의사 또는 반려동물이 중복되면 거부하며 취소된 예약은 제외합니다.
예약은 REQUESTED → APPROVED → COMPLETED 순서입니다. 실제로 시간을 변경한 경우에만 REQUESTED로 돌아가며
고객은 요청·승인 상태에서 취소할 수 있습니다. 승인된 예약의 담당 수의사만 기록을 한 번 작성할 수 있습니다.

## 테스트와 빌드

Java 21과 Docker가 필요합니다. Testcontainers가 격리된 Redis 7.4와 MySQL 8.4를 기동합니다. 기본 통합 테스트는 빈 DB에서 Hibernate 자동 DDL로 시작합니다. `SqlSchemaTest`는 별도의 DB에 [vitapet.sql](src/main/resources/db/mysql/vitapet.sql)을 적용하고 `validate`로 동일한 스키마 검사를 실행합니다. `DdlParityTest`는 양쪽의 `SHOW CREATE TABLE` 결과를 비교합니다. 자동 생성 쪽은 DB 기본 문자셋을 `latin1`으로 지정해 테이블의 `utf8mb4` 설정이 DB 기본값에 의존하지 않는지 확인합니다. 비교에서 AUTO_INCREMENT의 다음 값만 제외합니다.

- `SchemaTest`와 `SqlSchemaTest`는 계정 역할·상태, 예약 상태, 입점 신청 상태의 MySQL ENUM 값과 선언 순서를 Java enum과 대조합니다.
- `DdlStartupTest`는 읽기 전용 DB와 필수 UNIQUE 키가 일반 인덱스로 대체된 DB에서 각각 기동이 중단되는지 검증합니다. 두 실패 시나리오의 기동 오류 로그는 테스트에서 의도한 동작입니다.
개발 DB나 운영 DB 연결 정보는 필요하지 않습니다. CI에서도 이미지 빌드 전에 별도 작업으로 `./gradlew clean test --no-daemon`을 실행합니다. 테스트가 실패하면 이미지 빌드와 배포 저장소 갱신도 중단됩니다.

```bash
./gradlew clean test bootJar
```

## Redis와 MySQL로 실행

로컬에서 WAS를 호스트 프로세스로 실행할 때는 다음과 같이 Redis를 띄웁니다.

```bash
docker run --rm -d --name vitapet-session -p 127.0.0.1:6379:6379 redis:7.4-alpine redis-server --notify-keyspace-events Egx
```

Redis는 단일 primary 구성을 기준으로 합니다. WAS는 Redis CONFIG 명령을 실행하지 않습니다. 직접 운영하는 Redis는 `redis.conf`에서, 관리형 Redis는 파라미터 그룹에서 `notify-keyspace-events`에 `Egx`를 포함하고 세션 키 및 이벤트 채널에 대한 접근을 WAS로 제한하세요. 키 만료·삭제 이벤트가 누락되면 사용자 인덱스에 오래된 ID가 남을 수 있습니다. 인증은 세션 본문과 만료 시각으로 판단합니다.

| 환경 변수 | 설정 |
|---|---|
| SPRING_DATA_REDIS_HOST, SPRING_DATA_REDIS_PORT | 로컬 기본 localhost, 6379. WAS도 컨테이너라면 같은 Docker 네트워크의 Redis 서비스 이름 사용 |
| SPRING_DATA_REDIS_SSL_ENABLED | 운영 환경에서는 `true`를 명시합니다. `mysql,eks`의 기본값은 `true`이며 환경 변수가 우선합니다. 로컬 평문 Redis는 `false`를 사용합니다. |
| SPRING_DATA_REDIS_USERNAME, SPRING_DATA_REDIS_PASSWORD | Redis ACL 인증 정보. Secret에서 주입 |
| VITAPET_SESSION_NAMESPACE | 개발 기본 `vitapet:dev:session`. 운영 예시 `vitapet:prod:session`. eks 프로필에서는 명시 |

EKS 배포 전에 모든 WAS Pod에 Redis 주소와 포트, TLS, 네임스페이스, 인증 정보를 주입하세요. mysql 프로필 단독 배포에도 운영 값이 필요합니다. 연결과 명령 시간 제한은 각각 2초입니다. Redis가 응답하지 않으면 로컬 세션으로 전환하지 않습니다.

### MySQL 초기화

기본값은 `spring.jpa.hibernate.ddl-auto=update`입니다. MySQL 8.4 데이터베이스와 접속 계정을 먼저 준비하세요. WAS가 시작할 때 Hibernate가 엔티티 매핑에 따라 누락된 테이블과 컬럼을 생성하고 필요한 스키마 변경을 시도합니다. DB 계정에 해당 DDL 권한이 필요합니다. 빈 DB에서는 SQL 파일을 미리 실행할 필요가 없습니다. 새 계정의 `users.session_version` 기본값은 0입니다.

> **개발 DB 일회성 초기화** — `update` 설정에서 `vitapet.appointments.hospital_id`에 구버전 외래키 `FKeeih4i61q7xq9esuqp1xi6flp`가 남아 있으면 [LegacySchemaReset](src/main/java/org/springframework/samples/petclinic/config/LegacySchemaReset.java)이 기존 매핑 테이블을 검사합니다. 한 행이라도 있으면 삭제 전에 기동을 중단합니다. 모두 비어 있으면 Hibernate가 해당 테이블을 삭제하고 최신 매핑으로 재생성합니다. 검사와 삭제 사이에는 잠금이 없으므로 다른 쓰기를 중단하고 WAS 한 대만 기동하세요. 초기화 후 외래키가 `fk_appointments_hospital`로 바뀌면 다음 기동부터 기본 `update`를 사용합니다. 이 임시 코드는 개발 DB 전환 완료 후 제거하세요.

신규 테이블은 `VitaPetNamingStrategy`로 외래키와 UNIQUE 이름을 지정하고 `VitaPetTableMapping`으로 컬럼 순서와 `DEFAULT CHARSET=utf8mb4`를 지정합니다. 기존 테이블의 문자셋은 자동 변환하지 않습니다. 기준 SQL의 컬럼 순서를 변경할 때는 이 매핑도 함께 확인하세요.

`spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true`로 테이블 생성 등 DDL 실행 오류가 Hibernate에 보고되면 기동을 중단합니다. 일부 UNIQUE 생성 오류는 Hibernate가 무시할 수 있어 `update` 모드에서는 기동 시 필수 단일 컬럼 UNIQUE 키 7개를 추가로 확인합니다. 기동에 실패하면 DB 쓰기 가능 여부와 DDL 권한, 중복 데이터 및 인덱스를 먼저 확인하세요. 이미 실행된 MySQL DDL은 일부 남아 있을 수 있습니다.

기존 DB는 적용 전에 백업하고 스키마 차이를 검토하세요. 자동 업데이트가 기존 제약조건이나 기본값의 모든 변경을 반영하지는 않습니다. 여러 Pod가 동시에 DDL을 실행하지 않도록 초기화는 한 인스턴스에서 진행하세요. [vitapet.sql](src/main/resources/db/mysql/vitapet.sql)이나 별도 마이그레이션으로 스키마를 관리하는 환경에서는 `SPRING_JPA_HIBERNATE_DDL_AUTO=validate`로 시작 시 매핑만 검증할 수 있습니다.

운영 SQL이나 다른 도구로 계정 상태·역할·병원 소속을 직접 바꾸는 경우 같은 UPDATE에서 `session_version = session_version + 1`을 함께 적용하세요. 버전을 올리지 않고 변경 후 원래 값으로 복원하면 WAS는 그 사이의 변경을 감지할 수 없습니다.

### 프로필별 연결 설정

- **로컬**에서는 기본 프로필 `mysql`을 사용합니다. 로컬 데이터베이스 이름이 `vitapet`이면 `SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/vitapet`을 지정하세요.
- **EKS에서 `mysql`만 활성화**하면 `application-eks.properties`를 읽지 않습니다. Helm에서 `SPRING_DATASOURCE_DRIVER_CLASS_NAME=software.amazon.jdbc.Driver`, RDS Proxy IAM 접속용 `SPRING_DATASOURCE_URL`, DB 계정과 Redis TLS 설정을 주입하세요.
- **EKS에서 `mysql,eks`를 활성화**하면 `DB_PROXY_ENDPOINT`와 `AWS_REGION`(기본 `ap-northeast-2`)으로 RDS Proxy의 `vitapet` DB에 연결합니다. `SPRING_DATASOURCE_URL`을 직접 주입하면 해당 URL이 우선합니다. `SPRING_DATA_REDIS_HOST`와 `VITAPET_SESSION_NAMESPACE`도 지정하세요.
- 두 배포 방식 모두 실제 IAM 인증 대상 계정을 `SPRING_DATASOURCE_USERNAME`에 지정하고, 데이터 암호화 키와 전화번호 검색 키는 모든 Pod에 같은 Secret으로 주입하세요.

| 환경 변수 | 용도 |
|---|---|
| SPRING_DATASOURCE_URL | 로컬 기본값 jdbc:mysql://localhost:3306/petclinic |
| SPRING_DATASOURCE_USERNAME | MySQL 계정, 기본 petclinic_app |
| SPRING_DATASOURCE_PASSWORD | 로컬 MySQL 비밀번호 |
| VITAPET_ENCRYPTION_KEY | AES-256-GCM용 Base64 인코딩한 32바이트 키 |
| VITAPET_PHONE_KEY | 전화번호 검색 HMAC-SHA-256용 별도의 Base64 인코딩한 32바이트 키 |

두 키는 각각 한 번씩 `openssl rand -base64 32`로 생성해 비밀 저장소에서 주입하세요.
모든 Pod와 재시작 간에 동일한 키 쌍을 유지해야 기존 데이터를 복호화하고 검색할 수 있습니다.
키가 없거나 같거나 길이가 다르면 기동하지 않습니다. 비밀번호는 Argon2id로 해싱합니다.

```bash
./gradlew bootRun
curl -i http://localhost:8080/actuator/health
```

## Docker 이미지로 실행 (ECR)

### 1. 레지스트리 로그인

이미지는 팀 AWS 계정의 ECR(비공개)에 있습니다. 팀 계정에서 ECR을 읽을 수 있는 권한이 필요하고, 로그인은 12시간 동안 유지됩니다.

```bash
aws login
aws ecr get-login-password --region ap-northeast-2 | docker login --username AWS --password-stdin 852138520988.dkr.ecr.ap-northeast-2.amazonaws.com
```

권한이 없으면 이 저장소에서 직접 빌드합니다: `docker build -t petclinic-was .`

### 2. 받기와 실행

```bash
docker pull --platform linux/amd64 852138520988.dkr.ecr.ap-northeast-2.amazonaws.com/aws-3-was:<태그>
```

위 환경 변수를 로컬 `.env`에 설정한 뒤 실행합니다. 비밀 값은 커밋하지 않습니다.

```bash
docker run -d --name petclinic-was --platform linux/amd64 -p 8080:8080 --env-file .env 852138520988.dkr.ecr.ap-northeast-2.amazonaws.com/aws-3-was:<태그>
```

### 3. 확인

```bash
docker ps --filter name=petclinic-was   # STATUS에 (healthy)가 보이면 정상
curl -i http://localhost:8080/actuator/health
docker logs -f petclinic-was
```

- 로그는 한 줄에 JSON 하나(`timestamp`, `level`, `service`, `env`, `traceId`, `requestId` 등)로 출력됩니다.
- 요청 헤더 `X-Trace-Id`를 보내면 그 값을, 없으면 새로 만든 값을 로그와 응답 헤더 `X-Trace-Id`·`X-Request-Id`에 남깁니다.

### 새 버전 올리기 (CI/CD)

이미지는 GitHub Actions(`.github/workflows/ci.yaml`)가 올립니다. 직접 push하지 않습니다.

1. `dev` 또는 `main` 대상 PR에서는 Gradle 테스트와 이미지 빌드·Trivy 검사를 동시에 수행합니다. 이미지는 푸시하지 않습니다. Markdown 파일만 변경한 PR과 push는 워크플로에서 제외합니다.
2. `main`에 푸시한 변경이 같은 검사를 통과하면 GHCR(`ghcr.io/aws-3-final-project/aws-3-was`)에 `<커밋 short SHA>` 태그로 push하고, 이 원본을 ECR과 ACR에 각각 복사합니다. 같은 태그가 GHCR에 이미 있으면 push를 건너뜁니다.
3. ECR 복사가 끝나면 CI가 `aws-3-deploy`의 `apps/was/values-eks.yaml`의 `image.repository`·`image.tag`를 새 값으로 커밋합니다.
4. ArgoCD가 배포 저장소 변경을 감지해 EKS에 rolling update합니다.

ECR과 ACR(`kdt6aws3finalprodacr.azurecr.io/aws-3-was:<태그>`) 복사는 서로 기다리지 않습니다. ECR이 멈춰도 ACR에는 새 이미지가 올라가고, ACR이 멈춰도 EKS 배포는 진행됩니다. 실패한 복사는 복구된 뒤 GitHub Actions의 **Re-run failed jobs**로 다시 실행합니다. 다시 빌드하지 않고 복사하므로 세 곳의 digest가 같습니다. 복사할 곳에 같은 태그가 이미 있으면 digest가 같을 때만 건너뛰고, 다르면 덮어쓰지 않고 실패합니다.

## 원본 프로젝트

이 프로젝트는 [spring-projects/spring-petclinic](https://github.com/spring-projects/spring-petclinic)(Apache License 2.0)에서 출발했습니다. 원본의 설계 설명은 [발표 자료](https://speakerdeck.com/michaelisvy/spring-petclinic-sample-application)를 참고하세요.

## License

The Spring PetClinic sample application is released under version 2.0 of the [Apache License](https://www.apache.org/licenses/LICENSE-2.0).
