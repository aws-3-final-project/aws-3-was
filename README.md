# VitaPet WAS (REST API)

동물병원 입점, 반려동물 예약, 진료 기록을 처리하는 모놀리스입니다.

## 구성에서의 역할

```text
브라우저 ──▶ 외부 ALB ──▶ WEB (Apache 2.4 + React 빌드 결과)
                               │  /api/* 만 전달 (mod_proxy_http)
                               ▼
                           내부 ALB ──▶ WAS (이 애플리케이션, 포트 8080) ──▶ DB (RDS for MySQL)
```

- 화면은 WEB(React)이 담당하고, 이 애플리케이션은 `/api/**` 요청만 처리합니다.
- 내부 ALB 헬스 체크 경로는 `/actuator/health`입니다.

### WEB-WAS 연동 설정

연결을 재사용하는 쪽(앞단)이 먼저 끊도록 유휴 시간을 계단식으로 맞춥니다. 어긋나면 이미 닫힌 연결로 요청을 보내 간헐적으로 502가 납니다.

| 구간 | 설정 | 값 |
| --- | --- | --- |
| Apache → 내부 ALB | `ProxyPass /api http://<내부 ALB DNS>/api ttl=50` + `ProxyPassReverse` | 50초 |
| 내부 ALB | 유휴 타임아웃 (기본값) | 60초 |
| 내부 ALB → WAS | `server.tomcat.keep-alive-timeout` (`application.properties`) | 65초 |

| 항목 | 값 |
| --- | --- |
| 대상 그룹 | HTTP 8080, 헬스 체크 `/actuator/health` (성공 코드 200) |
| 등록 취소 지연 | 30~60초 권장 |
| WAS 종료 | `server.shutdown=graceful`, 처리 중인 요청을 최대 20초 기다린 뒤 종료 (등록 취소 지연보다 짧게) |

## 개발 범위와 인증 경계

Java 21, Spring Boot 4.1.1, Hibernate, MySQL 8.4를 사용하는 단일 Gradle 프로젝트입니다.
6개 Router가 15개 Facade에 요청을 전달합니다. 업무 트랜잭션과 여러 Service의 조합은 Facade에서 수행합니다.
10개 Service가 각각 하나의 JPA Repository를 사용합니다. `vet_specialties`는 Vet의 조인 테이블입니다.

**Redis 세션은 아직 연결하지 않았습니다.** 기본 실행 시 보호 경로는 401을 반환합니다.
테스트에서는 `src/test`의 CurrentUserProvider만 사용합니다. 헤더나 요청 본문으로 사용자를 지정할 수 없습니다.
나중에 CurrentUserProvider 구현체를 Bean으로 등록해 세션에서 사용자 ID, 역할, 병원 ID를 가져옵니다.
세션 생성·만료·로그아웃, 계정 변경 시 기존 세션 무효화, 쿠키와 CSRF 정책, 최초 관리자 발급은 배포 전 별도 작업입니다.
비밀번호 검증 성공만으로 접근 권한이 생기지 않습니다. JWT와 갱신 토큰은 사용하지 않습니다.

## API

경로 앞에 `/api`를 붙입니다. 생성 응답은 201과 `{"id":...}`, 본문 없는 성공은 204입니다.
역할 불일치는 403, 소유 범위 밖 단건 조회·수정은 404, 상태나 예약 충돌은 409입니다.
기존 /owners, /appointments, /vets, /hospitals, /pettypes, visits 경로와 일괄 삭제 기능은 제거했습니다.
기존 WEB도 경로와 DTO 변경이 필요합니다. 브라우저 오류 수집은 `POST /api/client-errors`를 유지합니다.

| 경로 | 기능 |
|---|---|
| /auth | POST /signup, POST /verify-credentials (비밀번호·활성 상태 확인만 수행) |
| /public | GET /hospitals?name=, GET /hospitals/{hospitalId}/vets?name=, GET /specialties, POST /applications |
| /admin | GET /applications, POST /applications/{id}/approve 또는 /reject, GET /accounts?after=0 (최대 100명), PATCH /accounts/{id}/status, GET /dashboard |
| /admin | GET·POST /types, PUT /types/{id}, GET·POST /specialties, PUT /specialties/{id} |
| /hospital | PUT /profile, GET·POST /vets, PUT /vets/{id}, PATCH /vets/{id}/status (활성·정지) |
| /hospital | GET /appointments, POST /appointments/{id}/approve, PATCH /appointments/{id}/schedule |
| /customer | GET /types, GET·POST /pets, PUT /pets/{id}, GET /pets/{petId}/records |
| /customer | GET·POST /appointments, POST /appointments/{id}/cancel |
| /vet | GET /appointments, POST /appointments/{id}/records |

[요청 DTO](src/main/java/org/springframework/samples/petclinic/dto/Requests.java)와
[통합 테스트 예시](src/test/java/org/springframework/samples/petclinic/ApiJourneyTest.java)를 참고하세요.
가입 시 credentials(loginId, password), name, phone을 보내면 CUSTOMER가 생성됩니다.
입점 승인 시 운영자용 credentials를 전달합니다. 병원과 운영자 계정은 한 트랜잭션에서 생성됩니다.

예약 시각은 서버 현지 시각(컨테이너는 Asia/Seoul)으로 미래 정각 또는 30분만 허용합니다.
동일 시각에 수의사 또는 반려동물이 중복되면 거부하며 취소된 예약은 제외합니다.
예약은 REQUESTED → APPROVED → COMPLETED 순서입니다. 실제로 시간을 변경한 경우에만 REQUESTED로 돌아가며
고객은 요청·승인 상태에서 취소할 수 있습니다. 승인된 예약의 담당 수의사만 기록을 한 번 작성할 수 있습니다.

## 테스트와 빌드

Java 21과 Docker가 필요합니다. Testcontainers가 격리된 MySQL 8.4에 [DDL](src/main/resources/db/mysql/vitapet.sql)을 적용합니다.
개발 DB나 운영 DB 연결 정보는 필요하지 않습니다.

```bash
./gradlew clean test bootJar
```

## MySQL로 실행

빈 MySQL 8.4 스키마에 위 DDL을 먼저 적용하세요. 기존 PetClinic DB를 변환하는 스크립트가 아닙니다.
기존 데이터는 별도 이관해야 하며 Hibernate는 시작할 때 매핑만 검증합니다.
기본 프로필은 mysql이고 EKS에서는 mysql,eks 조합으로 RDS Proxy IAM 연결을 유지합니다.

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

1. `dev`/`main` 대상 PR: 이미지 빌드 → Trivy 검사(CRITICAL 취약점이 있으면 실패)만 하고 push하지 않습니다.
2. `main`에 push(머지): 같은 검사를 통과하면 GitHub OIDC로 받은 push Role로 ECR에 `<커밋 short SHA>` 태그로 push합니다. 같은 태그가 이미 있으면 push를 건너뜁니다.
3. CI가 `aws-3-deploy`의 `apps/was/values-eks.yaml`의 `image.repository`·`image.tag`를 새 값으로 커밋합니다.
4. ArgoCD가 배포 저장소 변경을 감지해 EKS에 rolling update합니다.

## 원본 프로젝트

이 프로젝트는 [spring-projects/spring-petclinic](https://github.com/spring-projects/spring-petclinic)(Apache License 2.0)에서 출발했습니다. 원본의 설계 설명은 [발표 자료](https://speakerdeck.com/michaelisvy/spring-petclinic-sample-application)를 참고하세요.

## License

The Spring PetClinic sample application is released under version 2.0 of the [Apache License](https://www.apache.org/licenses/LICENSE-2.0).
