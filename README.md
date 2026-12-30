# VitaPet WAS (REST API)

동물병원 입점, 반려동물 예약, 진료 기록을 처리하는 모놀리스입니다.

## WEB 요청 경로

```text
브라우저 → NLB → Envoy Gateway ┬─ /api/** → WAS:8080 → RDS MySQL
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

> **개발 DB 일회성 초기화** — EKS와 AKS에서는 비활성화됩니다. 로컬 `update` 설정에서 `vitapet.appointments.hospital_id`에 구버전 외래키 `FKeeih4i61q7xq9esuqp1xi6flp`가 남아 있으면 [LegacySchemaReset](src/main/java/org/springframework/samples/petclinic/config/LegacySchemaReset.java)이 기존 매핑 테이블을 검사합니다. 한 행이라도 있으면 삭제 전에 기동을 중단합니다. 모두 비어 있으면 Hibernate가 해당 테이블을 삭제하고 최신 매핑으로 재생성합니다. 검사와 삭제 사이에는 잠금이 없으므로 다른 쓰기를 중단하고 WAS 한 대만 기동하세요. 초기화 후 외래키가 `fk_appointments_hospital`로 바뀌면 다음 기동부터 기본 `update`를 사용합니다. 이 임시 코드는 개발 DB 전환 완료 후 제거하세요.

신규 테이블은 `VitaPetNamingStrategy`로 외래키와 UNIQUE 이름을 지정하고 `VitaPetTableMapping`으로 컬럼 순서와 `DEFAULT CHARSET=utf8mb4`를 지정합니다. 기존 테이블의 문자셋은 자동 변환하지 않습니다. 기준 SQL의 컬럼 순서를 변경할 때는 이 매핑도 함께 확인하세요.

`spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true`로 테이블 생성 등 DDL 실행 오류가 Hibernate에 보고되면 기동을 중단합니다. 일부 UNIQUE 생성 오류는 Hibernate가 무시할 수 있어 `update` 모드에서는 기동 시 필수 단일 컬럼 UNIQUE 키 7개를 추가로 확인합니다. 기동에 실패하면 DB 쓰기 가능 여부와 DDL 권한, 중복 데이터 및 인덱스를 먼저 확인하세요. 이미 실행된 MySQL DDL은 일부 남아 있을 수 있습니다.

기존 DB는 적용 전에 백업하고 스키마 차이를 검토하세요. 자동 업데이트가 기존 제약조건이나 기본값의 모든 변경을 반영하지는 않습니다. 여러 Pod가 동시에 DDL을 실행하지 않도록 초기화는 한 인스턴스에서 진행하세요. [vitapet.sql](src/main/resources/db/mysql/vitapet.sql)이나 별도 마이그레이션으로 스키마를 관리하는 환경에서는 `SPRING_JPA_HIBERNATE_DDL_AUTO=validate`로 시작 시 매핑만 검증할 수 있습니다.

운영 SQL이나 다른 도구로 계정 상태·역할·병원 소속을 직접 바꾸는 경우 같은 UPDATE에서 `session_version = session_version + 1`을 함께 적용하세요. 버전을 올리지 않고 변경 후 원래 값으로 복원하면 WAS는 그 사이의 변경을 감지할 수 없습니다.

### 프로필별 연결 설정

- **로컬**에서는 기본 프로필 `mysql`을 사용합니다. 로컬 데이터베이스 이름이 `vitapet`이면 `SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/vitapet`을 지정하세요.
- **EKS**에서는 `SPRING_PROFILES_ACTIVE=mysql,eks` 또는 `eks`를 지정합니다. `mysql` 단독으로는 클라우드 DB 설정이 적용되지 않습니다.
- **AKS**에서는 `SPRING_PROFILES_ACTIVE=aks`를 지정합니다. 복원 후 스키마 검증만 수행합니다.
- 두 클라우드의 접속 정보와 Secret 주입 방식은 아래 공통 설정을 따릅니다.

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

### EKS 및 AKS의 MySQL 직접 연결

두 환경 모두 MySQL 8.4의 `vitapet` 데이터베이스에 `vitapet` 계정과 비밀번호로 직접 연결합니다. External Secrets Operator(ESO)가 클라우드 인증과 원본 Secret 조회를 담당합니다. WAS는 Kubernetes Secret 볼륨의 JSON 파일만 읽습니다.

| 배포 설정 | EKS | AKS |
|---|---|---|
| 원본 | AWS Secrets Manager의 RDS 관리형 Secret | Azure Key Vault의 DB Secret |
| `SPRING_PROFILES_ACTIVE` | `mysql,eks` 또는 `eks` | `aks` |
| `DB_HOST` | 서울 리전 RDS 인스턴스 주소 | Azure MySQL Flexible Server FQDN |
| `DB_PORT` | `3306` | `3306` |
| `DB_CREDENTIALS_FILE` | `/etc/secrets/db/credentials.json` | `/etc/secrets/db/credentials.json` |
| `DB_POOL_MAX_SIZE` | 기본 5 | 기본 5 |
| Hibernate DDL | `update` | `validate` |

- EKS의 기존 Terraform 출력 `rds_address`는 `kdt6-aws3-final-prod-rds.c7mc024oe68s.ap-northeast-2.rds.amazonaws.com`입니다. 인스턴스 재생성 시 최신 주소를 사용하세요. AKS에는 해당 환경의 `*.mysql.database.azure.com` 주소를 지정합니다.
- JDBC URL은 `jdbc:mysql://<DB_HOST>:3306/vitapet`입니다. Secret에 포함된 host, port, dbname 등은 무시합니다. Helm에서 기존 프록시 주소, 인증 플러그인, `DB_USERNAME`, `DB_PASSWORD` 및 `SPRING_DATASOURCE_*` 덮어쓰기를 제거합니다. 파일과 사용자명·비밀번호 환경변수를 함께 주입하면 기동이 중단됩니다.
- 두 환경에서 DB 사설 DNS 조회와 TCP 3306 접근을 허용합니다. Connector/J의 `sslMode=VERIFY_IDENTITY`로 CA와 호스트명을 검증합니다. Dockerfile은 [서울 리전 RDS CA 번들](https://truststore.pki.rds.amazonaws.com/ap-northeast-2/ap-northeast-2-bundle.pem)의 공개 루트 3개를 기존 JVM cacerts에 추가합니다. 번들 갱신 시 `certs/ap-northeast-2-bundle.pem`과 Dockerfile의 개수 검사를 확인하고 재빌드하세요. 별도 trustStore를 사용하는 경우 Azure MySQL과 Redis의 신뢰 루트도 유지하세요.
- EKS는 CRUD 권한과 스키마 변경에 필요한 CREATE, ALTER, INDEX, REFERENCES 권한을 확인합니다. DDL 변경은 백업 후 첫 Pod에서 확인하고 확장하세요. AKS는 복원된 DB를 검증하며 자동 초기화를 금지합니다. 개발용 강제 초기화는 양쪽에서 실행되지 않습니다. 관리형 관리자 계정을 WAS와 공유하는 경우 DB 접근 경로와 Secret 조회 권한을 제한하세요.

#### aws-3-deploy 설정

각 클러스터에서 기존 SecretStore와 원본 DB Secret을 연결합니다. 아래는 원본 값 자체가 JSON 문자열인 경우의 [ExternalSecret](https://external-secrets.io/latest/api/externalsecret/) 예시입니다. 실제 리소스 이름과 API 버전은 설치된 ESO에 맞추세요. 원본 JSON에서 `username`과 `password`는 각각 문자열이어야 합니다. 계정이 `vitapet`과 다르거나 비밀번호가 비어 있으면 연결을 거부합니다.

```json
{"username":"vitapet","password":"<Secret에서 동기화된 비밀번호>"}
```

```yaml
apiVersion: external-secrets.io/v1
kind: ExternalSecret
metadata:
  name: vitapet-db
spec:
  refreshPolicy: Periodic
  refreshInterval: 1m
  secretStoreRef:
    name: <환경별-store>
    kind: ClusterSecretStore
  target:
    name: vitapet-db
  data:
    - secretKey: credentials.json
      remoteRef:
        key: <환경별-원본-Secret-이름>
```

WAS와 같은 네임스페이스에 생성한 Secret에서 `credentials.json` 키 하나를 투영합니다. 다음은 Deployment의 `spec.template.spec`에 병합할 예시입니다. [Kubernetes Secret 볼륨](https://kubernetes.io/docs/concepts/configuration/secret/#using-secrets-as-files-from-a-pod)의 자동 갱신을 위해 디렉터리를 통째로 마운트하고 `subPath` 및 immutable Secret은 사용하지 않습니다.

```yaml
securityContext:
  fsGroup: 10001
containers:
  - name: was
    env:
      - name: SPRING_PROFILES_ACTIVE
        value: "mysql,eks"  # Azure에서는 aks
      - name: DB_HOST
        value: "<환경별-DB-FQDN>"
      - name: DB_PORT
        value: "3306"
      - name: DB_CREDENTIALS_FILE
        value: /etc/secrets/db/credentials.json
      - name: DB_POOL_MAX_SIZE
        value: "5"
    volumeMounts:
      - name: db-credentials
        mountPath: /etc/secrets/db
        readOnly: true
volumes:
  - name: db-credentials
    secret:
      secretName: vitapet-db
      defaultMode: 0440
      items:
        - key: credentials.json
          path: credentials.json
```

#### 회전과 일시적 인증 실패

- RDS 관리형 비밀번호의 프로젝트 회전 주기는 90일입니다. ESO의 동기화 간격은 별도로 설정합니다. 위 1분은 예시이며 kubelet의 볼륨 전파 지연도 있습니다. Azure는 해당 DB와 Key Vault 값이 일치해야 합니다. 두 클라우드 간 비밀번호 복제는 WAS가 수행하지 않습니다.
- HikariCP는 새 물리 연결마다 현재 경로를 다시 열어 한 번에 한 버전의 JSON을 읽습니다. 기존 연결은 강제 종료하지 않습니다. 기본 최소 유휴 연결은 1개, 최대 수명은 5분, keepalive는 60초입니다. 롤링 배포 중 최대 Pod 수와 Pod당 최대 연결 수의 곱에 운영 여유분을 더해 DB 한도 안에서 조정하세요.
- DB 변경 후 파일 반영 전에는 신규 인증이 실패할 수 있습니다. 풀이 연결 생성을 재시도하며, 5초 안에 사용할 연결이 없으면 요청은 실패할 수 있습니다. 새 파일이 반영되면 다음 연결 시도부터 재기동 없이 복구됩니다. 이미 실패한 쓰기 요청은 자동 재실행하지 않습니다.
- 최초 기동 시 파일 누락, 잘못된 JSON 또는 DB 인증 실패는 배포를 막을 수 있습니다. 배포 전 ESO Ready 상태와 파일 읽기 권한을 확인하세요. 회전 시 ESO 동기화 시각, Pod별 파일 갱신, 실제 신규 DB 연결 및 readiness를 점검하세요. 기존 풀 연결만으로 readiness가 통과할 수 있습니다. 점검 중 Secret 원문과 비밀번호를 출력하지 마세요.

### Azure DR 전환 (AKS)

1. AWS 쓰기를 중단하고 Azure MySQL에 `vitapet`을 복원합니다. `VITAPET_ENCRYPTION_KEY`와 `VITAPET_PHONE_KEY`는 AWS와 같은 값을 유지합니다.
2. `SPRING_DATA_REDIS_HOST`, `SPRING_DATA_REDIS_PORT`, `SPRING_DATA_REDIS_PASSWORD`, `SPRING_DATA_REDIS_SSL_ENABLED`(기본 true), `VITAPET_SESSION_NAMESPACE`를 지정합니다. 전환마다 새 네임스페이스를 정해 모든 복제본에 동일하게 적용하고 Redis의 `notify-keyspace-events Egx`를 확인합니다.
3. AKS에서는 `ddl-auto=validate`, `spring.sql.init.mode=never`를 유지합니다. 개발 DB 초기화를 제외하고 필수 UNIQUE 키 7개를 검증합니다. `MANAGEMENT_ENDPOINT_HEALTH_GROUP_READINESS_INCLUDE`는 생략하거나 `readinessState,db,redis`를 모두 포함하세요.
4. `/actuator/health/readiness`, 기존 암호문 조회, 전화번호 검색, 재로그인, 예약 쓰기 및 신규 DB 연결을 확인한 후 트래픽을 전환합니다.
5. AWS 복귀 시 Azure 쓰기를 먼저 중단합니다. 최신 데이터를 AWS에 복원하고 정합성과 복호화를 확인한 후 새 세션 네임스페이스로 AWS 서비스를 재개합니다. 전환과 복귀 시 재로그인이 필요합니다.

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

### EKS 및 AKS 로그 수집

`mysql,eks`와 `aks` 모두 기본 출력은 한 줄에 한 건의 JSON stdout입니다. Fluent Bit은 기존대로 컨테이너 stdout을 수집합니다. 두 환경에서는 Spring 배너를 끕니다. `local` 프로필은 개발용 텍스트 로그를 유지합니다.

| 환경변수 | 기본값 | 동작 |
|---|---|---|
| `LOGS_ENABLED` | `false` | `true`일 때만 stdout과 함께 파일에도 기록합니다. |
| `LOG_DIR` | `/logs` | 파일 기록을 켰을 때만 사용합니다. 파일명은 `app.log`입니다. |
| `LOG_LEVEL` | `INFO` | 기본 로그 레벨입니다. |
| `APP_ENV`, `POD_NAME` | `local`, `unknown` | JSON의 `env`, `pod` 필드에 사용합니다. |

- 현재 Helm의 `logs.enabled=false`에서는 `LOGS_ENABLED`를 생략하거나 문자열 `"false"`로 설정하세요. EFS와 `/logs` 마운트가 필요 없습니다. Helm 값은 WAS가 직접 읽지 않습니다.
- 파일 보관이 필요하면 `LOGS_ENABLED=true`와 함께 UID 10001이 쓸 수 있는 Pod별 디렉터리를 준비하세요. 파일은 일별 또는 50MB마다 회전하고 최대 7일, 합계 1GB까지 보관합니다. 같은 이벤트를 중복 수집하지 않도록 Fluent Bit의 수집 대상은 stdout으로 유지하세요.
- 요청 처리 중 남기는 로그에는 MDC의 `traceId`, `requestId`가 포함됩니다. 요청 헤더 `X-Trace-Id`가 비어 있으면 새 값을 생성하고 응답의 `X-Trace-Id`와 `X-Request-Id`에 식별자를 반환합니다.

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
