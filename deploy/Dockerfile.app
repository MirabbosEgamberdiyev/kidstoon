# ==============================================================================
# KidsToon Studio — Core Application Service (Spring Boot 3.3 / Java 21)
# Multi-stage: builds from a clean checkout. Build with the repo root as context:
#   docker build -f deploy/Dockerfile.app .
# ==============================================================================
# ==============================================================================
# Build Stage: Maven reactor build (clean checkout => runnable jar, no prebuilt artifacts)
# Build context MUST be the repository root.
# ==============================================================================
FROM eclipse-temurin:21-jdk-jammy AS builder
WORKDIR /build

# 1) Dependency-cache layer: only poms + wrapper, re-run only when they change
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY common/pom.xml common/pom.xml
COPY domain/pom.xml domain/pom.xml
COPY storage/pom.xml storage/pom.xml
COPY providers/pom.xml providers/pom.xml
COPY pipeline/pom.xml pipeline/pom.xml
COPY render/pom.xml render/pom.xml
COPY youtube/pom.xml youtube/pom.xml
COPY scheduler/pom.xml scheduler/pom.xml
COPY api/pom.xml api/pom.xml
COPY app/pom.xml app/pom.xml
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && \
    ./mvnw -B -q -pl app -am dependency:go-offline || true

# 2) Sources + package
COPY common common
COPY domain domain
COPY storage storage
COPY providers providers
COPY pipeline pipeline
COPY render render
COPY youtube youtube
COPY scheduler scheduler
COPY api api
COPY app app
RUN ./mvnw -B -DskipTests -pl app -am package && \
    cp app/target/app-1.0.0-SNAPSHOT.jar /build/app.jar

# ==============================================================================
# Runtime Stage
# ==============================================================================
FROM eclipse-temurin:21-jre-jammy

LABEL maintainer="KidsToon Studio Engineering <dev@kidstoon.uz>"
LABEL description="KidsToon Studio Core Application Service"

# Install curl for healthcheck and procps
RUN apt-get update && \
    apt-get install -y --no-install-recommends curl procps ca-certificates && \
    rm -rf /var/lib/apt/lists/*

# Create unprivileged application user
RUN groupadd -g 10001 kidstoon && \
    useradd -u 10001 -g kidstoon -m -s /bin/bash kidstoon

WORKDIR /app

# Copy packaged application jar
COPY --from=builder --chown=kidstoon:kidstoon /build/app.jar /app/app.jar

RUN mkdir -p /tmp /app/logs && \
    chown -R kidstoon:kidstoon /app /tmp /app/logs && \
    chmod 1777 /tmp

VOLUME ["/tmp", "/app/logs"]

USER kidstoon:kidstoon

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --retries=3 \
  CMD curl -sf http://localhost:8080/actuator/health || exit 1

ENV JAVA_OPTS="-XX:+UseG1GC -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
