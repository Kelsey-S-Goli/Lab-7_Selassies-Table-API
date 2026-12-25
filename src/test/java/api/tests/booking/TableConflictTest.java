package api.tests.booking;

import api.base.BaseTest;
import api.models.Reservation;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalTime;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;

/** Proves that one table cannot be given to two parties for the same sitting (two hours, per the API design note). */
@Feature("Table conflicts")
@Severity(SeverityLevel.BLOCKER)
@DisplayName("Table conflicts")
class TableConflictTest extends BaseTest {

    @Test
    @DisplayName("PROOF: a table already taken for the slot is refused with 409 and the first party keeps it")
    void aTakenTableIsRefused() {
        int tableId = newTable(TABLE_SEATS);
        int firstReservationId = reserveAndGetId(tableId, firstParty);

        assertError(reserve(tableId, newKey(), secondParty), RESERVE, 409);

        assertThat("reservations held for the table", reservationIdsFor(tableId, secondParty), contains(firstReservationId));
        assertReservation(api().get("/api/reservations/{id}", firstReservationId).then().statusCode(200), tableId, firstParty);
    }

    @Test
    @DisplayName("Ten parties asking for one table at the same moment: exactly one gets it")
    void simultaneousPartiesCannotShareATable() throws Exception {
        int tableId = newTable(TABLE_SEATS);
        List<Reservation> parties = IntStream.range(0, 10).mapToObj(i -> firstParty.forGuest("Party " + i)).toList();

        List<Response> responses = reserveSimultaneously(tableId, Stream.generate(BaseTest::newKey).limit(10).toList(), parties);

        assertThat("accepted", responses.stream().filter(r -> r.statusCode() == 201).toList(), hasSize(1));
        assertThat("refused", responses.stream().filter(r -> r.statusCode() == 409).toList(), hasSize(9));
        assertThat("reservations held for the table", reservationIdsFor(tableId, firstParty), hasSize(1));
    }

    @ParameterizedTest(name = "{0} minutes from an existing booking")
    @DisplayName("A booking that overlaps the two-hour sitting is refused")
    @ValueSource(ints = {-119, -1, 1, 119})
    void overlappingSittingsAreRefused(int minutes) {
        int tableId = newTable(TABLE_SEATS);
        reserveAndGetId(tableId, firstParty);

        assertError(reserve(tableId, newKey(), secondPartyArriving(minutes)), RESERVE, 409);
    }

    @ParameterizedTest(name = "{0} minutes from an existing booking")
    @DisplayName("A back-to-back sitting is accepted")
    @ValueSource(ints = {-120, 120})
    void backToBackSittingsAreAccepted(int minutes) {
        int tableId = newTable(TABLE_SEATS);
        reserveAndGetId(tableId, firstParty);

        reserve(tableId, newKey(), secondPartyArriving(minutes)).then().statusCode(201);
    }

    @Test
    @DisplayName("The same slot on another table, or another day, is not a conflict")
    void otherTablesAndDaysAreUnaffected() {
        int tableId = newTable(TABLE_SEATS);
        reserveAndGetId(tableId, firstParty);

        reserve(newTable(TABLE_SEATS), newKey(), secondParty).then().statusCode(201);
        reserve(tableId, newKey(), secondParty.onDate(date.plusDays(1))).then().statusCode(201);
    }

    @Test
    @DisplayName("A reservation made through the original endpoint also blocks the table")
    void reservationsFromTheOriginalEndpointCount() {
        int tableId = newTable(TABLE_SEATS);
        createReservation(firstParty.onTable(tableId)).then().statusCode(201);

        assertError(reserve(tableId, newKey(), secondParty), RESERVE, 409);
    }

    @Test
    @DisplayName("Cancelling a reservation frees the table")
    void cancellingFreesTheTable() {
        int tableId = newTable(TABLE_SEATS);
        int firstReservationId = reserveAndGetId(tableId, firstParty);
        api().delete("/api/reservations/{id}", firstReservationId).then().statusCode(204);

        reserve(tableId, newKey(), secondParty).then().statusCode(201);
    }

    private Reservation secondPartyArriving(int minutesAfterFirst) {
        return secondParty.atTime(LocalTime.parse(firstParty.time()).plusMinutes(minutesAfterFirst));
    }
}
