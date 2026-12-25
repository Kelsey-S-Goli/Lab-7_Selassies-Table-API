package com.selassies.table.dto;

import java.time.Instant;

/** One entry of a reservation's history: what happened, when, and the reservation as it was then. */
public record ReservationEventResponse(String type, Instant at, ReservationResponse reservation) {
}
