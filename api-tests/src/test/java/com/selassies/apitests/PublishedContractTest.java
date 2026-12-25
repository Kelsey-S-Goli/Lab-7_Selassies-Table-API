package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Contract;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;

/** Compares the document the API publishes today with the baseline. Additions are fine; removals break the booking app. */
@Feature("Published contract")
@DisplayName("Published contract: GET /v3/api-docs")
class PublishedContractTest extends ApiTest {

    @Test
    @DisplayName("Nothing the booking app relies on has been removed, retyped or made mandatory")
    void hasNoBreakingChange() {
        JsonNode published = JsonMapper.shared().readTree(
                api().get("/v3/api-docs").then().statusCode(200).extract().asString());
        List<String> breaking = new ArrayList<>();

        Contract.baseline().path("paths").properties().forEach(path -> path.getValue().propertyNames().forEach(method -> {
            if (!published.path("paths").path(path.getKey()).has(method)) {
                breaking.add("removed operation: " + method.toUpperCase() + " " + path.getKey());
            }
        }));
        Contract.baseline().path("components").path("schemas").properties().forEach(schema -> {
            JsonNode now = published.path("components").path("schemas").path(schema.getKey());
            schema.getValue().path("properties").properties().forEach(property -> {
                JsonNode current = now.path("properties").path(property.getKey());
                String name = schema.getKey() + "." + property.getKey();
                if (current.isMissingNode()) {
                    breaking.add("removed property: " + name);
                } else if (!current.path("type").equals(property.getValue().path("type"))) {
                    breaking.add("retyped property: " + name);
                }
            });
            List<String> required = strings(schema.getValue().path("required"));
            strings(now.path("required")).stream().filter(field -> !required.contains(field))
                    .forEach(field -> breaking.add("newly required property: " + schema.getKey() + "." + field));
        });

        assertThat("breaking changes", breaking, empty());
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asString()));
        return values;
    }
}
