package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.fulfillment.shipping.domain.*;
import java.util.List;
import java.util.Optional;

/**
 * Outbound repository port for the Fulfillment entity.
 */
public interface FulfillmentRepository {

    Fulfillment save(Fulfillment entity);

    List<Fulfillment> saveAll(List<Fulfillment> entities);

    Fulfillment findById(Long id);

    void deleteById(Long id);

    void delete(Fulfillment entity);

    List<Fulfillment> findAll();

    List<Fulfillment> findAll(int page, int size);

    /** One Fulfillment per order (orderId is unique). */
    Optional<Fulfillment> findByOrderId(String orderId);
}
