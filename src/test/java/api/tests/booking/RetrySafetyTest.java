package api.tests.booking;

import api.base.BaseTest;
import api.models.Reservation;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;

import static api.utils.Contract.conformsTo;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

/** Proves that repeating a create request never creates a second reservation. */
@Feature("Retry safety")
@Severity(SeverityLevel.BLOCKER)
@DisplayName("Retry safety")
class RetrySafetyTest extends BaseTest {

    @Test
    @DisplayName("PROOF: a repeated request returns the original reservation and creates no duplicate")
    void aRepeatedRequestCreatesNoDuplicate() {
        int tableId = newTable(TABLE_SEATS);
        String key = newKey();

        Response first = reserve(tableId, key, firstParty);
        first.then().statusCode(201).header(REPLAYED, nullValue());
        int id = first.path("id");

        for (int retry = 1; retry <= 3; retry++) {
            assertReservation(reserve(tableId, key, firstParty).then()
                    .statusCode(201)
                    .contentType(ContentType.JSON)
                    .header(REPLAYED, equalTo("true"))
                    .header("Location", equalTo(first.header("Location")))
                    .body(conformsTo(RESERVE, 201))
                    .body("id", equalTo(id)), tableId, firstParty);
        }

        assertThat("reservations held for the table", reservationIdsFor(tableId, firstParty), contains(id));
        api().get("/api/reservations/{id}/history", id).then().statusCode(200).body("type", contains("CREATED"));
    }

    @Test
    @DisplayName("Twenty copies of one request sent at the same moment create exactly one reservation")
    void simultaneousCopiesCreateOneReservation() throws Exception {
        int tableId = newTable(TABLE_SEATS);

        List<Response> responses = reserveSimultaneously(tableId,
                Collections.nCopies(20, newKey()), Collections.nCopies(20, firstParty));

        assertThat("status codes", responses.stream().map(Response::statusCode).distinct().toList(), contains(201));
        assertThat("distinct ids", responses.stream().map(r -> r.<Integer>path("id")).distinct().toList(), hasSize(1));
        assertThat("replays", responses.stream().filter(r -> "true".equals(r.header(REPLAYED))).toList(), hasSize(19));
        assertThat("reservations held for the table", reservationIdsFor(tableId, firstParty), hasSize(1));
    }

    @Test
    @DisplayName("Reusing a key for a different request is 422 and changes nothing")
    void refusesAReusedKey() {
        int tableId = newTable(TABLE_SEATS);
        String key = newKey();
        int id = reserve(tableId, key, firstParty).then().statusCode(201).extract().path("id");

        assertError(reserve(tableId, key, firstParty.withPartySize(3)), RESERVE, 422);

        assertThat(reservationIdsFor(tableId, firstParty), contains(id));
        api().get("/api/reservations/{id}", id).then().statusCode(200).body("partySize", equalTo(2));
    }

    @Test
    @DisplayName("A refused attempt does not use up its key: the same retry succeeds once the table is free")
    void aRefusedAttemptDoesNotUseUpItsKey() {
        int tableId = newTable(TABLE_SEATS);
        int blockingReservationId = reserveAndGetId(tableId, firstParty);
        String key = newKey();
        Reservation wanted = firstParty.forGuest("Kofi Mensah");
        assertError(reserve(tableId, key, wanted), RESERVE, 409);
        api().delete("/api/reservations/{id}", blockingReservationId).then().statusCode(204);

        Response retried = reserve(tableId, key, wanted);

        assertReservation(retried.then().statusCode(201).header(REPLAYED, nullValue()), tableId, wanted);
    }

    @Test
    @DisplayName("A request without an Idempotency-Key is 400 and reserves nothing")
    void refusesAMissingKey() {
        int tableId = newTable(TABLE_SEATS);

        assertError(api().body(firstParty).post("/api/tables/{tableId}/reservations", tableId),
                RESERVE, 400, IDEMPOTENCY_KEY);

        assertThat(reservationIdsFor(tableId, firstParty), empty());
    }

    @ParameterizedTest(name = "a key of {0} characters")
    @DisplayName("An empty or over-long Idempotency-Key is 400 and reserves nothing")
    @ValueSource(ints = {0, 101})
    void refusesAnInvalidKey(int length) {
        int tableId = newTable(TABLE_SEATS);

        assertError(reserve(tableId, "k".repeat(length), firstParty), RESERVE, 400, IDEMPOTENCY_KEY);

        assertThat(reservationIdsFor(tableId, firstParty), empty());
    }
}
