package api.tests.booking;

import api.base.BaseTest;
import api.models.InvalidInput;
import api.models.Reservation;
import api.utils.TestDataReader;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

import static api.utils.Contract.conformsTo;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

@Feature("Reserve a table")
@DisplayName("Reserve a table: POST /api/tables/{tableId}/reservations")
class ReserveTableTest extends BaseTest {

    @Test
    @DisplayName("A free table is reserved: 201, Location, full body, and readable afterwards")
    void reservesAFreeTable() {
        long table = newTable(4);
        Reservation booking = Reservation.valid();

        var created = reserve(table, newKey(), booking);

        int id = assertReservation(created.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .header(REPLAYED, nullValue())
                .body(conformsTo(RESERVE, 201)), table, booking).extract().path("id");
        created.then().header("Location", endsWith("/api/reservations/" + id));
        assertReservation(api().get(created.header("Location")).then().statusCode(200).body("id", equalTo(id)), table, booking);
    }

    static List<InvalidInput> invalidBookings() {
        return TestDataReader.readInvalid("reservations.json", "invalidForBooking");
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("Invalid input is 400, names the field and reserves nothing")
    @MethodSource("invalidBookings")
    void refusesInvalidInput(InvalidInput invalid) {
        long table = newTable(4);

        assertError(reserve(table, newKey(), invalid.applyTo(Reservation.valid())), RESERVE, 400, invalid.field());

        assertThat(reservationIdsFor(table, Reservation.valid()), empty());
    }

    @Test
    @DisplayName("A party that exactly fills the table is accepted")
    void acceptsAPartyThatFillsTheTable() {
        reserve(newTable(4), newKey(), Reservation.valid().forParty(4)).then().statusCode(201).body("partySize", equalTo(4));
    }

    @Test
    @DisplayName("An unknown table is 404")
    void refusesAnUnknownTable() {
        assertError(reserve(UNKNOWN_ID, newKey(), Reservation.valid()), RESERVE, 404)
                .body("message", containsString(String.valueOf(UNKNOWN_ID)));
    }
}
