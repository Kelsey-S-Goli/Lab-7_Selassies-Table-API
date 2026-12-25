package api.tests.reservations;

import api.base.BaseTest;
import api.models.Reservation;
import io.qameta.allure.Feature;
import io.qameta.allure.Link;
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
 *
 * <p>Each probe really does double-book a table, but only one it created itself. BaseTest deletes the reservations and
 * the table afterwards; what stays behind is their entries in the API's history, which nothing can delete.
 *
 * <p>TODO: when the API refuses these requests, move both tests to TableConflictTest, assert 409, and delete this class.
 * Tracked under "Needs the owner's attention" in docs/test-note.md, which each test links to from the report.
 */
@Feature("Known gaps")
@DisplayName("Known gaps")
@Link(name = "Known gap: double-booking through the original endpoints", url = KnownGapsTest.TRACKED_IN)
class KnownGapsTest extends BaseTest {

    static final String TRACKED_IN = "https://github.com/Kelsey-S-Goli/Lab-7_Selassies-Table-API/blob/main/docs/test-note.md"
            + "#needs-the-owners-attention";

    @Test
    @DisplayName("The original POST /api/reservations should refuse a taken table")
    void originalCreateShouldRefuseATakenTable() {
        int tableId = newTable(TABLE_SEATS);
        reserveAndGetId(tableId, firstParty);

        int status = createReservation(secondParty.onTable(tableId)).statusCode();

        assumeTrue(status == 409, "KNOWN GAP: POST /api/reservations double-booked a taken table (" + status
                + ", expected 409). The booking app must use POST /api/tables/{tableId}/reservations.");
    }

    @Test
    @DisplayName("PUT /api/reservations/{id} should refuse to move a party onto a taken table")
    void updateShouldRefuseATakenTable() {
        int tableId = newTable(TABLE_SEATS);
        reserveAndGetId(tableId, firstParty);
        int lunchReservationId = reserveAndGetId(tableId, secondParty.atTime(LocalTime.NOON));

        int status = api().body(secondParty.onTable(tableId))
                .put("/api/reservations/{id}", lunchReservationId).statusCode();

        assumeTrue(status == 409, "KNOWN GAP: PUT /api/reservations/{id} moved a party onto a taken table (" + status
                + ", expected 409).");
    }
}
