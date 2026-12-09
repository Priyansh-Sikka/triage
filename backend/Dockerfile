# Multi-stage: the JDK and Maven cache stay out of the shipped image.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Dependencies first, so a code change does not re-download the world.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Run unprivileged: a container that does not need root should not have it.
RUN addgroup -S triage && adduser -S triage -G triage
COPY --from=build /build/target/triage-*.jar app.jar
USER triage

EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"

# Free tiers are memory-tight; MaxRAMPercentage lets the JVM size itself to
# whatever the platform actually grants rather than to the host's total RAM.
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s \
    CMD wget -qO- http://localhost:8080/actuator/health/readiness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
