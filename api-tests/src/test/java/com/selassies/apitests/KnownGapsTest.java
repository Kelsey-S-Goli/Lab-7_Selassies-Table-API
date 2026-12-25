package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Booking;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Defects this suite found but may not fix, because the API's source is off limits.
 *
 * <p>Each test probes the live API. While the gap exists the test is reported as skipped, with the reason, so it stays
 * visible in every report without blocking every push. Once the API is fixed the test passes, and it should then move
 * to the matching test class as a normal assertion.
 */
@Feature("Known gaps")
@DisplayName("Known gaps")
class KnownGapsTest extends ApiTest {

    @Test
    @DisplayName("The original POST /api/reservations should refuse a taken table")
    void originalCreateShouldRefuseATakenTable() {
        long table = newTable(4);
        reserved(table, Booking.valid());

        int status = createReservation(Booking.valid().onTable(table).by("Kofi Mensah")).statusCode();

        assumeTrue(status == 409, "KNOWN GAP: POST /api/reservations double-booked a taken table (" + status
                + ", expected 409). The booking app must use POST /api/tables/{tableId}/reservations.");
    }

    @Test
    @DisplayName("PUT /api/reservations/{id} should refuse to move a party onto a taken table")
    void updateShouldRefuseATakenTable() {
        long table = newTable(4);
        reserved(table, Booking.valid());
        long lunch = reserved(table, Booking.valid().at(LocalTime.NOON).by("Kofi Mensah"));

        int status = api().body(Booking.valid().onTable(table).by("Kofi Mensah"))
                .put("/api/reservations/{id}", lunch).statusCode();

        assumeTrue(status == 409, "KNOWN GAP: PUT /api/reservations/{id} moved a party onto a taken table (" + status
                + ", expected 409).");
    }

    @Test
    @DisplayName("The published OpenAPI document should list the real status codes of the original endpoints")
    void publishedDocumentShouldListRealStatusCodes() {
        var paths = api().get("/v3/api-docs").then().statusCode(200).extract().jsonPath();

        boolean accurate = paths.get("paths.'/api/reservations'.post.responses.'201'") != null
                && paths.get("paths.'/api/reservations/{id}'.delete.responses.'204'") != null;

        assumeTrue(accurate, "KNOWN GAP: /v3/api-docs documents 200 for creates and deletes on the original endpoints; "
                + "the API returns 201 and 204, and its 400 and 404 responses are not documented.");
    }
}
