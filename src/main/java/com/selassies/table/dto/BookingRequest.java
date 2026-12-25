package com.selassies.table.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

/** Body of POST /api/tables/{tableId}/reservations. The table comes from the path. */
public record BookingRequest(
        @NotNull @FutureOrPresent LocalDate date,
        @NotNull LocalTime time,
        @Min(1) @Max(20) int partySize,
        @NotBlank @Size(max = 100) String guestName,
        @NotBlank @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "must be 7-15 digits, optionally starting with +")
        String phone) {
}
