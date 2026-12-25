# Design Rationale

## Why an `Idempotency-Key` header for retry safety

The failure is a diner's app timing out and sending the same booking again. The server has
to recognise the second copy as the *same attempt*, not a new booking. Three options were
considered:

| Option | Why not (or why) |
| --- | --- |
| Rely on the conflict check alone | It stops two reservations on one table, but the retry then gets **409 "table taken"**: the diner is told their *own* booking blocked them, and the app cannot tell whether the booking succeeded. It also gives no protection where a duplicate would not conflict, such as a different table. |
| Deduplicate on body content (same guest, table and slot) | This guesses intent. Two genuinely different requests can look identical, and the rule breaks as soon as a field such as a note is added. |
| **Client-generated `Idempotency-Key` (chosen)** | The client states that this is the same attempt. The server stores the key with the result of the first success and replays that result exactly. This is the pattern used by Stripe and in the IETF `Idempotency-Key` draft, so client developers already know it. |

Details that matter:

- **Atomicity.** The key lookup, conflict check and save run inside one `synchronized` service
  method. Twenty simultaneous copies produce one reservation (see `BookingServiceTest`). The
  store is in memory and runs on a single instance, so a JVM lock is the honest, sufficient
  tool. With a database, the same guarantee would come from a unique constraint on the key
  and on (table, slot) inside a transaction. The service contract would not change.
- **Only successes are remembered.** If an attempt failed (409, 404 or 400), a retry is
  evaluated again. A slot that has freed up can then be booked, and no state is left behind
  for a request that did nothing.
- **Same key with a different body returns 422** rather than replaying or overwriting. That
  is a client bug, and failing loudly beats silently booking the wrong party size.
- **Required, not optional.** The new endpoint exists *because* retries are unsafe, so a
  missing key is a 400 and not a quiet fallback to unsafe behaviour.

## Why these status codes

- **201 + `Location` on a replay, too.** A retry gets back exactly what the first call
  would have returned, so client code has one success path. `Idempotent-Replayed: true` lets
  anyone who cares (logs, support) see that it was a replay. Returning 200 would force every
  client to handle two kinds of success for one outcome.
- **409 Conflict** for a taken table. The request is valid, but it conflicts with the current
  state of the resource. The client can choose another slot or table, or later join the
  waitlist.
- **422** for key reuse. The request is well formed, but it contradicts what the key already
  means. It is not a slot conflict, so it must not share 409 with "table taken".
- **400 with `fields`** for anything the client must fix in its input. That includes a party
  larger than the table, which is a property of the request and not of the restaurant's
  current state.
- **404** for an unknown table, which is in the URI, and for an unknown reservation's history.

## Leaving the existing endpoints as they were

The new feature lives on **new URIs**. `POST /api/reservations` keeps its exact contract and
does not gain a required header or a new 409, because the booking app depends on it. The only
change to the existing code is that `ReservationService` now *publishes* an event on create,
update and delete. Responses, status codes and IDs are identical, and all 13 original tests
pass unmodified. The new error handlers apply only to failures that previously fell through
to Spring's defaults (for example a malformed date, which was already a 400 but had an
inconsistent body).

## How the waitlist slots in without a rewrite

1. **The 409 is the waitlist's entry point.** When the app gets 409 it can offer "join the
   waitlist", which would be a new `POST /api/tables/{tableId}/waitlist-entries` using the
   same `Idempotency-Key` mechanism. The reservation endpoint's contract does not change.
2. **Cancellations are already broadcast.** Every cancellation publishes a
   `ReservationEvent(CANCELLED, snapshot)`. A `WaitlistService` adds one `@EventListener` to
   offer the freed table to the first person in the queue. That is a new class, and no
   reservation code is edited (the open/closed principle). The history log is already
   built this way.
3. **"Is this slot free?" lives in one place** (`BookingService.isFree`, which also drives
   `/availability`). The waitlist uses the same definition of a free slot. It cannot drift.
4. **History is event-typed.** New event types (`WAITLISTED`, `OFFERED`) extend the enum and
   appear in `/history` with no schema change.

## Principles applied

- **SRP:** `BookingController` maps HTTP only. `BookingService` holds the booking rules.
  `ReservationHistoryService` owns the audit log. Each repository owns one store.
- **OCP:** history (and later the waitlist) hooks in through events instead of edits to the
  services that publish them.
- **DIP / constructor injection:** every collaborator is injected through the constructor.
  `BookingServiceTest` builds the service by hand with a lambda as its event publisher.
