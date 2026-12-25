package api.models;

import api.utils.TestDataReader;

import java.time.LocalDate;
import java.time.LocalTime;

/** The body of a reservation request. Start from {@link #valid()} and change only what the test is about. */
public record Reservation(Long tableId, String date, String time, Integer partySize, String guestName, String phone) {

    /** Relative to today, so the suite never expires. */
    public static final LocalDate DATE = LocalDate.now().plusDays(30);

    public static Reservation valid() { return read("valid"); }

    /** A different guest who wants the same slot. */
    public static Reservation secondParty() { return read("secondParty"); }

    /** Only the original /api/reservations endpoints take the table in the body; the new one takes it in the path. */
    public Reservation onTable(long id) { return new Reservation(id, date, time, partySize, guestName, phone); }

    public Reservation on(LocalDate value) {
        return new Reservation(tableId, value.toString(), time, partySize, guestName, phone);
    }

    public Reservation at(LocalTime value) {
        return new Reservation(tableId, date, value.toString(), partySize, guestName, phone);
    }

    public Reservation forParty(int value) { return new Reservation(tableId, date, time, value, guestName, phone); }

    public Reservation by(String value) { return new Reservation(tableId, date, time, partySize, value, phone); }

    private static Reservation read(String entry) {
        return TestDataReader.readAs("reservations.json", entry, Reservation.class).on(DATE);
    }
}
