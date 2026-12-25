package com.selassies.apitests;

import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.selassies.apitests.support.Contract.conformsTo;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;

/** Tests the contract check itself, without an API: it must ignore new fields but catch missing and mistyped ones. */
@Feature("Contract check")
@DisplayName("The contract check")
class ContractMatcherTest {

    private static final String GET_TABLE = "GET /api/tables/{id}";

    @Test
    @DisplayName("tolerates a field the contract does not mention, such as a future waitlist field")
    void toleratesNewFields() {
        assertThat("{\"id\":1,\"label\":\"T1\",\"seats\":2,\"area\":\"Window\",\"waitlistLength\":3}",
                conformsTo(GET_TABLE, 200));
    }

    @Test
    @DisplayName("rejects a body that has lost a documented field")
    void rejectsMissingFields() {
        assertThat("{\"id\":1,\"label\":\"T1\",\"area\":\"Window\"}", not(conformsTo(GET_TABLE, 200)));
    }

    @Test
    @DisplayName("rejects a documented field whose type has changed")
    void rejectsChangedTypes() {
        assertThat("{\"id\":\"1\",\"label\":\"T1\",\"seats\":2,\"area\":\"Window\"}", not(conformsTo(GET_TABLE, 200)));
    }
}
