# Test Note and Rationale

## Needs the owner's attention

The suite found these problems in the API. The brief does not allow changing the API, so they are reported, not fixed.

1. **A table can still be double-booked through the two original endpoints.** `POST /api/reservations` accepts a taken
   table (201), and `PUT /api/reservations/{id}` moves a party onto one (200). Only
   `POST /api/tables/{tableId}/reservations` refuses. Lab 6 left the original create alone on purpose, to keep its
   contract. Until the booking app stops using these endpoints for bookings, the original incident can happen again.
2. **The published OpenAPI document is wrong about the original endpoints.** It gives 200 for creates and deletes, and
   lists no errors for them.
3. **Retrying after a cancellation looks like success.** Book, cancel, then repeat the original request: the API
   replays the 201, but the reservation it points to returns 404. The design note does not say what should happen, so
   no test asserts it either way.

Both cases in item 1 are probed by `KnownGapsTest` and shown as skipped in every report. They do not fail the build,
because a build that is always red gets ignored. When the API is fixed they turn into passes.
**To close this gap:** make both endpoints return 409 for a taken table, then move the two tests to `TableConflictTest`
and delete `KnownGapsTest`. Until then, review this item before each release.

## What is covered

78 test cases across all 13 operations: happy paths, invalid input, unknown tables and reservations, taken tables,
repeated requests and simultaneous requests. The [test plan](test-plan.md) lists them by operation.

## What is not covered

- **Restarts and multiple servers.** The API keeps everything in memory. A restart loses all reservations and
  idempotency keys, and two running copies would not see each other's bookings.
- **Simultaneous use of the original and new create endpoints**, which the API does not coordinate.
- **Sittings that cross midnight.** The API compares times within one date only.
- **Deleting a table that has reservations.** The contract does not say what should happen.
- **Error message wording.** Only the named fields, and the id in most 404s, are checked, so that text can be improved.
- **The document at `/v3/api-docs`.** Responses are checked against the corrected copy in `src/test/resources/contract`,
  not against the live document.
- **Load, security and authentication.** The API has no authentication.
- **Concurrency is sampled, not proven.** The simultaneous tests catch a 100 ms gap between check and save (see the
  fault check). A much smaller gap could slip through a single run.

## Why these scenarios and assertions

- **Start from what cost the restaurant money.** Two parties at one table is the incident, so conflicts and retries get
  the most tests, including simultaneous ones and both edges of the two-hour sitting (119 and 120 minutes).
- **Check what was saved, not only the reply.** An API could answer a retry correctly and still store a duplicate. The
  key tests therefore read back every reservation for the table.
- **Check that retries still tell the diner the truth.** If retry safety broke but the conflict check held, the diner
  would get 409 for their own booking. The retry test requires the original 201.
- **Require every documented field.** The generated spec never marks response fields as required, so ordinary schema
  validation would accept an empty object. The suite treats every documented field as required.
- **Each test makes its own table**, so tests do not depend on seed data or order, and clean up after themselves. Dates
  are relative to today, so the suite does not expire.

## How the suite absorbs the waitlist

- **New response fields** are ignored: bodies are checked for what the contract promises, never compared whole. This is
  tested, not assumed. The `waitlist-fields-added` check adds waitlist fields to a copy of the API and requires all
  tests to stay green.
- **New endpoints** get a new test class that extends `BaseTest`. Add their schemas to `openapi.json` and use the same
  `conformsTo(...)` and `assertError(...)` helpers.
- **What would need a change:** if a full slot stops returning 409, for example by joining the waitlist automatically,
  the conflict tests will fail. They should, because that changes what the booking app was promised.

## Improvement beyond the brief: checking that the suite can fail

A green build is only useful if a broken API would have turned it red. On every push, the pipeline also makes scratch
copies of the API, breaks each in one way, and requires the right tests to fail:

| Injected change | Required result |
| --- | --- |
| A retry saves a second reservation | Retry-safety tests fail |
| The table-conflict check is removed | Conflict tests fail |
| Check and save are no longer one step | Both simultaneous tests fail |
| A response field is renamed | Tests that read a reservation fail |
| Waitlist fields are added | Nothing fails |

**Value for the business:** the owner relies on this suite to stop the incident from recurring. This shows, on every
push, that it would. **Value for the team:** someone who weakens an assertion by accident finds out at once.

**Cost:** the faults are small patches in `fault-injection/`. If the API changes on the same lines, a patch stops
applying, and the job says which one to refresh.
