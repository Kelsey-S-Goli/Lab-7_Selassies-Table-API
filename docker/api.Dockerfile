# The API under test. Lives here, not in reservation-api/, because that folder is not ours to change.
FROM maven:3.10.3-eclipse-temurin-21 AS build
WORKDIR /api
COPY pom.xml .
RUN mvn -q -B -ntp dependency:go-offline
COPY src src
RUN mvn -q -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
COPY --from=build /api/target/tables-api-*.jar /app.jar
EXPOSE 8080
HEALTHCHECK --interval=2s --timeout=3s --retries=30 CMD wget -qO /dev/null http://localhost:8080/api/tables
ENTRYPOINT ["java", "-jar", "/app.jar"]
