package api.tests.reservations;

import api.base.BaseTest;
import api.models.Reservation;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static api.utils.Contract.conformsTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.equalTo;

@Feature("Reservation history")
@DisplayName("Reservation history: GET /api/reservations/{id}/history")
class ReservationHistoryTest extends BaseTest {

    private static final String HISTORY = "GET /api/reservations/{id}/history";

    @Test
    @DisplayName("Records create, update and cancel in order, and survives the cancellation")
    void survivesCancellation() {
        int tableId = newTable(TABLE_SEATS);
        int id = reserveAndGetId(tableId, firstParty);
        api().body(firstParty.onTable(tableId).withPartySize(3)).put("/api/reservations/{id}", id).then().statusCode(200);
        api().delete("/api/reservations/{id}", id).then().statusCode(204);

        api().get("/api/reservations/{id}/history", id).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo(HISTORY, 200))
                .body("type", contains("CREATED", "UPDATED", "CANCELLED"))
                .body("reservation.id", everyItem(equalTo(id)))
                .body("reservation.partySize", contains(2, 3, 3));
    }

    @Test
    @DisplayName("An unknown reservation is 404")
    void unknownReservation() {
        assertError(api().get("/api/reservations/{id}/history", UNKNOWN_ID), HISTORY, 404);
    }

    @Test
    @DisplayName("A non-numeric id is 400")
    void nonNumericId() {
        assertError(api().get("/api/reservations/{id}/history", "abc"), HISTORY, 400, "id");
    }
}
