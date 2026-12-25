# Selassie's Table: API test suite

An automated test suite for the Selassie's Table reservation API. It runs on every push, fails the build if a
reservation can be duplicated, a taken table can be booked, or an endpoint breaks its contract, and publishes a report.

[![API tests](https://github.com/Kelsey-S-Goli/Lab-7_Selassies-Table-API/actions/workflows/api-tests.yml/badge.svg)](https://github.com/Kelsey-S-Goli/Lab-7_Selassies-Table-API/actions/workflows/api-tests.yml)

- [Test plan](docs/test-plan.md): scope, tools, and which test proves each guarantee
- [Test note and rationale](docs/test-note.md): problems found, what is not covered, why these tests, the waitlist, the improvement

## Reading the report

Open the latest run on the **Actions** tab. The run page shows the pass/fail summary. For full detail, download
**allure-report** and open `index.html`; it needs no server.

## Running it

With Docker only:

```bash
docker compose up --build --exit-code-from tests   # report: reports/allure-report/index.html
```

With JDK 21 and Maven, against an API that is already running:

```bash
mvn -f reservation-api/pom.xml spring-boot:run     # in one terminal
mvn -f api-tests/pom.xml test                      # in another; -Dapi.base-url=... for a different server
mvn -f api-tests/pom.xml allure:report             # report: api-tests/target/allure-report/index.html
```

Checking that the suite catches a fault (Bash, JDK 21, Maven and Python 3):

```bash
bash fault-injection/run.sh retry-creates-duplicate
```

For Postman, import `postman/selassies-table.postman_collection.json` and run the folders in order.

## Layout

| Folder | Contents |
| --- | --- |
| `reservation-api/` | The API under test, imported unmodified from Lab 6 (commit `df9b1a9`) |
| `api-tests/` | The REST Assured suite, its Dockerfile and the contract baseline |
| `fault-injection/` | Deliberate faults the suite must catch |
| `postman/` | The companion collection |
| `scripts/` | The run summary and the fault check |
| `docs/` | Test plan, test note and rationale |

The API and suite share a repository so that a change to either one runs the suite. They share no code: the suite is a
separate Maven project that only speaks HTTP. To bring in a newer version of the API:

```bash
git subtree pull --prefix=reservation-api https://github.com/Kelsey-S-Goli/Lab-6_Selassies-Table.git main --squash
```
