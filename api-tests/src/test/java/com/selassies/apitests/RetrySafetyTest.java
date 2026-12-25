package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Booking;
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

import static com.selassies.apitests.support.Contract.conformsTo;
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
class RetrySafetyTest extends ApiTest {

    @Test
    @DisplayName("PROOF: a repeated request returns the original reservation and creates no duplicate")
    void aRepeatedRequestCreatesNoDuplicate() {
        long table = newTable(4);
        String key = newKey();
        Booking booking = Booking.valid();

        Response first = reserve(table, key, booking);
        first.then().statusCode(201).header(REPLAYED, nullValue());
        int id = first.path("id");

        for (int retry = 1; retry <= 3; retry++) {
            assertReservation(reserve(table, key, booking).then()
                    .statusCode(201)
                    .contentType(ContentType.JSON)
                    .header(REPLAYED, equalTo("true"))
                    .header("Location", equalTo(first.header("Location")))
                    .body(conformsTo(RESERVE, 201))
                    .body("id", equalTo(id)), table, booking);
        }

        assertThat("reservations held for the table", reservationIdsFor(table, booking), contains(id));
        api().get("/api/reservations/{id}/history", id).then().statusCode(200).body("type", contains("CREATED"));
    }

    @Test
    @DisplayName("Twenty copies of one request sent at the same moment create exactly one reservation")
    void simultaneousCopiesCreateOneReservation() throws Exception {
        long table = newTable(4);
        Booking booking = Booking.valid();

        List<Response> responses = reserveSimultaneously(table,
                Collections.nCopies(20, newKey()), Collections.nCopies(20, booking));

        assertThat("status codes", responses.stream().map(Response::statusCode).distinct().toList(), contains(201));
        assertThat("distinct ids", responses.stream().map(r -> r.<Integer>path("id")).distinct().toList(), hasSize(1));
        assertThat("replays", responses.stream().filter(r -> "true".equals(r.header(REPLAYED))).toList(), hasSize(19));
        assertThat("reservations held for the table", reservationIdsFor(table, booking), hasSize(1));
    }

    @Test
    @DisplayName("Reusing a key for a different request is 422 and changes nothing")
    void refusesAReusedKey() {
        long table = newTable(4);
        String key = newKey();
        int id = reserve(table, key, Booking.valid()).then().statusCode(201).extract().path("id");

        assertError(reserve(table, key, Booking.valid().forParty(3)), RESERVE, 422);

        assertThat(reservationIdsFor(table, Booking.valid()), contains(id));
        api().get("/api/reservations/{id}", id).then().statusCode(200).body("partySize", equalTo(2));
    }

    @Test
    @DisplayName("A refused attempt does not use up its key: the same retry succeeds once the table is free")
    void aRefusedAttemptDoesNotUseUpItsKey() {
        long table = newTable(4);
        long blocker = reserved(table, Booking.valid());
        String key = newKey();
        Booking wanted = Booking.valid().by("Kofi Mensah");
        assertError(reserve(table, key, wanted), RESERVE, 409);
        api().delete("/api/reservations/{id}", blocker).then().statusCode(204);

        Response retried = reserve(table, key, wanted);

        assertReservation(retried.then().statusCode(201).header(REPLAYED, nullValue()), table, wanted);
    }

    @Test
    @DisplayName("A request without an Idempotency-Key is 400 and reserves nothing")
    void refusesAMissingKey() {
        long table = newTable(4);

        assertError(api().body(Booking.valid()).post("/api/tables/{tableId}/reservations", table),
                RESERVE, 400, IDEMPOTENCY_KEY);

        assertThat(reservationIdsFor(table, Booking.valid()), empty());
    }

    @ParameterizedTest(name = "a key of {0} characters")
    @DisplayName("An empty or over-long Idempotency-Key is 400 and reserves nothing")
    @ValueSource(ints = {0, 101})
    void refusesAnInvalidKey(int length) {
        long table = newTable(4);

        assertError(reserve(table, "k".repeat(length), Booking.valid()), RESERVE, 400, IDEMPOTENCY_KEY);

        assertThat(reservationIdsFor(table, Booking.valid()), empty());
    }
}
