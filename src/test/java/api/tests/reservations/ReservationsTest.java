package api.tests.reservations;

import api.base.BaseTest;
import api.models.InvalidInput;
import api.models.Reservation;
import api.utils.TestDataReader;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalTime;
import java.util.List;

import static api.utils.Contract.conformsTo;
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
class ReservationsTest extends BaseTest {

    @Test
    @DisplayName("GET lists every reservation, and ?date= narrows it to one day")
    void listsReservations() {
        int tableId = newTable(TABLE_SEATS);
        Reservation nextDay = firstParty.onDate(date.plusDays(1));
        int firstId = reserveAndGetId(tableId, firstParty);
        int nextDayId = reserveAndGetId(tableId, nextDay);

        api().get("/api/reservations").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/reservations", 200))
                .body("id", hasItems(firstId, nextDayId));

        api().queryParam("date", firstParty.date()).get("/api/reservations").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/reservations", 200))
                .body("date", everyItem(equalTo(firstParty.date())))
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
        int tableId = newTable(TABLE_SEATS);
        Reservation booking = firstParty.onTable(tableId);

        var created = createReservation(booking);

        int id = assertReservation(created.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .body(conformsTo("POST /api/reservations", 201)), tableId, booking).extract().path("id");
        created.then().header("Location", endsWith("/api/reservations/" + id));
        assertReservation(api().get(created.header("Location")).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/reservations/{id}", 200))
                .body("id", equalTo(id)), tableId, booking);
    }

    @Test
    @DisplayName("PUT changes a reservation")
    void updatesAReservation() {
        int tableId = newTable(TABLE_SEATS);
        int id = reserveAndGetId(tableId, firstParty);
        Reservation changed = firstParty.onTable(tableId).atTime(LocalTime.of(12, 30)).withPartySize(3).forGuest("Kofi Mensah");

        assertReservation(api().body(changed).put("/api/reservations/{id}", id).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("PUT /api/reservations/{id}", 200))
                .body("id", equalTo(id)), tableId, changed);

        assertReservation(api().get("/api/reservations/{id}", id).then().statusCode(200), tableId, changed);
    }

    @Test
    @DisplayName("DELETE cancels a reservation: 204 with no body, then 404")
    void cancelsAReservation() {
        int id = reserveAndGetId(newTable(TABLE_SEATS), firstParty);

        api().delete("/api/reservations/{id}", id).then().statusCode(204).body(emptyString());

        assertError(api().get("/api/reservations/{id}", id), "GET /api/reservations/{id}", 404);
    }

    static List<InvalidInput> invalidReservations() {
        return TestDataReader.readInvalid("reservations.json", "invalidForOriginalEndpoints");
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("POST and PUT refuse an invalid reservation and name the field")
    @MethodSource("invalidReservations")
    void refusesAnInvalidReservation(InvalidInput invalid) {
        int tableId = newTable(TABLE_SEATS);
        int id = reserveAndGetId(tableId, firstParty);
        String body = invalid.applyTo(firstParty.onTable(tableId));

        assertError(createReservation(body), "POST /api/reservations", 400, invalid.field());
        assertError(api().body(body).put("/api/reservations/{id}", id), "PUT /api/reservations/{id}", 400, invalid.field());
        assertReservation(api().get("/api/reservations/{id}", id).then().statusCode(200), tableId, firstParty);
    }

    @Test
    @DisplayName("POST and PUT for an unknown table are 404")
    void refusesAnUnknownTable() {
        int id = reserveAndGetId(newTable(TABLE_SEATS), firstParty);
        Reservation body = firstParty.onTable(UNKNOWN_ID);

        assertError(createReservation(body), "POST /api/reservations", 404);
        assertError(api().body(body).put("/api/reservations/{id}", id), "PUT /api/reservations/{id}", 404);
    }

    @ParameterizedTest(name = "{0} an unknown reservation is 404")
    @DisplayName("An unknown reservation is 404")
    @CsvSource({"GET", "PUT", "DELETE"})
    void unknownReservation(String method) {
        Reservation body = firstParty.onTable(newTable(TABLE_SEATS));

        assertError(api().body(body).request(method, "/api/reservations/{id}", UNKNOWN_ID),
                method + " /api/reservations/{id}", 404).body("message", containsString(String.valueOf(UNKNOWN_ID)));
    }

    @ParameterizedTest(name = "{0} with a non-numeric id is 400")
    @DisplayName("A non-numeric reservation id is 400")
    @CsvSource({"GET", "PUT", "DELETE"})
    void nonNumericId(String method) {
        Reservation body = firstParty.onTable(newTable(TABLE_SEATS));

        assertError(api().body(body).request(method, "/api/reservations/{id}", "abc"),
                method + " /api/reservations/{id}", 400, "id");
    }
}
