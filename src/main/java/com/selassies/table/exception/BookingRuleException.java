package com.selassies.table.exception;

/**
 * A booking request that is well formed but breaks a booking rule. The reason says which rule; the global
 * exception handler maps each reason to its status code (SLOT_TAKEN 409, KEY_REUSED 422, INVALID_FIELD 400).
 */
public class BookingRuleException extends RuntimeException {

    public enum Reason {
        /** The table already has a reservation whose sitting overlaps the requested slot. */
        SLOT_TAKEN,
        /** An Idempotency-Key was sent again with a different request body. */
        KEY_REUSED,
        /** One named field breaks a business rule (for example a party larger than the table). */
        INVALID_FIELD
    }

    private final Reason reason;
    private final String field;

    private BookingRuleException(Reason reason, String field, String message) {
        super(message);
        this.reason = reason;
        this.field = field;
    }

    public static BookingRuleException slotTaken(String message) {
        return new BookingRuleException(Reason.SLOT_TAKEN, null, message);
    }

    public static BookingRuleException keyReused(String message) {
        return new BookingRuleException(Reason.KEY_REUSED, null, message);
    }

    public static BookingRuleException invalidField(String field, String message) {
        return new BookingRuleException(Reason.INVALID_FIELD, field, message);
    }

    public Reason getReason() { return reason; }

    /** The offending field for INVALID_FIELD, otherwise null. */
    public String getField() { return field; }
}
