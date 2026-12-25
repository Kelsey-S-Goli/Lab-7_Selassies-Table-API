package api.base;

import api.models.Reservation;
import api.models.Table;
import api.specs.RequestSpecs;
import api.utils.TestDataReader;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static api.utils.Contract.conformsTo;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

/**
 * What every test class needs: a client for the API under test, and tables of its own.
 *
 * <p>Each test creates the tables it books, so tests never depend on seed data, on each other or on their order, and
 * the suite can run repeatedly against the same server.
 */
public abstract class BaseTest {

    protected static final String RESERVE = "POST /api/tables/{tableId}/reservations";
    protected static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    protected static final String REPLAYED = "Idempotent-Replayed";
    protected static final int UNKNOWN_ID = 999_999_999;
    /** The size of table most tests book. */
    protected static final int TABLE_SEATS = 4;

    static {
        RestAssured.baseURI = baseUrl();
    }

    private static boolean reachable;

    /** Fixed once per test, so a long run never goes stale and one test never sees two dates at midnight. */
    protected final LocalDate date = LocalDate.now().plusDays(30);
    protected final Reservation firstParty = Reservation.valid(date);
    protected final Reservation secondParty = Reservation.secondParty(date);

    private final List<Integer> tables = new ArrayList<>();
    private final List<Integer> reservations = new ArrayList<>();

    /** Per test, not per class: Allure only records per-test failures, and an unreachable API must turn the report red. */
    @BeforeEach
    void theApiIsReachable() {
        if (reachable) {
            return;
        }
        try {
            given().spec(RequestSpecs.json()).get("/api/tables").then().statusCode(200);
            reachable = true;
        } catch (Exception e) {
            throw new IllegalStateException("No reservation API answered at " + RestAssured.baseURI
                    + ". Start it first, or set -Dbase.url.", e);
        }
    }

    @AfterEach
    void removeWhatTheTestCreated() {
        reservations.forEach(id -> given().spec(RequestSpecs.json()).delete("/api/reservations/{id}", id));
        tables.forEach(id -> given().spec(RequestSpecs.json()).delete("/api/tables/{id}", id));
    }

    /** A request that is recorded, with its response, in the Allure report. */
    protected static RequestSpecification api() { return given().spec(RequestSpecs.jsonWithReport()); }

    protected static String newKey() { return UUID.randomUUID().toString(); }

    protected Response createTable(Object body) { return tracked(tables, api().body(body).post("/api/tables")); }

    protected int newTable(int seats) {
        return createTable(Table.valid().withSeats(seats))
                .then().statusCode(201).extract().jsonPath().getInt("id");
    }

    /** The new, retry-safe endpoint. */
    protected Response reserve(int tableId, String key, Object body) {
        return tracked(reservations, api().header(IDEMPOTENCY_KEY, key).body(body)
                .post("/api/tables/{tableId}/reservations", tableId));
    }

    protected int reserveAndGetId(int tableId, Reservation booking) {
        return reserve(tableId, newKey(), booking).then().statusCode(201).extract().jsonPath().getInt("id");
    }

    /** The original endpoint, which takes the table in the body and has no Idempotency-Key. */
    protected Response createReservation(Object body) {
        return tracked(reservations, api().body(body).post("/api/reservations"));
    }

    /** Every reservation the API holds for one table on one date: the evidence for "no duplicate was created". */
    protected static List<Integer> reservationIdsFor(int tableId, Reservation booking) {
        return api().queryParam("date", booking.date()).get("/api/reservations")
                .then().statusCode(200).extract().jsonPath().getList("findAll { it.tableId == " + tableId + " }.id");
    }

    /** Sends one request per key/body pair, all at the same moment, and returns the responses. */
    protected List<Response> reserveSimultaneously(int tableId, List<String> keys, List<Reservation> bodies) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(keys.size())) {
            List<Future<Response>> sent = IntStream.range(0, keys.size()).mapToObj(i -> pool.submit((Callable<Response>) () -> {
                start.await();
                return given().spec(RequestSpecs.json()).header(IDEMPOTENCY_KEY, keys.get(i)).body(bodies.get(i))
                        .post("/api/tables/{tableId}/reservations", tableId);
            })).toList();
            start.countDown();
            List<Response> responses = new ArrayList<>();
            for (Future<Response> response : sent) {
                responses.add(tracked(reservations, response.get()));
            }
            return responses;
        }
    }

    /** Asserts the whole error body: the contract's shape, a status that agrees with HTTP, and exactly the named fields. */
    protected static ValidatableResponse assertError(Response response, String operation, int status, String... fields) {
        ValidatableResponse then = response.then()
                .statusCode(status)
                .contentType(ContentType.JSON)
                .header("Location", nullValue())
                .body(conformsTo(operation, status))
                .body("status", equalTo(status))
                .body("error", not(blankOrNullString()))
                .body("message", not(blankOrNullString()))
                .body("fields", aMapWithSize(fields.length));
        for (String field : fields) {
            then.body("fields", hasKey(field));
        }
        return then;
    }

    /** Asserts every contract field of a reservation, leaving any field the contract does not mention alone. */
    protected static ValidatableResponse assertReservation(ValidatableResponse then, int tableId, Reservation expected) {
        return then
                .body("tableId", equalTo(tableId))
                .body("date", equalTo(expected.date()))
                .body("time", equalTo(expected.time() + ":00"))
                .body("partySize", equalTo(expected.partySize()))
                .body("guestName", equalTo(expected.guestName()))
                .body("phone", equalTo(expected.phone()));
    }

    /** From config/dev.properties, unless -Dbase.url is given. */
    private static String baseUrl() {
        Properties config = new Properties();
        try (InputStream in = TestDataReader.open("/config/dev.properties")) {
            config.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read config/dev.properties", e);
        }
        return System.getProperty("base.url", config.getProperty("base.url"));
    }

    private static Response tracked(List<Integer> created, Response response) {
        if (response.statusCode() == 201) {
            created.add(response.jsonPath().getInt("id"));
        }
        return response;
    }
}
