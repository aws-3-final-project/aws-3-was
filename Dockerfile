# syntax=docker/dockerfile:1
# 빌드 예시: EKS 노드(linux/amd64)와 로컬 Mac(linux/arm64)에서 모두 실행되도록 두 플랫폼을 함께 빌드
#   docker buildx build --platform linux/amd64,linux/arm64 --build-arg VERSION=0.0.5 -t <image>:0.0.5 --push .
ARG VERSION=0.0.5

# Stage 1: 빌드
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

# 의존성은 캐시 마운트가 아닌 일반 레이어에 받는다.
# CI(buildx gha 캐시)는 레이어만 저장하므로, build.gradle 이 그대로면 이 레이어를 재사용해 다운로드를 건너뛴다
# (캐시 마운트를 쓰면 러너가 바뀔 때마다 비어 있어서 매번 다시 받는다)
COPY gradlew settings.gradle build.gradle ./
COPY gradle/ gradle/
RUN ./gradlew dependencies --no-daemon -q > /dev/null

COPY src/ src/
RUN ./gradlew bootJar --no-daemon -q \
 && cp build/libs/*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --destination extracted

# Stage 2: 서빙
FROM eclipse-temurin:21-jre-alpine
ARG VERSION

LABEL org.opencontainers.image.source="https://github.com/aws-3-final-project/aws-3-was" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.title="aws-3-was"

# tzdata: OS 레벨(date, 로그 수집기 등)에서도 TZ=Asia/Seoul 적용
# 숫자 UID/GID 고정: K8s runAsNonRoot 검증 통과용
# apk upgrade: 베이스 이미지 갱신 전에도 Alpine 패키지 보안 패치 반영 (Trivy CRITICAL 차단 방지)
RUN apk upgrade --no-cache \
 && apk add --no-cache tzdata \
 && addgroup -S -g 10001 petclinic \
 && adduser -S -u 10001 -G petclinic petclinic
WORKDIR /app

COPY --from=builder --chown=10001:10001 /build/extracted/dependencies/ ./
COPY --from=builder --chown=10001:10001 /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=10001:10001 /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=10001:10001 /build/extracted/application/ ./

# 이름 대신 숫자 UID 사용 (non-numeric user면 runAsNonRoot에서 Pod 생성 실패)
USER 10001:10001
EXPOSE 8080

# MaxRAMPercentage는 Pod에 resources.limits.memory가 설정돼 있어야 의도대로 동작
ENV APP_VERSION=${VERSION} \
    TZ=Asia/Seoul \
    SPRING_PROFILES_ACTIVE=mysql \
    LOG_LEVEL=INFO \
    APP_ENV=production \
    JAVA_OPTS="-XX:MaxRAMPercentage=75" \
    MANAGEMENT_ENDPOINT_HEALTH_PROBES_ENABLED=true

# 로컬 docker / compose용. K8s에서는 무시되므로 Deployment의 probe를 사용
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]