- **Entities never cross the controller boundary:** controllers see only DTOs
  (`BookingRequest`, `ReservationResponse`, `TableResponse`, `ReservationEventResponse`).
- **KISS / YAGNI:** in-memory stores matching the existing code, no new dependencies, and
  no generic frameworks built for the waitlist ahead of time.

## Improvement beyond the brief: `GET /api/tables/availability`

`GET /api/tables/availability?date=2027-01-15&time=20:00&partySize=4` returns the tables
that seat the party and have no overlapping sitting.

**Why it adds value:** without it, the only way the app can find a free table is to *try to
book* and handle a 409, one table at a time. With it, the app shows the diner only tables
that will work. That means fewer failed attempts, fewer 409s, and a faster booking flow for
the diner and for front-of-house staff taking phone bookings. It reuses the exact conflict
rule the booking endpoint enforces, so "shown as free" and "bookable" cannot disagree (apart
from a race with another diner, which the 409 still covers). The future waitlist gets it for
free: "nothing free?" is the moment to offer the queue.

A second, smaller addition came out of the brief's "history is never lost" requirement:
`GET /api/reservations/{id}/history` keeps a full snapshot of every create, update and
cancellation, so a disputed booking can be reconstructed even after the reservation itself
has been deleted through the existing `DELETE` endpoint.

## Test coverage: what is and is not covered

Run with `mvn test`. **33 tests, all passing**: the 13 original tests, unmodified, plus 20 new.

### Covered

| Area | Tests |
| --- | --- |
| Happy path: 201, `Location`, body, readable through the existing `GET` | `BookingApiTest.reservesATable` |
| **Retry safety:** the same key twice gives one reservation, a replayed 201 and one history entry | `retryWithTheSameKeyDoesNotCreateADuplicate` |
| **Retry safety under concurrency:** 20 simultaneous copies give exactly 1 reservation and 19 replays | `BookingServiceTest.simultaneousRetriesOfOneRequestCreateExactlyOneReservation` |
| A failed attempt does not burn its key | `BookingServiceTest.aFailedAttemptDoesNotBurnTheKey` |
| Same key with a different body returns 422 and creates nothing | `reusingAKeyForADifferentRequestIsRejected` |
| 409 for an overlapping sitting; sitting boundaries (17:01 and 20:59 conflict, 21:00 does not); other tables unaffected | `aTakenTableReturnsConflict`, `theSameTableIsFreeOnceTheSittingHasEnded`, `BookingServiceTest.overlappingSittingsConflictButBackToBackSittingsDoNot` |
| 404 for an unknown table or reservation history | `anUnknownTableReturnsNotFound`, `historyOfAnUnknownReservationIsNotFound` |
| 400 with field detail for an invalid body, a past date, a malformed date, a missing or blank key, or a party too large for the table | five `BookingApiTest` tests |
| Availability returns only fitting, free tables; 400 for bad parameters | `availabilityListsOnlyFreeTablesThatFitTheParty`, `availabilityRejectsBadParameters` |
| History survives update and cancellation through the **existing** endpoints | `historySurvivesUpdateAndCancellation` |
| The OpenAPI document lists the new paths, every status code, the required header and the `ApiError` schema | `openApiDocumentsTheNewEndpointAndItsErrors` |
| Existing contract unchanged | `ReservationApiTest`, `TableApiTest` (untouched) |

### Not covered, and known limits

- **Multiple server instances.** The atomicity guarantee is a JVM lock over in-memory stores.
  It is correct for this single-instance app, but would need database constraints once the
  app is scaled out. This is a design decision, not something a test can show.
- **The legacy `POST /api/reservations` can still double-book.** This is deliberate: changing
  its behaviour would break the contract the app depends on. The booking app should move to
  the new endpoint. No test asserts the legacy gap.
- **Idempotency keys never expire.** In production they would carry a TTL (for example 24 h).
  That is not implemented or tested.
- **Restarts lose everything.** All data, history included, lives in memory, as in the
  starter app. "History is never lost" holds for the life of the process, and durable storage
  is the obvious next step.
- **Seed reservations have no history.** They are created before the log exists, so
  `/history` returns `[]` for reservations 1 and 2 until they change.
- **Sittings that cross midnight** are not treated as overlapping across dates. This is not
  tested, and is acceptable for a restaurant that closes before midnight.
- **Concurrency between the legacy create and the new create** is not serialised against
  each other and is not tested.
- **No load or performance tests**, and no end-to-end test against a running server
  (the tests use MockMvc).
