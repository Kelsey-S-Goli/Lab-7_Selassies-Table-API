package api.models;

import api.utils.TestDataReader;

import java.time.LocalDate;
import java.time.LocalTime;

/** The body of a reservation request. Start from {@link #valid} and change only what the test is about. */
public record Reservation(Integer tableId, String date, String time, Integer partySize, String guestName, String phone) {

    public static Reservation valid(LocalDate date) { return read("valid").onDate(date); }

    /** A different guest who wants the same slot. */
    public static Reservation secondParty(LocalDate date) { return read("secondParty").onDate(date); }

    /** Only the original /api/reservations endpoints take the table in the body; the new one takes it in the path. */
    public Reservation onTable(int id) { return new Reservation(id, date, time, partySize, guestName, phone); }

    public Reservation onDate(LocalDate value) {
        return new Reservation(tableId, value.toString(), time, partySize, guestName, phone);
    }

    public Reservation atTime(LocalTime value) {
        return new Reservation(tableId, date, value.toString(), partySize, guestName, phone);
    }

    public Reservation withPartySize(int value) { return new Reservation(tableId, date, time, value, guestName, phone); }

    public Reservation forGuest(String value) { return new Reservation(tableId, date, time, partySize, value, phone); }

    private static Reservation read(String entry) {
        return TestDataReader.readAs("reservations.json", entry, Reservation.class);
    }
}
