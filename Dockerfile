FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

COPY gradlew settings.gradle build.gradle ./
COPY gradle/ gradle/
RUN ./gradlew resolveDependencies --no-daemon -q

COPY src/ src/
RUN ./gradlew bootJar --offline --no-daemon -q \
 && mv build/libs/*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --destination extracted \
 && rm -rf app.jar build .gradle

FROM eclipse-temurin:21-jre-alpine
ARG VERSION=dev
LABEL org.opencontainers.image.version="${VERSION}"

RUN apk upgrade --no-cache \
 && apk add --no-cache tzdata \
 && addgroup -S -g 10001 petclinic \
 && adduser -S -u 10001 -G petclinic petclinic
# Append the three public RDS roots to the runtime JVM's existing trust store.
COPY certs/ap-northeast-2-bundle.pem /tmp/rds.pem
RUN set -eu; \
    awk '/BEGIN CERTIFICATE/{n++} n {print > ("/tmp/rds-root-" n ".crt")} END {if (n != 3) exit 1}' /tmp/rds.pem; \
    for i in 1 2 3; do \
      keytool -importcert -noprompt -cacerts -storepass changeit -alias "rds-ap-northeast-2-$i" -file "/tmp/rds-root-$i.crt"; \
    done; \
    rm /tmp/rds.pem /tmp/rds-root-*.crt
WORKDIR /app

COPY --from=builder --chown=10001:10001 /build/extracted/dependencies/ ./
COPY --from=builder --chown=10001:10001 /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=10001:10001 /build/extracted/application/ ./

USER 10001:10001
EXPOSE 8080

ENV TZ=Asia/Seoul \
    SPRING_PROFILES_ACTIVE=mysql \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
