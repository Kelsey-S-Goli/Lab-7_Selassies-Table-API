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

    private static final Reservation SECOND_PARTY = Reservation.secondParty();

    @Test
    @DisplayName("PROOF: a table already taken for the slot is refused with 409 and the first party keeps it")
    void aTakenTableIsRefused() {
        long table = newTable(4);
        int first = (int) reserved(table, Reservation.valid());

        assertError(reserve(table, newKey(), SECOND_PARTY), RESERVE, 409);

        assertThat("reservations held for the table", reservationIdsFor(table, SECOND_PARTY), contains(first));
        assertReservation(api().get("/api/reservations/{id}", first).then().statusCode(200), table, Reservation.valid());
    }

    @Test
    @DisplayName("Ten parties asking for one table at the same moment: exactly one gets it")
    void simultaneousPartiesCannotShareATable() throws Exception {
        long table = newTable(4);
        List<Reservation> parties = IntStream.range(0, 10).mapToObj(i -> Reservation.valid().by("Party " + i)).toList();

        List<Response> responses = reserveSimultaneously(table, Stream.generate(BaseTest::newKey).limit(10).toList(), parties);

        assertThat("accepted", responses.stream().filter(r -> r.statusCode() == 201).toList(), hasSize(1));
        assertThat("refused", responses.stream().filter(r -> r.statusCode() == 409).toList(), hasSize(9));
        assertThat("reservations held for the table", reservationIdsFor(table, Reservation.valid()), hasSize(1));
    }

    @ParameterizedTest(name = "{0} minutes from an existing booking")
    @DisplayName("A booking that overlaps the two-hour sitting is refused")
    @ValueSource(ints = {-119, -1, 1, 119})
    void overlappingSittingsAreRefused(int minutes) {
        long table = newTable(4);
        reserved(table, Reservation.valid());

        assertError(reserve(table, newKey(), SECOND_PARTY.at(LocalTime.parse(Reservation.valid().time()).plusMinutes(minutes))), RESERVE, 409);
    }

    @ParameterizedTest(name = "{0} minutes from an existing booking")
    @DisplayName("A back-to-back sitting is accepted")
    @ValueSource(ints = {-120, 120})
    void backToBackSittingsAreAccepted(int minutes) {
        long table = newTable(4);
        reserved(table, Reservation.valid());

        reserve(table, newKey(), SECOND_PARTY.at(LocalTime.parse(Reservation.valid().time()).plusMinutes(minutes))).then().statusCode(201);
    }

    @Test
    @DisplayName("The same slot on another table, or another day, is not a conflict")
    void otherTablesAndDaysAreUnaffected() {
        long table = newTable(4);
        reserved(table, Reservation.valid());

        reserve(newTable(4), newKey(), SECOND_PARTY).then().statusCode(201);
        reserve(table, newKey(), SECOND_PARTY.on(Reservation.DATE.plusDays(1))).then().statusCode(201);
    }

    @Test
    @DisplayName("A reservation made through the original endpoint also blocks the table")
    void reservationsFromTheOriginalEndpointCount() {
        long table = newTable(4);
        createReservation(Reservation.valid().onTable(table)).then().statusCode(201);

        assertError(reserve(table, newKey(), SECOND_PARTY), RESERVE, 409);
    }

    @Test
    @DisplayName("Cancelling a reservation frees the table")
    void cancellingFreesTheTable() {
        long table = newTable(4);
        long first = reserved(table, Reservation.valid());
        api().delete("/api/reservations/{id}", first).then().statusCode(204);

        reserve(table, newKey(), SECOND_PARTY).then().statusCode(201);
    }
}
