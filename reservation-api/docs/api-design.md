# API Design Note: Reserve a Table

One page, written before the build, for the design check-in.

## Resource model

| Resource | What it is |
| --- | --- |
| **Reservation** (existing) | A table held for a party on a date and time. Lives at `/api/reservations/{id}`. |
| **Reservation history** (new) | An append-only list of events (`CREATED`, `UPDATED`, `CANCELLED`), each with a full snapshot of the reservation at that moment. It is never edited or deleted. |
| **Idempotency record** (internal) | Maps an `Idempotency-Key` to the request it came with and the reservation it produced. It is not exposed as a resource. |

A table is **taken** for a slot when it already has a reservation on the same date whose
sitting overlaps the requested time. A sitting lasts `reservations.sitting-duration`
(default 2 hours). For example, a 19:00 booking blocks 17:01–20:59 on that table.

## New endpoints (the existing ten are untouched)

| Verb | URI | Purpose |
| --- | --- | --- |
| `POST` | `/api/tables/{tableId}/reservations` | Reserve a table, safe to retry. Requires the `Idempotency-Key` header. |
| `GET` | `/api/tables/availability?date=&time=&partySize=` | Tables that are free and big enough for that slot (the improvement). |
| `GET` | `/api/reservations/{id}/history` | The audit trail for one reservation, still served after it has been cancelled. |

The table goes in the path because the diner picks a table first. That makes "unknown table"
a plain 404 on the URI. The created reservation is the same resource the app already reads,
so `Location` points at `/api/reservations/{id}`.

## Status codes

| Situation | Status | Body |
| --- | --- | --- |
| Reservation created | **201** + `Location: /api/reservations/{id}` | `ReservationResponse` |
| Same key, same body (a retry) | **201**, same `Location`, same body, plus `Idempotent-Replayed: true` | the original `ReservationResponse` |
| Table already taken for that slot | **409** | `ApiError` |
| Same key, *different* body (key reused by mistake) | **422** | `ApiError` |
| Unknown table, or unknown reservation on `/history` | **404** | `ApiError` |
| Invalid body, missing or oversized `Idempotency-Key`, malformed date, party larger than the table | **400** | `ApiError` with `fields` |

`ApiError` is the shape the API already uses:
`{timestamp, status, error, message, fields:{name: problem}}`.

## What happens when the same request arrives twice

The client generates a UUID for each *booking attempt* and sends it as `Idempotency-Key`. It
sends the same key on every retry of that attempt.

1. **First arrival.** The service validates the request, checks that the slot is free, saves
   the reservation and stores `key → (request fingerprint, reservation snapshot)` in a single
   atomic step. Response: **201**.
2. **Second arrival with the same key and the same body.** The service finds the key and
   returns the stored reservation. It does not save again or re-check the slot. Response:
   **201** with the identical body and `Location`, plus `Idempotent-Replayed: true`. Only
   one reservation exists.
3. **Same key with a different body.** The client has a bug. The service does not guess which
   request is right. Response: **422**, and nothing is created.
4. **First attempt failed (404, 409 or 400).** Nothing is stored against the key, so a retry is
   evaluated afresh. If the slot has since freed up, the retry may succeed. It still cannot
   create a duplicate.
5. **Two requests with the same key at the same moment.** The check-and-save step is
   serialised in the service, so the second request sees the first one's record and replays it.

The key lookup and the conflict detection both live in the service layer. The controller only
maps HTTP to and from DTOs.
