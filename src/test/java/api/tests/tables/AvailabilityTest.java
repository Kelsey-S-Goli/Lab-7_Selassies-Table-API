package api.tests.tables;

import api.base.BaseTest;
import api.models.Reservation;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static api.utils.Contract.conformsTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

@Feature("Availability")
@DisplayName("Availability: GET /api/tables/availability")
class AvailabilityTest extends BaseTest {

    private static final String AVAILABILITY = "GET /api/tables/availability";

    @Test
    @DisplayName("Lists only tables that are free and big enough")
    void listsOnlyFreeTablesThatFit() {
        int freeTableId = newTable(TABLE_SEATS);
        int takenTableId = newTable(TABLE_SEATS);
        int tooSmallTableId = newTable(TABLE_SEATS - 1);
        Reservation booking = firstParty.withPartySize(TABLE_SEATS);
        reserveAndGetId(takenTableId, booking);

        api().queryParam("date", booking.date()).queryParam("time", booking.time()).queryParam("partySize", booking.partySize())
                .get("/api/tables/availability").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo(AVAILABILITY, 200))
                .body("id", hasItem(freeTableId))
                .body("id", not(hasItem(takenTableId)))
                .body("id", not(hasItem(tooSmallTableId)));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @DisplayName("A missing or invalid parameter is 400 and is named")
    @CsvSource({"date,", "date, tomorrow", "time,", "time, 7pm", "partySize, 0", "partySize, 21", "partySize, many"})
    void refusesInvalidParameters(String parameter, String value) {
        Map<String, String> query = new HashMap<>(Map.of("date", firstParty.date(),
                "time", firstParty.time(), "partySize", String.valueOf(firstParty.partySize())));
        if (value == null) {
            query.remove(parameter);
        } else {
            query.put(parameter, value);
        }

        assertError(api().queryParams(query).get("/api/tables/availability"), AVAILABILITY, 400, parameter);
    }
}
