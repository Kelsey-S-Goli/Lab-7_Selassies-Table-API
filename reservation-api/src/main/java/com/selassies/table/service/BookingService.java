package com.selassies.table.service;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.exception.BookingRuleException;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.model.DiningTable;
import com.selassies.table.model.Reservation;
import com.selassies.table.model.ReservationEvent;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.IdempotencyKeyRepository;
import com.selassies.table.repository.IdempotencyKeyRepository.IdempotencyRecord;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Reserve-a-table: retry safety (Idempotency-Key) and conflict detection (one sitting per table per slot).
 */
@Service
public class BookingService {

    /** The outcome of a booking: the reservation, and whether it was replayed for a repeated Idempotency-Key. */
    public record BookingResult(ReservationResponse reservation, boolean replayed) {}

    static final int MAX_KEY_LENGTH = 100;

    private final ReservationRepository reservations;
    private final DiningTableRepository tables;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final ApplicationEventPublisher events;
    private final Duration sittingDuration;

    public BookingService(ReservationRepository reservations, DiningTableRepository tables,
                          IdempotencyKeyRepository idempotencyKeys, ApplicationEventPublisher events,
                          @Value("${reservations.sitting-duration:PT2H}") Duration sittingDuration) {
        this.reservations = reservations;
        this.tables = tables;
        this.idempotencyKeys = idempotencyKeys;
        this.events = events;
        this.sittingDuration = sittingDuration;
    }

    /**
     * Creates a reservation exactly once per Idempotency-Key. Synchronised so that the key lookup, the conflict
     * check and the save happen as one step: two simultaneous copies of a request cannot both pass the checks.
     */
    public synchronized BookingResult book(String idempotencyKey, Long tableId, BookingRequest request) {
        requireValidKey(idempotencyKey);
        String fingerprint = fingerprint(tableId, request);

        Optional<IdempotencyRecord> previous = idempotencyKeys.findByKey(idempotencyKey);
        if (previous.isPresent()) {
            return replay(previous.get(), fingerprint);
        }

        DiningTable table = tables.findById(tableId)
                .orElseThrow(() -> new NotFoundException("Table " + tableId + " not found"));
        if (request.partySize() > table.getSeats()) {
            throw BookingRuleException.invalidField("partySize",
                    "party of " + request.partySize() + " exceeds the " + table.getSeats() + " seats at table " + tableId);
        }
        if (!isFree(tableId, request.date(), request.time())) {
            throw BookingRuleException.slotTaken("Table " + tableId + " is already reserved around "
                    + request.time() + " on " + request.date());
        }

        Reservation saved = reservations.save(new Reservation(null, tableId, request.date(), request.time(),
                request.partySize(), request.guestName(), request.phone()));
        idempotencyKeys.save(idempotencyKey, new IdempotencyRecord(fingerprint, saved));
        events.publishEvent(ReservationEvent.of(ReservationEvent.Type.CREATED, saved));
        return new BookingResult(ReservationService.toResponse(saved), false);
    }

    /** Tables big enough for the party and free for the whole sitting starting at the given time. */
    public List<TableResponse> availableTables(LocalDate date, LocalTime time, int partySize) {
        return tables.findAll().stream()
                .filter(t -> t.getSeats() >= partySize && isFree(t.getId(), date, time))
                .map(TableService::toResponse)
                .toList();
    }

    private boolean isFree(Long tableId, LocalDate date, LocalTime time) {
        return reservations.findByDate(date).stream()
                .filter(r -> r.getTableId().equals(tableId))
                .noneMatch(r -> Duration.between(r.getTime(), time).abs().compareTo(sittingDuration) < 0);
    }

    private BookingResult replay(IdempotencyRecord previous, String fingerprint) {
        if (!previous.requestFingerprint().equals(fingerprint)) {
            throw BookingRuleException.keyReused(
                    "Idempotency-Key was already used for a different reservation request; use a new key");
        }
        return new BookingResult(ReservationService.toResponse(previous.reservation()), true);
    }

    private static void requireValidKey(String key) {
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw BookingRuleException.invalidField("Idempotency-Key", "must be 1-" + MAX_KEY_LENGTH + " characters");
        }
    }

    private static String fingerprint(Long tableId, BookingRequest r) {
        return String.join("|", String.valueOf(tableId), String.valueOf(r.date()), String.valueOf(r.time()),
                String.valueOf(r.partySize()), r.guestName(), r.phone());
    }
}
