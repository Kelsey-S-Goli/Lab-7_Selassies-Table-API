package com.selassies.table.repository;

import com.selassies.table.model.ReservationEvent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Append-only log of reservation events. Nothing here can update or delete an entry. */
@Repository
public class ReservationHistoryRepository {

    private final List<ReservationEvent> events = new CopyOnWriteArrayList<>();

    public void append(ReservationEvent event) { events.add(event); }

    public List<ReservationEvent> findByReservationId(Long reservationId) {
        return events.stream().filter(e -> e.snapshot().getId().equals(reservationId)).toList();
    }
}
