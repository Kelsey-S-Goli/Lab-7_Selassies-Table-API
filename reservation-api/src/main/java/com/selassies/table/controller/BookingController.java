package com.selassies.table.controller;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.ReservationEventResponse;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.service.BookingService;
import com.selassies.table.service.BookingService.BookingResult;
import com.selassies.table.service.ReservationHistoryService;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** HTTP mapping only: the reserve-a-table rules live in BookingService and ReservationHistoryService. */
@RestController
@Tag(name = "Reserve a table", description = "Retry-safe reservations, availability and reservation history")
public class BookingController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    private final BookingService bookings;
    private final ReservationHistoryService history;

    public BookingController(BookingService bookings, ReservationHistoryService history) {
        this.bookings = bookings;
        this.history = history;
    }

    @PostMapping("/api/tables/{tableId}/reservations")
    @Operation(summary = "Reserve a table (safe to retry)",
            description = "Send a fresh UUID as Idempotency-Key for each booking attempt and the same key on every "
                    + "retry. A repeated key with the same body returns the original reservation without creating "
                    + "another one.")
    @ApiResponse(responseCode = "201", description = "Reserved, or a retry of a request that already succeeded",
            headers = {
                    @Header(name = "Location", description = "URI of the reservation: /api/reservations/{id}"),
                    @Header(name = REPLAYED, description = "\"true\" when this response replays an earlier success")})
    @ApiResponse(responseCode = "400", description = "Invalid body, missing/invalid Idempotency-Key, or party larger than the table",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Table not found",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Table already reserved for an overlapping sitting",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Idempotency-Key already used with a different body",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<ReservationResponse> reserve(
            @PathVariable Long tableId,
            @Parameter(in = ParameterIn.HEADER, required = true, description = "Client-generated unique key (1-100 chars), e.g. a UUID")
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody BookingRequest request) {
        BookingResult result = bookings.book(idempotencyKey, tableId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/reservations/{id}").buildAndExpand(result.reservation().id()).toUri();
        ResponseEntity.BodyBuilder response = ResponseEntity.created(location);
        if (result.replayed()) {
            response.header(REPLAYED, "true");
        }
        return response.body(result.reservation());
    }

    @GetMapping("/api/tables/availability")
    @Operation(summary = "Tables free for a slot", description = "Tables that seat the party and have no overlapping sitting.")
    @ApiResponse(responseCode = "200", description = "Free tables, possibly none")
    @ApiResponse(responseCode = "400", description = "Missing or malformed date, time or partySize",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<TableResponse> availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time,
            @RequestParam(defaultValue = "1") @Min(1) @Max(20) int partySize) {
        return bookings.availableTables(date, time, partySize);
    }

    @GetMapping("/api/reservations/{id}/history")
    @Operation(summary = "Reservation history",
            description = "Every change to a reservation, oldest first, kept even after the reservation is cancelled.")
    @ApiResponse(responseCode = "200", description = "The reservation's events")
    @ApiResponse(responseCode = "404", description = "No reservation with this id has ever existed",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<ReservationEventResponse> history(@PathVariable Long id) {
        return history.historyOf(id);
    }
}
