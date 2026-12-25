package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The contract for the reserve-a-table feature.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BODY = """
            {"date":"2027-01-15","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    private ResultActions reserve(long tableId, String key, String body) throws Exception {
        var request = post("/api/tables/{tableId}/reservations", tableId)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mockMvc.perform(request);
    }

    // --- happy path -------------------------------------------------------------------------------------

    @Test
    void reservesATable() throws Exception {
        reserve(3, "key-1", BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/reservations/3")))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.tableId").value(3))
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"));

        mockMvc.perform(get("/api/reservations/3")).andExpect(status().isOk());
    }

    // --- retry safety -----------------------------------------------------------------------------------

    @Test
    void retryWithTheSameKeyDoesNotCreateADuplicate() throws Exception {
        reserve(3, "retry-key", BODY).andExpect(status().isCreated());

        reserve(3, "retry-key", BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/reservations/3")))
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(get("/api/reservations").param("date", "2027-01-15"))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/reservations/3/history"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void reusingAKeyForADifferentRequestIsRejected() throws Exception {
        reserve(3, "same-key", BODY).andExpect(status().isCreated());

        reserve(3, "same-key", BODY.replace("\"partySize\":3", "\"partySize\":4"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422));

        mockMvc.perform(get("/api/reservations").param("date", "2027-01-15"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    // --- error paths ------------------------------------------------------------------------------------

    @Test
    void aTakenTableReturnsConflict() throws Exception {
        reserve(3, "first", BODY).andExpect(status().isCreated());

        reserve(3, "second", BODY.replace("19:30", "20:30").replace("Yaa Boateng", "Kwame Asante"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void theSameTableIsFreeOnceTheSittingHasEnded() throws Exception {
        reserve(3, "first", BODY).andExpect(status().isCreated());
        reserve(3, "second", BODY.replace("19:30", "21:30")).andExpect(status().isCreated());
    }

    @Test
    void anUnknownTableReturnsNotFound() throws Exception {
        reserve(99, "key", BODY).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidInputReturnsFieldErrors() throws Exception {
        reserve(3, "key", "{\"time\":\"19:30\",\"partySize\":0,\"guestName\":\"\",\"phone\":\"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists())
                .andExpect(jsonPath("$.fields.partySize").exists())
                .andExpect(jsonPath("$.fields.guestName").exists())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void aPastDateIsRejected() throws Exception {
        reserve(3, "key", BODY.replace("2027-01-15", "2020-01-15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void aMalformedDateNamesTheField() throws Exception {
        reserve(3, "key", BODY.replace("2027-01-15", "15/01/2027"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void aMissingIdempotencyKeyIsRejected() throws Exception {
        reserve(3, null, BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void aBlankIdempotencyKeyIsRejected() throws Exception {
        reserve(3, " ", BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void aPartyTooLargeForTheTableIsRejected() throws Exception {
        reserve(1, "key", BODY) // table 1 seats 2, the party is 3
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    // --- availability (improvement) ---------------------------------------------------------------------

    @Test
    void availabilityListsOnlyFreeTablesThatFitTheParty() throws Exception {
        reserve(3, "key", BODY).andExpect(status().isCreated());

        mockMvc.perform(get("/api/tables/availability")
                        .param("date", "2027-01-15").param("time", "20:00").param("partySize", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(2, 4)));
    }

    @Test
    void availabilityRejectsBadParameters() throws Exception {
        mockMvc.perform(get("/api/tables/availability").param("time", "20:00").param("partySize", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
        mockMvc.perform(get("/api/tables/availability")
                        .param("date", "2027-01-15").param("time", "20:00").param("partySize", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
        mockMvc.perform(get("/api/tables/availability")
                        .param("date", "not-a-date").param("time", "20:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    // --- history ----------------------------------------------------------------------------------------

    @Test
    void historySurvivesUpdateAndCancellation() throws Exception {
        reserve(3, "key", BODY).andExpect(status().isCreated());
        mockMvc.perform(put("/api/reservations/3").contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("{", "{\"tableId\":3,").replace("\"partySize\":3", "\"partySize\":4")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/reservations/3")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/reservations/3")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/reservations/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type", contains("CREATED", "UPDATED", "CANCELLED")))
                .andExpect(jsonPath("$[0].reservation.partySize").value(3))
                .andExpect(jsonPath("$[1].reservation.partySize").value(4));
    }

    @Test
    void historyOfAnUnknownReservationIsNotFound() throws Exception {
        mockMvc.perform(get("/api/reservations/999/history")).andExpect(status().isNotFound());
    }

    // --- the published contract matches the behaviour ---------------------------------------------------

    @Test
    void openApiDocumentsTheNewEndpointAndItsErrors() throws Exception {
        String reserve = "$.paths['/api/tables/{tableId}/reservations'].post";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(reserve + ".responses['201']").exists())
                .andExpect(jsonPath(reserve + ".responses['400']").exists())
                .andExpect(jsonPath(reserve + ".responses['404']").exists())
                .andExpect(jsonPath(reserve + ".responses['409']").exists())
                .andExpect(jsonPath(reserve + ".responses['422']").exists())
                .andExpect(jsonPath(reserve + ".parameters[?(@.name == 'Idempotency-Key')].required").value(true))
                .andExpect(jsonPath("$.paths['/api/tables/availability'].get").exists())
                .andExpect(jsonPath("$.paths['/api/reservations/{id}/history'].get").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.fields").exists());
    }
}
