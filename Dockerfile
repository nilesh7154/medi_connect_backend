# ── Stage 1: Build with Maven + Java 17 ──────────────────────────────────────
FROM maven:3.9.6-eclipse-temurin-17-alpine AS build
WORKDIR /app

# Copy dependency manifest first (layer-cache trick – faster rebuilds)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source and build the fat JAR
COPY src ./src
RUN mvn clean package -DskipTests -B

# ── Stage 2: Minimal runtime image ───────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=build /app/target/medi-connect-system-0.0.1-SNAPSHOT.jar app.jar

# Render injects $PORT at runtime; default to 8080 for local dev
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
