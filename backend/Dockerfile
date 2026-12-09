# syntax=docker/dockerfile:1
#
# Multi-stage: the JDK and the Maven cache stay out of the shipped image.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Maven Central rate-limits shared CI addresses and answers 429. Without a
# retry handler a single throttled response fails the whole image build, which
# looks like a broken commit and is not one.
ENV MAVEN_OPTS="-Dmaven.wagon.http.retryHandler.count=5 -Dmaven.wagon.httpconnectionManager.ttlSeconds=60"

# Dependencies first, so a code change does not re-download the world. The
# cache mount keeps the local repository off the image layers while still
# surviving between builds on the same machine.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q clean package -DskipTests && \
    cp target/triage-*.jar /build/app.jar

# Jammy rather than Alpine: Temurin publishes no arm64 Alpine image, so an
# Alpine base cannot be built on an Apple Silicon machine at all. A runtime
# that only builds on the maintainer's CI is not a runtime anyone can debug.
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

# Run unprivileged: a container that does not need root should not have it.
RUN groupadd --system triage && useradd --system --gid triage triage
COPY --from=build /build/app.jar app.jar
USER triage

EXPOSE 8080

# Free tiers are memory-tight; MaxRAMPercentage lets the JVM size itself to
# whatever the platform actually grants rather than to the host's total RAM.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"

# No Docker HEALTHCHECK: the JRE image ships neither curl nor wget, and every
# platform this deploys to (Render, Fly, Railway) probes /actuator/health over
# HTTP itself. render.yaml sets healthCheckPath accordingly.

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
