# compliance-reporting – runtime image. Build the jar on the host first:
#   ./gradlew :services:compliance-reporting:bootJar
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S smss && adduser -S smss -G smss
WORKDIR /app
COPY build/libs/app.jar app.jar
USER smss
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
