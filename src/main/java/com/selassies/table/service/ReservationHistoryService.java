package com.selassies.table.service;

import com.selassies.table.dto.ReservationEventResponse;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.model.ReservationEvent;
import com.selassies.table.repository.ReservationHistoryRepository;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Keeps the history of every reservation. It listens for ReservationEvents rather than being called directly,
 * so new behaviour (for example a waitlist reacting to CANCELLED) can subscribe without touching the publishers.
 */
@Service
public class ReservationHistoryService {

    private final ReservationHistoryRepository history;
    private final ReservationRepository reservations;

    public ReservationHistoryService(ReservationHistoryRepository history, ReservationRepository reservations) {
        this.history = history;
        this.reservations = reservations;
    }

    @EventListener
    public void record(ReservationEvent event) { history.append(event); }

    public List<ReservationEventResponse> historyOf(Long reservationId) {
        List<ReservationEvent> events = history.findByReservationId(reservationId);
        if (events.isEmpty() && reservations.findById(reservationId).isEmpty()) {
            throw new NotFoundException("Reservation " + reservationId + " not found");
        }
        return events.stream()
                .map(e -> new ReservationEventResponse(e.type().name(), e.at(), ReservationService.toResponse(e.snapshot())))
                .toList();
    }
}
