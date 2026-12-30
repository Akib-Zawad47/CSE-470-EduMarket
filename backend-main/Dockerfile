# =============================================================================
# Stage 1: Build Spring Boot executable JAR (Java 21)
# =============================================================================
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Cache Maven dependencies before copying source
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

# Copy application source and package executable JAR
COPY src ./src
RUN mvn -B -DskipTests package

# =============================================================================
# Stage 2: Minimal Java 21 JRE runtime (tuned for 512 MB free cloud tiers)
# =============================================================================
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S edumarket && adduser -S edumarket -G edumarket

COPY --from=build /workspace/target/edumarket-*.jar /app/app.jar
RUN chown -R edumarket:edumarket /app

USER edumarket

ENV PORT=8080
ENV JAVA_OPTS="-Xms128m -Xmx384m -XX:+UseSerialGC"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar"]

