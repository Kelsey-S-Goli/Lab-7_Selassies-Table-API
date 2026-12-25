# Selassie's Table: API test suite

An automated test suite for the Selassie's Table reservation API. It runs on every push, fails the build if a
reservation can be duplicated, a taken table can be booked, or an endpoint breaks its contract, and publishes a report.

[![API tests](https://github.com/Kelsey-S-Goli/Lab-7_Selassies-Table-API/actions/workflows/api-tests.yml/badge.svg)](https://github.com/Kelsey-S-Goli/Lab-7_Selassies-Table-API/actions/workflows/api-tests.yml)

- [Test plan](docs/test-plan.md): scope, tools, and which test proves each guarantee
- [Test note and rationale](docs/test-note.md): problems found, what is not covered, why these tests, the waitlist, the improvement

## Reading the report

Open the latest run on the **Actions** tab, download **allure-report** and open `allure-report/index.html`. It needs no
server.

## Running it

With Docker only:

```bash
docker compose -f docker/docker-compose.yml up --build --exit-code-from tests
```

With JDK 21 and Maven, against an API that is already running:

```bash
mvn -f reservation-api/pom.xml spring-boot:run     # in one terminal
mvn test                                           # in another; -Dbase.url=... for a different server
mvn allure:report
```

Either way the report is `target/allure-report/index.html`.

Checking that the suite catches a fault (Bash, JDK 21 and Maven):

```bash
bash fault-injection/run.sh retry-creates-duplicate
```

For Postman, import `postman/selassies-table.postman_collection.json` and run the folders in order.

## Structure

```text
.github/workflows/       api-tests.yml: runs everything on every push
docker/                  Dockerfile (the suite), api.Dockerfile (the API), docker-compose.yml
src/test/java/api/
  base/                  BaseTest: base URI, clean-up and shared assertions
  specs/                 RequestSpecs: reusable request settings
  models/                Table, Reservation, InvalidInput: request bodies
  tests/
    tables/              TablesTest, AvailabilityTest
    reservations/        ReservationsTest, ReservationHistoryTest, KnownGapsTest
    booking/             ReserveTableTest, RetrySafetyTest, TableConflictTest
  utils/                 TestDataReader, Contract (checks bodies against the OpenAPI contract)
src/test/resources/
  testdata/              tables.json, reservations.json
  config/                dev.properties
  contract/              openapi.json
  allure.properties
target/allure-results/   Raw results that become the Allure report (generated)
pom.xml
reservation-api/         The API under test, unmodified from Lab 6 (commit df9b1a9)
postman/                 The companion collection
fault-injection/         The improvement: deliberate faults the suite must catch
docs/                    Test plan, test note and rationale
```

The API is in this repository so that a change to it also runs the suite. The two share no code.
