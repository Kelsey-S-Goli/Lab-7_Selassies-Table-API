package com.selassies.table.repository;

import com.selassies.table.model.Reservation;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class IdempotencyKeyRepository {

    /**
     * What a successful create produced for one Idempotency-Key: a fingerprint of the request that used the key
     * and the reservation it created, so a retry can be recognised and answered with the original result.
     */
    public record IdempotencyRecord(String requestFingerprint, Reservation reservation) {}

    private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();

    public Optional<IdempotencyRecord> findByKey(String key) { return Optional.ofNullable(store.get(key)); }

    public void save(String key, IdempotencyRecord record) { store.put(key, record); }
}
