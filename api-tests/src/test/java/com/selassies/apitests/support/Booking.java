package com.selassies.apitests.support;

import java.time.LocalDate;
import java.time.LocalTime;

/** The body of a reservation request. Start from {@link #valid()} and change only what the test is about. */
public record Booking(Long tableId, String date, String time, Integer partySize, String guestName, String phone) {

    /** Relative to today, so the suite never expires. */
    public static final LocalDate DATE = LocalDate.now().plusDays(30);
    public static final LocalTime TIME = LocalTime.of(19, 0);

    public static Booking valid() {
        return new Booking(null, DATE.toString(), TIME.toString(), 2, "Ama Owusu", "0244000111");
    }

    /** Only the original /api/reservations endpoints take the table in the body; the new one takes it in the path. */
    public Booking onTable(long id) { return new Booking(id, date, time, partySize, guestName, phone); }

    public Booking on(LocalDate newDate) { return withDate(newDate.toString()); }

    public Booking at(LocalTime newTime) { return withTime(newTime.toString()); }

    public Booking withDate(String value) { return new Booking(tableId, value, time, partySize, guestName, phone); }

    public Booking withTime(String value) { return new Booking(tableId, date, value, partySize, guestName, phone); }

    public Booking forParty(Integer value) { return new Booking(tableId, date, time, value, guestName, phone); }

    public Booking by(String value) { return new Booking(tableId, date, time, partySize, value, phone); }

    public Booking withPhone(String value) { return new Booking(tableId, date, time, partySize, guestName, value); }
}
