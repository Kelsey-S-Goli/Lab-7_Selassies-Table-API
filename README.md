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

With JDK 21 and Maven. `mvn test` does not start the API: it needs one already running on
`http://localhost:8080`, so port 8080 must be free.

1. In one terminal, start the API and wait for `Started RestaurantApiApplication`:

   ```bash
   mvn -f reservation-api/pom.xml spring-boot:run
   ```

2. In a second terminal, run the suite and build the report. To test a different server, add `-Dbase.url=...`:

   ```bash
   mvn test
   mvn allure:report
   ```

3. Stop the API with `Ctrl+C` in the first terminal. It keeps everything in memory, so this also clears its data.

Either way the report is `target/allure-report/index.html`.

Checking that the suite catches a fault (Bash, JDK 21 and Maven):

```bash
bash fault-injection/run.sh retry-creates-duplicate
```

For Postman, start the API as in step 1, then import `postman/selassies-table.postman_collection.json`. Its `baseUrl`
variable is `http://localhost:8080`, the same as the suite; change it for a different server. Run the folders in order,
from 1 to 5: each uses ids saved by the one before, and the last removes what the others created. If a run stops
halfway, restart the API to get back to a clean state, and begin again at folder 1.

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

The API is in this repository, imported with `git subtree`, so that a change to it also runs the suite: in a separate
repository, an API push would not trigger this pipeline. The squash and merge commits near the start of the history are
that import. The API and the suite share no code.
