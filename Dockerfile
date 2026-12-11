# ── Stage 1: Build with Maven + Java 17 ──────────────────────────────────────
FROM maven:3.9.6-eclipse-temurin-17-alpine AS build
WORKDIR /app

COPY pom.xml .
COPY src ./src

# Skip test compilation/dependencies during image build for faster Render deploys
RUN mvn -B -T 1C clean package -Dmaven.test.skip=true

# ── Stage 2: Minimal runtime image ───────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=build /app/target/medi-connect-system-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

# Cap heap for Render 512MB free-tier container
ENTRYPOINT ["java", "-Xmx384m", "-XX:+UseSerialGC", "-jar", "app.jar"]
