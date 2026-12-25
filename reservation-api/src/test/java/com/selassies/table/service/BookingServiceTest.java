package com.selassies.table.service;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.exception.BookingRuleException;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.IdempotencyKeyRepository;
import com.selassies.table.repository.ReservationRepository;
import com.selassies.table.service.BookingService.BookingResult;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Plain unit tests of the service: no Spring context, real in-memory repositories.
class BookingServiceTest {

    private static final LocalDate DATE = LocalDate.of(2027, 1, 15);

    private final ReservationRepository reservations = new ReservationRepository();
    private final BookingService service = new BookingService(reservations, new DiningTableRepository(),
            new IdempotencyKeyRepository(), event -> { }, Duration.ofHours(2));

    private static BookingRequest request(String time) {
        return new BookingRequest(DATE, LocalTime.parse(time), 2, "Esi Mensah", "0241112222");
    }

    @Test
    void simultaneousRetriesOfOneRequestCreateExactlyOneReservation() throws Exception {
        int copies = 20;
        Callable<BookingResult> attempt = () -> service.book("same-key", 3L, request("19:00"));
        List<Future<BookingResult>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(copies)) {
            for (int i = 0; i < copies; i++) {
                futures.add(pool.submit(attempt));
            }
        }

        Set<Long> ids = futures.stream().map(f -> f.resultNow().reservation().id()).collect(Collectors.toSet());
        long replays = futures.stream().filter(f -> f.resultNow().replayed()).count();

        assertThat(ids).hasSize(1);
        assertThat(replays).isEqualTo(copies - 1);
        assertThat(reservations.findByDate(DATE)).hasSize(1);
    }

    @Test
    void overlappingSittingsConflictButBackToBackSittingsDoNot() {
        service.book("a", 3L, request("19:00"));

        assertThatThrownBy(() -> service.book("b", 3L, request("17:01"))).isInstanceOf(BookingRuleException.class)
                .hasFieldOrPropertyWithValue("reason", BookingRuleException.Reason.SLOT_TAKEN);
        assertThatThrownBy(() -> service.book("c", 3L, request("20:59"))).isInstanceOf(BookingRuleException.class)
                .hasFieldOrPropertyWithValue("reason", BookingRuleException.Reason.SLOT_TAKEN);
        assertThat(service.book("d", 3L, request("21:00")).replayed()).isFalse();
        assertThat(service.book("e", 2L, request("19:00")).replayed()).isFalse(); // other tables unaffected
    }

    @Test
    void aFailedAttemptDoesNotBurnTheKey() {
        service.book("a", 3L, request("19:00"));
        assertThatThrownBy(() -> service.book("retry", 3L, request("19:00"))).isInstanceOf(BookingRuleException.class)
                .hasFieldOrPropertyWithValue("reason", BookingRuleException.Reason.SLOT_TAKEN);

        reservations.deleteById(reservations.findByDate(DATE).getFirst().getId()); // the slot frees up

        assertThat(service.book("retry", 3L, request("19:00")).replayed()).isFalse();
    }
}
