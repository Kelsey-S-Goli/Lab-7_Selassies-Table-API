package com.selassies.apitests.support;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeDiagnosingMatcher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * The OpenAPI contract the API is held to (src/test/resources/contract/openapi.json).
 *
 * <p>A body conforms when every property the contract documents is present with the documented type. Properties the
 * contract does not mention are allowed, so a new response field cannot fail a test that is not about that field.
 */
public final class Contract {

    private static final SchemaRegistry SCHEMAS = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
    private static final JsonNode BASELINE = load();

    private Contract() {}

    public static JsonNode baseline() { return BASELINE; }

    /** Matches a response body against the schema for one operation and status, e.g. ("POST /api/tables", 201). */
    public static Matcher<String> conformsTo(String operation, int status) {
        Schema schema = responseSchema(operation, status);
        return new TypeSafeDiagnosingMatcher<>() {
            @Override
            protected boolean matchesSafely(String body, Description mismatch) {
                List<Error> errors = schema.validate(body, InputFormat.JSON,
                        context -> context.executionConfig(config -> config.formatAssertionsEnabled(true)));
                errors.forEach(error -> mismatch.appendText("\n  - " + error));
                return errors.isEmpty();
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("a body matching the contract for " + operation + " -> " + status);
            }
        };
    }

    private static Schema responseSchema(String operation, int status) {
        String[] methodAndPath = operation.split(" ");
        JsonNode schema = BASELINE.path("paths").path(methodAndPath[1]).path(methodAndPath[0].toLowerCase())
                .path("responses").path(String.valueOf(status)).path("content").path("application/json").path("schema");
        if (schema.isMissingNode()) {
            throw new IllegalArgumentException("The contract documents no JSON body for " + operation + " -> " + status);
        }
        ObjectNode root = (ObjectNode) schema.deepCopy();
        root.set("components", withEveryPropertyRequired(BASELINE.path("components")));
        return SCHEMAS.getSchema(root);
    }

    /** The generated spec never marks response properties as required, so without this a dropped field would pass. */
    private static JsonNode withEveryPropertyRequired(JsonNode components) {
        JsonNode copy = components.deepCopy();
        copy.path("schemas").forEach(schema -> {
            ArrayNode required = ((ObjectNode) schema).putArray("required");
            schema.path("properties").propertyNames().forEach(required::add);
        });
        return copy;
    }

    private static JsonNode load() {
        try (InputStream in = Contract.class.getResourceAsStream("/contract/openapi.json")) {
            return JsonMapper.shared().readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
