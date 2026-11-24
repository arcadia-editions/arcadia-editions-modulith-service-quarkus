package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.fulfillment.shipping.config.*;
import com.arcadiaeditions.fulfillment.shipping.domain.*;
import com.arcadiaeditions.fulfillment.shipping.dtos.*;
import com.arcadiaeditions.fulfillment.shipping.inmemory.*;
import com.arcadiaeditions.fulfillment.shipping.mappers.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for FulfillmentShippingService.
 */
public class FulfillmentShippingServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final FulfillmentShippingService fulfillmentShippingService = context.fulfillmentShippingService();

    final FulfillmentRepositoryInMemory fulfillmentRepository = context.fulfillmentRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void scheduleFulfillmentTest() { // TODO: implement this test
    }

    @Test
    void recordPaymentCapturedTest() { // TODO: implement this test
    }

    @Test
    void markReadyToShipTest() { // TODO: implement this test
    }

    @Test
    void cancelFulfillmentTest() { // TODO: implement this test
    }
}
