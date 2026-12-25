package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Booking;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalDate;
import java.util.stream.Stream;

import static com.selassies.apitests.support.Contract.conformsTo;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

@Feature("Reserve a table")
@DisplayName("Reserve a table: POST /api/tables/{tableId}/reservations")
class ReserveTableTest extends ApiTest {

    @Test
    @DisplayName("A free table is reserved: 201, Location, full body, and readable afterwards")
    void reservesAFreeTable() {
        long table = newTable(4);
        Booking booking = Booking.valid();

        var created = reserve(table, newKey(), booking);

        int id = assertReservation(created.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .header(REPLAYED, nullValue())
                .body(conformsTo(RESERVE, 201)), table, booking).extract().path("id");
        created.then().header("Location", endsWith("/api/reservations/" + id));
        assertReservation(api().get(created.header("Location")).then().statusCode(200).body("id", equalTo(id)), table, booking);
    }

    static Stream<Arguments> invalidBookings() {
        Booking valid = Booking.valid();
        return Stream.of(
                Arguments.of("date", "missing", valid.withDate(null)),
                Arguments.of("date", "in the past", valid.on(LocalDate.now().minusDays(2))),
                Arguments.of("date", "malformed", valid.withDate("15-01-2027")),
                Arguments.of("time", "missing", valid.withTime(null)),
                Arguments.of("time", "malformed", valid.withTime("7pm")),
                Arguments.of("partySize", "zero", valid.forParty(0)),
                Arguments.of("partySize", "above the limit of 20", valid.forParty(21)),
                Arguments.of("partySize", "larger than the table", valid.forParty(5)),
                Arguments.of("guestName", "blank", valid.by(" ")),
                Arguments.of("guestName", "over 100 characters", valid.by("a".repeat(101))),
                Arguments.of("phone", "not a phone number", valid.withPhone("call me")));
    }

    @ParameterizedTest(name = "{0} {1}")
    @DisplayName("Invalid input is 400, names the field and reserves nothing")
    @MethodSource("invalidBookings")
    void refusesInvalidInput(String field, String problem, Booking invalid) {
        long table = newTable(4);

        assertError(reserve(table, newKey(), invalid), RESERVE, 400, field);

        assertThat(reservationIdsFor(table, Booking.valid()), empty());
    }

    @Test
    @DisplayName("A party that exactly fills the table is accepted")
    void acceptsAPartyThatFillsTheTable() {
        reserve(newTable(4), newKey(), Booking.valid().forParty(4)).then().statusCode(201).body("partySize", equalTo(4));
    }

    @Test
    @DisplayName("An unknown table is 404")
    void refusesAnUnknownTable() {
        assertError(reserve(UNKNOWN_ID, newKey(), Booking.valid()), RESERVE, 404)
                .body("message", containsString(String.valueOf(UNKNOWN_ID)));
    }
}
