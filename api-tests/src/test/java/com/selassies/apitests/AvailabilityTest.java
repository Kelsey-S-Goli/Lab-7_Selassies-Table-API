package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Booking;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static com.selassies.apitests.support.Contract.conformsTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

@Feature("Availability")
@DisplayName("Availability: GET /api/tables/availability")
class AvailabilityTest extends ApiTest {

    private static final String AVAILABILITY = "GET /api/tables/availability";

    @Test
    @DisplayName("Lists only tables that are free and big enough")
    void listsOnlyFreeTablesThatFit() {
        int free = (int) newTable(4);
        int taken = (int) newTable(4);
        int tooSmall = (int) newTable(2);
        Booking booking = Booking.valid().forParty(4);
        reserved(taken, booking);

        api().queryParam("date", booking.date()).queryParam("time", booking.time()).queryParam("partySize", 4)
                .get("/api/tables/availability").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo(AVAILABILITY, 200))
                .body("id", hasItem(free))
                .body("id", not(hasItem(taken)))
                .body("id", not(hasItem(tooSmall)));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @DisplayName("A missing or invalid parameter is 400 and is named")
    @CsvSource({"date,", "date, tomorrow", "time,", "time, 7pm", "partySize, 0", "partySize, 21", "partySize, many"})
    void refusesInvalidParameters(String parameter, String value) {
        Map<String, String> query = new HashMap<>(Map.of("date", Booking.valid().date(), "time", "19:00", "partySize", "2"));
        if (value == null) {
            query.remove(parameter);
        } else {
            query.put(parameter, value);
        }

        assertError(api().queryParams(query).get("/api/tables/availability"), AVAILABILITY, 400, parameter);
    }
}
