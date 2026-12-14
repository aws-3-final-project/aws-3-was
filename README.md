# PetClinic WAS (REST API)

AWS 3-Tier(WEB · WAS · DB) 인프라 구축 프로젝트의 **WAS 계층** 애플리케이션입니다.
[spring-projects/spring-petclinic](https://github.com/spring-projects/spring-petclinic)을 기반으로, 화면(Thymeleaf)을 제거하고 **JSON REST API만 제공**하도록 바꿨습니다. 보호자·반려동물·진료 기록·수의사에 대한 업무 로직은 원본 PetClinic을 그대로 사용합니다.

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

## 기술 스택

| 항목 | 버전 |
| --- | --- |
| Java | 21 (Amazon Corretto 21) |
| Spring Boot | 4.1.1 |
| 웹 서버 | 내장 Tomcat 11 (실행 가능한 JAR) |
| 영속성 | Spring Data JPA (Hibernate) |
| DB | H2(기본, 개발용) / MySQL(`mysql` 프로파일) |
| 빌드 | Gradle Wrapper(`gradlew`, Gradle 8.14.2) |

## 패키지 구조

계층별로 나눴습니다. 요청은 `controller → service → repository` 순서로 흐릅니다.

```text
org.springframework.samples.petclinic
├── controller   REST 컨트롤러 (보호자·반려동물·병원·예약 4개, 요청·응답 변환만)
├── service      업무 로직과 DB 조회가 필요한 검증 (보호자·반려동물·병원·예약 4개)
├── repository   Spring Data JPA 리포지토리
├── entity       JPA 엔티티 = 테이블 하나에 클래스 하나 (Owner, Pet, PetType, Visit, Hospital, Vet, Specialty, Appointment)
├── dto          요청·응답 JSON (OwnerDto, PetDto, HospitalDto, AppointmentDto 안에 Request·Response 레코드, PageResponse)
└── exception    예외와 오류 응답 처리 (RFC 9457)
```

엔티티는 응답으로 바로 내보내지 않고 DTO로 바꿔서 보냅니다(지연 로딩 프록시·순환 참조 때문). 입력 검증은 DTO의 Bean Validation(`@NotBlank`, `@Pattern` 등)이 하고, DB를 봐야 하는 검증(없는 ID, 예약 시간 중복)만 서비스가 합니다. 보호자나 반려동물을 지울 때는 진료 예약을 먼저 지우고, 이어서 JPA cascade가 진료 기록 → 반려동물 → 보호자 순서로 지웁니다.

## API

전체 명세는 [docs/api.md](docs/api.md)에 있습니다.

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/api/owners?name=&page=&size=` | 보호자 검색 (이름으로 시작) |
| GET · POST · PUT · DELETE | `/api/owners`, `/api/owners/{ownerId}` | 보호자 상세·등록·수정·삭제 |
| GET · POST · PUT · DELETE | `/api/owners/{ownerId}/pets`, `/api/owners/{ownerId}/pets/{petId}` | 반려동물 상세·등록·수정·삭제 |
| GET · POST · PUT · DELETE | `/api/owners/{ownerId}/pets/{petId}/visits`, `…/visits/{visitId}` | 진료 기록 목록·등록·수정·삭제 |
| GET | `/api/hospitals`, `/api/hospitals/{hospitalId}`, `/api/hospitals/{hospitalId}/vets` | 병원 목록·상세·소속 수의사 |
| GET | `/api/vets?page=&size=` | 수의사 목록 (병원 포함, 페이지 단위) |
| GET · POST · PUT · PATCH · DELETE | `/api/appointments`, `/api/appointments/{appointmentId}`, `…/status` | 진료 예약 목록·상세·등록·변경·상태 변경·삭제 |
| GET | `/api/pettypes` | 동물 종류 목록 |
| GET | `/actuator/health` | 헬스 체크 |

오류는 RFC 9457 Problem Details 형식으로 응답하고, 검증 오류 메시지는 요청의 `Accept-Language`(예: `ko`)를 따릅니다.

## 로컬에서 실행

JDK 21이 필요합니다.

```bash
./gradlew bootRun
```

<http://localhost:8080/api/owners> 또는 <http://localhost:8080/actuator/health>로 확인합니다. 기본 DB는 H2(메모리)입니다. 테이블은 따로 SQL 파일 없이 **Hibernate가 엔티티 클래스를 보고 기동할 때 만들고**(`ddl-auto=create-drop`), 그 뒤에 `src/main/resources/db/h2/data.sql`이 샘플 데이터를 넣습니다. 테이블 구조를 바꾸려면 엔티티의 `@Column`·`@Table`을 고칩니다.

React 개발 서버에서 호출할 때는 React 개발 서버의 프록시 기능으로 `/api`를 `http://localhost:8080`에 연결합니다. 운영에서는 같은 도메인(Apache 경유)이라 CORS 설정이 필요 없습니다.

## 빌드

```bash
./gradlew clean bootJar
```

- 결과물: `build/libs/spring-petclinic-4.0.0-SNAPSHOT.jar` (실행 가능한 JAR 하나만 만듭니다. `-plain.jar`는 만들지 않습니다)
- Windows에서는 `gradlew.bat clean bootJar`를 씁니다.
- 자동 테스트는 없습니다. 엔티티나 샘플 데이터를 바꾼 뒤에는 로컬(H2)과 RDS(또는 로컬 MySQL)에서 API를 직접 호출해 확인합니다.

## MySQL로 실행

`mysql` 프로파일을 켜고 접속 정보는 환경 변수로 넘깁니다.

```bash
SPRING_PROFILES_ACTIVE=mysql SPRING_DATASOURCE_URL=jdbc:mysql://<DB 엔드포인트>:3306/petclinic SPRING_DATASOURCE_USERNAME=petclinic SPRING_DATASOURCE_PASSWORD=<비밀번호> java -jar build/libs/spring-petclinic-4.0.0-SNAPSHOT.jar
```

- DB(`petclinic`)가 없으면 접속할 때 만들고(`createDatabaseIfNotExist=true`), 테이블은 Hibernate가 엔티티와 비교해 **없는 테이블·컬럼만 추가**합니다(`ddl-auto=update`). 기존 데이터와 컬럼은 지우거나 바꾸지 않습니다.
- 그래서 앱 DB 계정에는 데이터 권한(`SELECT, INSERT, UPDATE, DELETE`)에 더해 `CREATE, ALTER, INDEX, REFERENCES` 권한이 필요합니다.
- 샘플 데이터(`db/mysql/data.sql`)는 자동으로 넣지 않습니다(`spring.sql.init.mode=never`). 빈 DB에 처음 한 번만 넣으려면 `SPRING_SQL_INIT_MODE=always`를 잠깐 주고 기동한 뒤 다시 뺍니다(일반 `INSERT`라 두 번 실행하면 중복 오류).

## Docker 이미지로 실행 (ECR)

빌드된 이미지는 Amazon ECR에 있습니다. EKS 노드에 맞춰 `linux/amd64`만 빌드합니다. Apple Silicon Mac에서는 `--platform linux/amd64`로 에뮬레이션 실행됩니다.

| 항목 | 값 |
| --- | --- |
| 이미지 | `852138520988.dkr.ecr.ap-northeast-2.amazonaws.com/aws-3-was` |
| 태그 | 커밋 short SHA 7자리 (예: `a1b2c3d`). 현재 배포 중인 태그는 `aws-3-deploy`의 `apps/was/values-eks.yaml`의 `image.tag` |
| 컨테이너 포트 | 8080 (헬스 체크 `/actuator/health`) |
| 실행 계정 | 비root `petclinic` |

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

접속 정보는 이미지에 들어 있지 않으므로 환경 변수로 넘깁니다. [.env.example](.env.example)을 `.env`로 복사해 값을 채운 뒤 실행합니다. `.env`는 커밋하지 않습니다.

```bash
cp .env.example .env
docker run -d --name petclinic-was --platform linux/amd64 -p 8080:8080 --env-file .env 852138520988.dkr.ecr.ap-northeast-2.amazonaws.com/aws-3-was:<태그>
```

| 환경 변수 | 설명 | 이미지 기본값 |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `mysql`이면 MySQL, 비우면 H2(메모리) | `mysql` |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://<DB 호스트>:3306/petclinic` | 없음 |
| `SPRING_DATASOURCE_USERNAME` | 앱 전용 DB 계정 | 없음 |
| `SPRING_DATASOURCE_PASSWORD` | 비밀번호 | 없음 |
| `LOG_LEVEL` | `DEBUG` · `INFO` · `WARN` · `ERROR` | `INFO` |
| `APP_ENV` | 로그 JSON의 `env` 값 | `production` |
| `JAVA_OPTS` | JVM 옵션 | `-XX:MaxRAMPercentage=75` |
| `TZ` | 컨테이너 시간대 (예약 날짜 검증 기준) | `Asia/Seoul` |

DB 없이 API만 확인하려면 H2로 띄웁니다.

```bash
docker run --rm --platform linux/amd64 -p 8080:8080 -e SPRING_PROFILES_ACTIVE=default 852138520988.dkr.ecr.ap-northeast-2.amazonaws.com/aws-3-was:<태그>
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
