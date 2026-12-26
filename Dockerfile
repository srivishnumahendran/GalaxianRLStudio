# Galaxian RL Studio: web app image (Java simulation + Javalin server + static frontend).
# Training dependencies (Python, PyTorch) are not part of this image.
#
#   docker build -t galaxian-rl-studio:0.1.0 --build-arg GRS_BUILD_COMMIT=$(git rev-parse --short HEAD) .

FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
COPY engine/pom.xml engine/pom.xml
COPY server/pom.xml server/pom.xml
COPY engine engine
COPY server server
COPY web web
COPY resources resources
COPY release release
# Runs the engine and server test suites on Linux as part of the build.
RUN mvn -B -q -pl server -am package && cp server/target/galaxian-server.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
ARG GRS_BUILD_COMMIT=""
LABEL org.opencontainers.image.title="Galaxian RL Studio" \
      org.opencontainers.image.description="Browser Galaxian with baseline and PPO agents, served by a Java simulation" \
      org.opencontainers.image.version="0.1.0"
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app -H -s /sbin/nologin app
WORKDIR /app
COPY --from=build --chown=root:root --chmod=0444 /app.jar /app/app.jar
ENV GRS_PORT=8080 \
    GRS_BASE_PATH=/galaxian \
    GRS_BUILD_COMMIT=${GRS_BUILD_COMMIT} \
    JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError -Xss512k -Djava.io.tmpdir=/tmp"
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=20s --retries=3 \
  CMD wget -q -O /dev/null "http://127.0.0.1:${GRS_PORT}${GRS_BASE_PATH}/api/health" || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
