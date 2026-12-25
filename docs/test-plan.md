# API Test Plan

## The two guarantees that matter most

| Guarantee | Test that proves it | What it checks |
| --- | --- | --- |
| **Creating a reservation is safe under retry** | `RetrySafetyTest.aRepeatedRequestCreatesNoDuplicate` | Sends one request, then repeats it three times with the same `Idempotency-Key`. Every retry returns the original id, `Location` and body, marked `Idempotent-Replayed: true`. The API then holds exactly one reservation for the table, with one `CREATED` event in its history. |
| **A double-booked table is rejected** | `TableConflictTest.aTakenTableIsRefused` | A second party asks for a taken slot and gets 409 with the standard error body. The first party's reservation is still the only one, and is unchanged. |

Each has a companion that sends the requests at the same moment, because that is how the real incident happened:
`RetrySafetyTest.simultaneousCopiesCreateOneReservation` (20 copies of one request) and
`TableConflictTest.simultaneousPartiesCannotShareATable` (10 parties, one table).

## Scope

All 13 operations of the API. Every test runs over HTTP against a running server.

| Operation | Happy path | Error paths |
| --- | --- | --- |
| `GET /api/tables` | 200 | none documented |
| `POST /api/tables` | 201 + `Location` | 400 invalid field, malformed JSON |
| `GET /api/tables/{id}` | 200 | 400 bad id, 404 |
| `PUT /api/tables/{id}` | 200 | 400 invalid field, bad id, 404 |
| `DELETE /api/tables/{id}` | 204, no body | 400 bad id, 404 |
| `GET /api/reservations` | 200, with and without `?date=` | 400 malformed date |
| `POST /api/reservations` | 201 + `Location` | 400 per field, 404 unknown table |
| `GET /api/reservations/{id}` | 200 | 400 bad id, 404 |
| `PUT /api/reservations/{id}` | 200 | 400 per field, bad id, 404 unknown table or reservation |
| `DELETE /api/reservations/{id}` | 204, no body | 400 bad id, 404 |
| `POST /api/tables/{tableId}/reservations` | 201 + `Location`; replayed 201 | 400 per field or key, 404 unknown table, 409 taken, 422 key reused |
| `GET /api/tables/availability` | 200 | 400 missing or invalid parameter |
| `GET /api/reservations/{id}/history` | 200, also after cancellation | 400 bad id, 404 |

Out of scope: load, security, and the API's own unit tests. See the [test note](test-note.md).

## What each response is checked for

1. **Status code.**
2. **Headers:** `Content-Type` on responses with a body, plus `Location` and `Idempotent-Replayed` where they apply.
3. **Full body against the contract:** every documented field is present with the documented type.
4. **Values:** successes echo what was sent; errors name exactly the fields at fault.
5. **State:** a refused booking is followed by a read, to show that nothing was saved.

## The contract baseline

The API generates its OpenAPI document at `/v3/api-docs`. That document is wrong about the ten original endpoints, so
[`openapi.json`](../api-tests/src/test/resources/contract/openapi.json) is a copy with these corrections, which match
how the API behaves and what its own Lab 6 tests assert:

| Generated document says | Baseline says |
| --- | --- |
| `POST` on `/api/tables` and `/api/reservations` returns 200 | 201 with `Location` |
| `DELETE` returns 200 | 204 with no body |
| No error responses for the original endpoints | 400 and 404 with `ApiError` |
| No 400 for `/history` | 400 with `ApiError` |
| Content type `*/*` | `application/json` |

## Tools

| Tool | Used for |
| --- | --- |
| REST Assured, JUnit, Maven | The suite that runs in the pipeline. The API is Java and Maven too, so the team can maintain it. |
| networknt JSON Schema Validator | Checking bodies against the OpenAPI 3.1 schemas |
| Allure | The report, one self-contained HTML file with every request and response attached |
| Postman | Exploring and sanity-checking by hand; not part of the pipeline |
| Docker Compose, GitHub Actions | Running the API and suite together on every push |

## Pass and fail

Any failed test fails the build. Known gaps in the API are reported as skipped, with the evidence, on every run.
