package api.utils;

import api.models.InvalidInput;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Reads the JSON files under src/test/resources. */
public final class TestDataReader {

    private static final JsonMapper JSON = JsonMapper.shared();

    private TestDataReader() {}

    public static JsonNode read(String resource) {
        try (InputStream in = open(resource)) {
            return JSON.readTree(in);
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("Could not read test resource " + resource, e);
        }
    }

    /** Opens a file on the test classpath, naming it if it is missing. */
    public static InputStream open(String resource) {
        InputStream in = TestDataReader.class.getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalArgumentException("Test resource not found: src/test/resources" + resource);
        }
        return in;
    }

    /** One named entry of a file in testdata/, as a request body. */
    public static <T> T readAs(String file, String entry, Class<T> type) {
        return JSON.treeToValue(read("/testdata/" + file).required(entry), type);
    }

    /** A named list of invalid inputs in a file in testdata/. */
    public static List<InvalidInput> readInvalid(String file, String entry) {
        return List.of(readAs(file, entry, InvalidInput[].class));
    }
}
