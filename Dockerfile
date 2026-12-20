# --- build stage ---
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml spotbugs-exclude.xml ./
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package -DskipTests -Dspotless.check.skip=true -Dspotbugs.skip=true -Djacoco.skip=true

# --- runtime stage: small Alpine JRE, only the jar, non-root user ---
FROM eclipse-temurin:21-jre-alpine
# security fixes that came out after the base image was published
RUN apk upgrade --no-cache
RUN addgroup -S app && adduser -S -G app -u 1001 app
WORKDIR /app
COPY --from=build /build/target/crypto-payment-charge-service-*.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
  CMD wget -qO- http://localhost:8080/actuator/health | grep -q '"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
