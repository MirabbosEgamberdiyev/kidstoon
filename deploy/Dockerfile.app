# ==============================================================================
# KidsToon Studio — Core Application Service (Spring Boot 3.3 / Java 21)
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
COPY app/target/app-1.0.0-SNAPSHOT.jar /app/app.jar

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
