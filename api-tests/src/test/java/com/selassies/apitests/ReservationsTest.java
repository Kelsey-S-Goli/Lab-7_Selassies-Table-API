package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Booking;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalTime;
import java.util.stream.Stream;

import static com.selassies.apitests.support.Contract.conformsTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;

/** The five original reservation endpoints, which the booking app still depends on. */
@Feature("Reservations")
@DisplayName("Reservations: /api/reservations")
class ReservationsTest extends ApiTest {

    @Test
    @DisplayName("GET lists every reservation, and ?date= narrows it to one day")
    void listsReservations() {
        long table = newTable(4);
        Booking first = Booking.valid();
        Booking nextDay = first.on(Booking.DATE.plusDays(1));
        int firstId = (int) reserved(table, first);
        int nextDayId = (int) reserved(table, nextDay);

        api().get("/api/reservations").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/reservations", 200))
                .body("id", hasItems(firstId, nextDayId));

        api().queryParam("date", first.date()).get("/api/reservations").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/reservations", 200))
                .body("date", everyItem(equalTo(first.date())))
                .body("id", hasItem(firstId))
                .body("id", not(hasItem(nextDayId)));
    }

    @Test
    @DisplayName("GET with a malformed date is 400")
    void refusesAMalformedDateFilter() {
        assertError(api().queryParam("date", "tomorrow").get("/api/reservations"), "GET /api/reservations", 400, "date");
    }

    @Test
    @DisplayName("POST creates a reservation and returns its Location, which can be read back")
    void createsAReservation() {
        long table = newTable(4);
        Booking booking = Booking.valid().onTable(table);

        var created = createReservation(booking);

        int id = assertReservation(created.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .body(conformsTo("POST /api/reservations", 201)), table, booking).extract().path("id");
        created.then().header("Location", endsWith("/api/reservations/" + id));
        assertReservation(api().get(created.header("Location")).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/reservations/{id}", 200))
                .body("id", equalTo(id)), table, booking);
    }

    @Test
    @DisplayName("PUT changes a reservation")
    void updatesAReservation() {
        long table = newTable(4);
        long id = reserved(table, Booking.valid());
        Booking changed = Booking.valid().onTable(table).at(LocalTime.of(12, 30)).forParty(3).by("Kofi Mensah");

        assertReservation(api().body(changed).put("/api/reservations/{id}", id).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("PUT /api/reservations/{id}", 200))
                .body("id", equalTo((int) id)), table, changed);

        assertReservation(api().get("/api/reservations/{id}", id).then().statusCode(200), table, changed);
    }

    @Test
    @DisplayName("DELETE cancels a reservation: 204 with no body, then 404")
    void cancelsAReservation() {
        long id = reserved(newTable(4), Booking.valid());

        api().delete("/api/reservations/{id}", id).then().statusCode(204).body(emptyString());

        assertError(api().get("/api/reservations/{id}", id), "GET /api/reservations/{id}", 404);
    }

    static Stream<Arguments> invalidReservations() {
        Booking valid = Booking.valid();
        return Stream.of(
                Arguments.of("date", valid.withDate(null)),
                Arguments.of("date", valid.withDate("15-01-2027")),
                Arguments.of("time", valid.withTime(null)),
                Arguments.of("partySize", valid.forParty(0)),
                Arguments.of("guestName", valid.by(" ")),
                Arguments.of("phone", valid.withPhone("")));
    }

    @ParameterizedTest(name = "{0} in {1}")
    @DisplayName("POST and PUT refuse an invalid reservation and name the field")
    @MethodSource("invalidReservations")
    void refusesAnInvalidReservation(String field, Booking invalid) {
        long table = newTable(4);
        long id = reserved(table, Booking.valid());
        Booking body = invalid.onTable(table);

        assertError(createReservation(body), "POST /api/reservations", 400, field);
        assertError(api().body(body).put("/api/reservations/{id}", id), "PUT /api/reservations/{id}", 400, field);
        assertReservation(api().get("/api/reservations/{id}", id).then().statusCode(200), table, Booking.valid());
    }

    @Test
    @DisplayName("POST and PUT without a tableId are 400")
    void refusesAMissingTableId() {
        long id = reserved(newTable(4), Booking.valid());

        assertError(createReservation(Booking.valid()), "POST /api/reservations", 400, "tableId");
        assertError(api().body(Booking.valid()).put("/api/reservations/{id}", id),
                "PUT /api/reservations/{id}", 400, "tableId");
    }

    @Test
    @DisplayName("POST and PUT for an unknown table are 404")
    void refusesAnUnknownTable() {
        long id = reserved(newTable(4), Booking.valid());
        Booking body = Booking.valid().onTable(UNKNOWN_ID);

        assertError(createReservation(body), "POST /api/reservations", 404);
        assertError(api().body(body).put("/api/reservations/{id}", id), "PUT /api/reservations/{id}", 404);
    }

    @ParameterizedTest(name = "{0} an unknown reservation is 404")
    @DisplayName("An unknown reservation is 404")
    @CsvSource({"GET", "PUT", "DELETE"})
    void unknownReservation(String method) {
        Booking body = Booking.valid().onTable(newTable(4));

        assertError(api().body(body).request(method, "/api/reservations/{id}", UNKNOWN_ID),
                method + " /api/reservations/{id}", 404).body("message", containsString(String.valueOf(UNKNOWN_ID)));
    }

    @ParameterizedTest(name = "{0} with a non-numeric id is 400")
    @DisplayName("A non-numeric reservation id is 400")
    @CsvSource({"GET", "PUT", "DELETE"})
    void nonNumericId(String method) {
        Booking body = Booking.valid().onTable(newTable(4));

        assertError(api().body(body).request(method, "/api/reservations/{id}", "abc"),
                method + " /api/reservations/{id}", 400, "id");
    }
}
