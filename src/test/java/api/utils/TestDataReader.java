package api.utils;

import api.models.InvalidInput;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/** Reads the JSON files under src/test/resources. */
public final class TestDataReader {

    private static final JsonMapper JSON = JsonMapper.shared();

    private TestDataReader() {}

    public static JsonNode read(String resource) {
        try (InputStream in = TestDataReader.class.getResourceAsStream(resource)) {
            return JSON.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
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
