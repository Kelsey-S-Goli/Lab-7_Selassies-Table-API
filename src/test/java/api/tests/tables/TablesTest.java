package api.tests.tables;

import api.base.BaseTest;
import api.models.InvalidInput;
import api.models.Table;
import api.utils.TestDataReader;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

import static api.utils.Contract.conformsTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

@Feature("Tables")
@DisplayName("Tables: /api/tables")
class TablesTest extends BaseTest {

    @Test
    @DisplayName("GET lists the tables")
    void listsTables() {
        int id = newTable(TABLE_SEATS);

        api().get("/api/tables").then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/tables", 200))
                .body("id", hasItem(id));
    }

    @Test
    @DisplayName("POST adds a table and returns its Location, which can be read back")
    void createsATable() {
        var created = createTable(Table.valid());

        int id = created.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .body(conformsTo("POST /api/tables", 201))
                .body("label", equalTo("T9"))
                .body("seats", equalTo(4))
                .body("area", equalTo("Terrace"))
                .extract().path("id");
        created.then().header("Location", endsWith("/api/tables/" + id));

        api().get(created.header("Location")).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("GET /api/tables/{id}", 200))
                .body("id", equalTo(id))
                .body("label", equalTo("T9"))
                .body("seats", equalTo(4))
                .body("area", equalTo("Terrace"));
    }

    @Test
    @DisplayName("PUT changes a table")
    void updatesATable() {
        int id = newTable(TABLE_SEATS);

        api().body(Table.changed()).put("/api/tables/{id}", id).then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(conformsTo("PUT /api/tables/{id}", 200))
                .body("id", equalTo(id))
                .body("label", equalTo("T10"))
                .body("seats", equalTo(6))
                .body("area", equalTo("Window"));

        api().get("/api/tables/{id}", id).then().statusCode(200).body("label", equalTo("T10")).body("seats", equalTo(6));
    }

    @Test
    @DisplayName("DELETE removes a table: 204 with no body, then 404")
    void deletesATable() {
        int id = newTable(TABLE_SEATS);

        api().delete("/api/tables/{id}", id).then().statusCode(204).body(emptyString());

        assertError(api().get("/api/tables/{id}", id), "GET /api/tables/{id}", 404);
    }

    static List<InvalidInput> invalidTables() { return TestDataReader.readInvalid("tables.json", "invalid"); }

    @ParameterizedTest(name = "{0}")
    @DisplayName("POST and PUT refuse an invalid table and name the field")
    @MethodSource("invalidTables")
    void refusesAnInvalidTable(InvalidInput invalid) {
        int id = newTable(TABLE_SEATS);
        String body = invalid.applyTo(Table.valid());

        assertError(createTable(body), "POST /api/tables", 400, invalid.field());
        assertError(api().body(body).put("/api/tables/{id}", id), "PUT /api/tables/{id}", 400, invalid.field());
    }

    @Test
    @DisplayName("Malformed JSON is refused with the standard error body")
    void refusesMalformedJson() {
        assertError(createTable("{ not json"), "POST /api/tables", 400);
    }

    @ParameterizedTest(name = "{0} an unknown table is 404")
    @DisplayName("An unknown table is 404")
    @CsvSource({"GET", "PUT", "DELETE"})
    void unknownTable(String method) {
        assertError(api().body(Table.changed()).request(method, "/api/tables/{id}", UNKNOWN_ID), method + " /api/tables/{id}", 404)
                .body("message", containsString(String.valueOf(UNKNOWN_ID)));
    }

    @ParameterizedTest(name = "{0} with a non-numeric id is 400")
    @DisplayName("A non-numeric table id is 400")
    @CsvSource({"GET", "PUT", "DELETE"})
    void nonNumericId(String method) {
        assertError(api().body(Table.changed()).request(method, "/api/tables/{id}", "abc"), method + " /api/tables/{id}", 400, "id");
    }
}
