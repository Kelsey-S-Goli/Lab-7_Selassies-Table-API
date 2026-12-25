# The test suite. Point it at any running API with API_BASE_URL; it leaves its reports in /reports.
FROM maven:3.10.3-eclipse-temurin-21
WORKDIR /suite
COPY pom.xml .
COPY src src
# Runs the one test class that needs no API, then a report, so that every plugin and dependency the suite
# needs is in the image and a run does not depend on Maven Central being up.
RUN mvn -q -B -ntp test allure:report -Dtest=ContractMatcherTest && rm -rf target .allure
COPY run-suite.sh /usr/local/bin/run-suite
ENV API_BASE_URL=http://localhost:8080
ENTRYPOINT ["bash", "/usr/local/bin/run-suite"]
