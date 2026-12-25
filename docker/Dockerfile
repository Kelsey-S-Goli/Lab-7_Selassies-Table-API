# The test suite. Leaves its results and report in /suite/target.
FROM maven:3.10.3-eclipse-temurin-21
WORKDIR /suite
COPY pom.xml .
COPY src src
# A trial run of one class, expected to fail because no API is up yet. It downloads everything the suite and the
# report need, so later runs work offline.
RUN mvn -q -B -ntp test allure:report -Dtest=AvailabilityTest -Dmaven.test.failure.ignore=true > /dev/null \
    && rm -rf target .allure
# Always write the report, then exit with the suite's own result.
# The chmod is a workaround, not the design: the container runs as root and Allure's files are owner-only, so the
# pipeline could not upload them. Follow-up: run as a non-root user whose id matches the owner of the mounted target/.
CMD ["sh", "-c", "rm -rf target/allure-results; mvn -o -B test -Dbase.url=$BASE_URL; result=$?; mvn -o -q -B allure:report; chmod -R a+rwX target; exit $result"]
