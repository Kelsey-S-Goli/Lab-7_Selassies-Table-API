package com.selassies.table.model;

import java.time.Instant;

/**
 * An immutable fact about a reservation: what happened, when, and the reservation as it was at that moment.
 * Published by the services and appended to the history log, so a disputed booking can always be reconstructed.
 */
public record ReservationEvent(Type type, Reservation snapshot, Instant at) {

    public enum Type { CREATED, UPDATED, CANCELLED }

    public static ReservationEvent of(Type type, Reservation snapshot) {
        return new ReservationEvent(type, snapshot, Instant.now());
    }
}
