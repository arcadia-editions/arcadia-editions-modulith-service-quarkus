package com.arcadiaeditions.catalog.inventory.repository.jpa;

import com.arcadiaeditions.catalog.inventory.domain.*;
import java.util.List;

/**
 * Outbound repository port for the StockReservation entity.
 */
public interface StockReservationRepository {

    StockReservation save(StockReservation entity);

    List<StockReservation> saveAll(List<StockReservation> entities);

    StockReservation findById(Long id);

    void deleteById(Long id);

    void delete(StockReservation entity);

    List<StockReservation> findAll();

    List<StockReservation> findAll(int page, int size);

    List<StockReservation> findByOrderId(String orderId);

    /** The order's reservations by id, locked PESSIMISTIC_WRITE until the transaction ends. */
    List<StockReservation> findByOrderIdForUpdate(String orderId);

    /** Reservations in {@code status} whose expiresAt is at or before {@code expiresAt}, by orderId then id. */
    List<StockReservation> findByStatusAndExpiresAtLessThanEqual(ReservationStatus status, java.time.Instant expiresAt);
}
