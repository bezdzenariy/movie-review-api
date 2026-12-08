# ---------- Stage 1: BUILD ----------
# Full JDK + Maven image; only used to compile, never shipped.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy pom FIRST and download dependencies as a separate layer:
# Docker caches layers, so dependencies are re-downloaded only when pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Now copy the sources and build the fat JAR (tests skipped — CI runs them separately).
COPY src ./src
RUN mvn -B -q -DskipTests package

# ---------- Stage 2: RUN ----------
# Minimal JRE image — no compiler, no Maven: smaller attack surface, smaller size.
FROM eclipse-temurin:21-jre
WORKDIR /app

# Take ONLY the jar from the build stage (multi-stage build).
COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
