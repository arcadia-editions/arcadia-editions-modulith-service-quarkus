# PlaceOrderFlow: tasks

flow: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl
baseline: baseline/place-order-flow-1
branch: afk/place-order-flow

<!-- Baseline place-order-flow-1 models: ../arcadia-editions-modulith-api release/service-all/v0.10.3 (2acc3a5),
     ../arcadia-editions-architecture 8565e79 (place-order-flow.zfl unchanged since 55b4a30).
     Built by zenwave-tasks-from-code-and-models on 2026-12-01 from the Quarkus code generated with zenwave-quarkus
     templates (quarkus-backend-application 2.10.0-SNAPSHOT) from models service-all 0.10.3, lint clean, packaged copy
     equal to ../arcadia-editions-modulith-api. Every flow command is a generated stub (TODO bodies, "emit every
     alternative" shape, no aggregate loaded); repositories have no custom finders (each task adds the ones it needs,
     with their in-memory twin). Listeners NOT generated (same-context @listener without zdl:): PaymentFailed ->
     retryPayment, PaymentRetried -> reauthorizePayment, PaymentCaptureFailed -> voidPayment; there is no
     ReservationExpired scheduler. Generated listeners are synchronous CDI observers
     (@Observes(during = AFTER_SUCCESS) + REQUIRES_NEW): the whole flow would run inside the HTTP request thread (T-05).
     Test data: data.sql header (ported from ../arcadia-editions-modulith-service-java), chains ORD-001..ORD-028, stock
     SKU-001..SKU-005, stand-in triggers pm_* / postal 00000 / @fail.invalid, fixed now 2026-10-14T10:00:00Z.
     Reference implementation of the same models: ../arcadia-editions-modulith-service-java (Spring), boards in its
     docs/tasks/; read it for behavior, never copy Spring APIs. Limits from the ZFL header: N = 3 attempts,
     T = 30 s processor timeout, backoff 5 s before attempt 2 and 15 s before attempt 3, reservation window 10 min.
     Flow tests are methods of PlaceOrderFlowTest (@QuarkusTest, Dev Services PostgreSQL, Awaitility on repository
     state after commit). -->

## S0 Baseline
review: [x] PASS (claude-opus fresh, reports/review-S0.md)

- [x] T-01 mechanical AFK ArchitectureTest checks what this modulith is: the hexagonal and onion rules apply to the hexagonal module (com.arcadiaeditions.orders.checkout..), the "core does not depend on messaging or HTTP" rule to its core package; all three pass
      tests: ArchitectureTest, JMoleculesArchitectureTest
      done: grok grok-4.7
- [x] T-02 mechanical AFK Repository updateTest asserts what was persisted (flush, clear, findById) with a fixed instant instead of Instant.now() (Notification, Order, Payment fail today on nanosecond rounding)
      test data: data.sql ORD-001
      tests: NotificationRepositoryIntegrationTest, OrderRepositoryIntegrationTest, PaymentRepositoryIntegrationTest
      done: grok grok-4.7
- [x] T-03 bounded AFK Shared config: a CDI producer of java.time.Clock (system UTC; fixed at 2026-10-14T10:00:00Z in tests and in every ServicesInMemoryConfig); @ConfigMapping FlowProperties (arcadia.payments.max-attempts 3, retry backoff PT5S/PT15S, processor timeout PT30S, reservation window PT10M); business ids PREFIX-UUID (ORD-, PAY-, FUL-, NOT-) in common
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:59-69
      test data: data.sql header (fixed now)
      tests: OrdersCheckoutServiceTest, PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
- [x] T-04 mechanical AFK Problem details: JAX-RS ExceptionMappers, NoSuchElementException 404, invalid state transition 409; OrdersCheckoutApiControllerTest builds its mapper with its BaseMapper (NPE on baseMapper today)
      tests: OrdersCheckoutApiControllerTest
      done: grok grok-4.7
- [x] T-05 advanced AFK Listeners run like Spring Modulith @ApplicationModuleListener: each cross-context listener runs after the publisher's commit, off the publishing thread (ManagedExecutor), in its own transaction, and logs a failure; POST start-checkout answers after its own commit, not after the whole flow. Keep the generated listener classes and mappers; one shared helper in common
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:67-68
      tests: AsyncListenersTest, OrdersCheckoutApiIntegrationTest
      done: claude-opus opus
      blocked by: T-03
- [x] T-52 mechanical AFK Repository updateTest for the remaining classes, as T-02: fixed instant, flush, clear, findById (StockReservation fails today on nanosecond rounding; Fulfillment and Product use Instant.now() too)
      test data: data.sql
      tests: StockReservationRepositoryIntegrationTest, FulfillmentRepositoryIntegrationTest, ProductRepositoryIntegrationTest
      done: grok grok-4.7
- [x] T-53 mechanical HITL (approved by the person 2026-12-02) In-memory repository twins number new rows after the highest fixture id (today InMemoryJpaRepository.newId starts at 1, so the first entity a *ServiceTest saves overwrites fixture row 1, e.g. NOT-001); protected files: needs the person's OK; then restore the row-count assertion T-15 dropped from sendOrderConfirmationTest
      test data: data/jpa/*/1.json
      tests: InventoryServiceTest, PaymentsProcessingServiceTest, OrdersCheckoutServiceTest, FulfillmentShippingServiceTest, NotificationsConsumerServiceTest
      done: grok grok-4.7

## S1 completed (tracer bullet)
path: StartOrderCheckout > startOrderCheckout > reserveStock[StockReservedResult] > OrderCreated > authorizePayment[authorized]
      > PaymentAuthorized > confirmOrder[confirmed] > confirmStockReservation > OrderConfirmed > scheduleFulfillment[FulfillmentScheduled]
      > capturePayment[PaymentCaptured] > recordPaymentCaptured, sendOrderConfirmation[sent] > end completed
review: [x] PASS on fix round (claude-opus fresh, reports/review-S1b.md; round 1 FIX reports/review-S1.md)

- [x] T-06 bounded AFK reserveStock reserved branch: every line available, one RESERVED StockReservation per line (orderId, sku, quantity, reservedAt, expiresAt = reservedAt + 10 min from the Clock), InventoryPosition available moves to reserved under a pessimistic write lock (findBySku), StockReservedResult with the lines
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:101-105, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:100-134, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:139-140
      test data: data.sql SKU-001, SKU-002, data/jpa/InventoryPosition/1.json
      tests: InventoryServiceTest
      done: claude-sonnet sonnet
      blocked by: T-03
- [x] T-07 bounded AFK startOrderCheckout reserved branch: call InventoryService.reserveStock, create the Order CREATED with an ORD id and totalAmount = Σ quantity × unitPrice, emit OrderCreated only (amount = totalAmount); 201 with the order
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:78-93, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:98-100, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:121-131
      test data: data.sql SKU-001 (avail 9)
      tests: OrdersCheckoutServiceTest, OrdersCheckoutApiControllerTest, OrdersCheckoutApiIntegrationTest
      done: claude-sonnet sonnet
      blocked by: T-04, T-06
- [x] T-08 advanced AFK authorizePayment authorized branch: get-or-create the Payment by orderId; commit AUTHORIZATION_REQUESTED (attemptCount 1) in its own transaction before calling the provider, so a call in flight counts as started; PaymentProvider port with a stand-in adapter implementing every trigger of the data.sql assumptions (pm_decline, pm_fail_once, pm_fail_always, pm_capture_fail, pm_void_fail; provider references STANDIN-<orderId>); a call longer than 30 s ends FAILED processor_timeout, a call that throws ends FAILED processor_error (never left AUTHORIZATION_REQUESTED); emit PaymentAuthorized
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:107-122, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:117-128
      test data: data.sql ORD-002, data/jpa/Payment/2.json
      tests: PaymentsProcessingServiceTest
      done: claude-opus opus
      blocked by: T-03
- [x] T-09 bounded AFK confirmStockReservation confirmed branch: the order's RESERVED reservations become CONFIRMED, InventoryPosition reserved moves to sold, emit StockReservationConfirmed, StockReservationConfirmedResult
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:166-176, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:78-98, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:162-163
      test data: data.sql ORD-003, ORD-002 (two lines)
      tests: InventoryServiceTest
      done: claude-sonnet sonnet
      blocked by: T-06
- [x] T-10 bounded AFK confirmOrder confirmed branch: load the Order by orderId, call confirmStockReservation, CREATED to CONFIRMED with confirmedAt, emit OrderConfirmed with items and shipping address; redelivery on an Order already CONFIRMED returns it, no event
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:148-164, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:106-109, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:145-164
      test data: data.sql ORD-003, ORD-004
      tests: OrdersCheckoutServiceTest
      done: claude-sonnet sonnet
      blocked by: T-07, T-09
- [x] T-11 advanced AFK scheduleFulfillment scheduled branch: idempotent by orderId (an existing Fulfillment is returned, no event), FulfillmentDecision port with a stand-in adapter (postal code 00000 fails carrier_unavailable), Fulfillment SCHEDULED with a FUL id, emit FulfillmentScheduled
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:178-188, ../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl:98-103
      test data: data.sql ORD-004, ORD-001 (redelivery)
      tests: FulfillmentShippingServiceTest
      done: claude-opus opus
      blocked by: T-03
- [x] T-12 bounded AFK capturePayment success branch: load by orderId, AUTHORIZED to CAPTURED through the provider port, emit PaymentCaptured with customerEmail; redelivery on CAPTURED returns it, no provider call, no event
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:190-200, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:151-153, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:217-226
      test data: data.sql ORD-003, ORD-001 (redelivery)
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-08
- [x] T-13 bounded AFK recordPaymentCaptured: on PaymentCaptured set Fulfillment.paymentCapturedAt (SCHEDULED, no state change, no event); null when no Fulfillment exists, no-op when already set
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:215-221, ../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl:105-110
      test data: data.sql ORD-023, ORD-001
      tests: FulfillmentShippingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-11
- [x] T-14 bounded AFK markReadyToShip: refused while Fulfillment.paymentCapturedAt is null, with an error that names the cause (payment not captured yet); FulfillmentTransitions is generated, do not edit it
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:52-56, ../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl:112-114
      test data: data.sql ORD-006, ORD-023, ORD-001
      tests: FulfillmentShippingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-13
- [x] T-15 advanced AFK sendOrderConfirmation sent branch: idempotent by orderId and type (an existing Notification is returned, no event), NotificationSender port with a stand-in adapter (recipient @fail.invalid fails), Notification SENT with a NOT id, emit OrderConfirmationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:202-213, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:86-90, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:102-110
      test data: data.sql ORD-006, ORD-001 (redelivery)
      tests: NotificationsConsumerServiceTest
      done: claude-opus opus
      blocked by: T-03
- [x] T-16 advanced AFK Flow test completed: POST start-checkout (SKU-001) to OrderConfirmationSent; the Payment passes through AUTHORIZATION_REQUESTED before AUTHORIZED, the Fulfillment records paymentCapturedAt, markReadyToShip works only after it
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:336-345
      test data: data.sql SKU-001, ORD-001
      tests: PlaceOrderFlowTest
      done: claude-opus opus
      blocked by: T-05, T-10, T-12, T-14, T-15
- [x] T-55 mechanical AFK findBySkuTest asserts what the finder returns (row found, its sku, empty for an unknown sku), not the stock counters: PlaceOrderFlowTest commits a real SKU-001 order first in the same database
      test data: data.sql SKU-001
      tests: InventoryPositionRepositoryIntegrationTest, PlaceOrderFlowTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S1.md (FIX FIRST)
      done: grok grok-4.7
- [x] T-56 bounded AFK PlaceOrderFlowTest payment provider probe (CDI @Decorator) active only for the flow test (e.g. a QuarkusTestProfile or an alternative enabled only there), not in every @QuarkusTest
      tests: PlaceOrderFlowTest, AsyncListenersTest, OrdersCheckoutApiIntegrationTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S1.md (standards: PlaceOrderFlowTest.java:64-117)
      done: claude-sonnet sonnet
- [x] T-57 mechanical AFK Cleanup: inventory ServicesInMemoryConfig uses common TestFlowProperties (no duplicate), reservation ids through BusinessIds (RES- prefix added there), AsyncListeners self-import removed
      tests: InventoryServiceTest, PaymentsProcessingServiceTest, AsyncListenersTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S1.md (standards notes)
      done: grok grok-4.7

## S2 stockGone
path: StartOrderCheckout > startOrderCheckout > reserveStock[StockUnavailableResult] > StockUnavailable
      > sendStockUnavailableNotification[sent] > end stockGone
review: [x] PASS (claude-opus, reports/review-S2.md)

- [x] T-17 bounded AFK reserveStock unavailable branch: no reservation and no counter change when any line is short, StockUnavailableResult with requested and available per sku
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:95-105, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:126-134
      test data: data.sql SKU-003 (avail 2), SKU-004 (avail 0)
      tests: InventoryServiceTest
      done: claude-sonnet sonnet
      blocked by: T-06
- [x] T-18 bounded AFK startOrderCheckout unavailable branch: the Order is not persisted, emit StockUnavailable with a generated orderId as correlation id, answer 409 with the unavailable items
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:72-93, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:98-100, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:133-143
      test data: data.sql SKU-004, SKU-001 quantity 100
      tests: OrdersCheckoutServiceTest, OrdersCheckoutApiIntegrationTest
      done: claude-sonnet sonnet
      blocked by: T-07, T-17
- [x] T-19 bounded AFK sendStockUnavailableNotification sent branch: type STOCK_UNAVAILABLE with the skus, idempotent by orderId and type, emit StockUnavailableNotificationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:223-234, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:92-94, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:112-121
      test data: data.sql ORD-020
      tests: NotificationsConsumerServiceTest
      done: claude-sonnet sonnet
      blocked by: T-15
- [x] T-20 bounded AFK Flow test stockGone: 409, StockUnavailableNotificationSent, no Order stored, stock counters unchanged
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:340-345
      test data: data.sql SKU-004
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-16, T-18, T-19

## S3 orderCancelled by payment declined
path: OrderCreated > authorizePayment[declined] > PaymentDeclined > releaseStock > StockReleased > cancelOrder > OrderCancelled
      > sendOrderCancelledNotification[sent] > end orderCancelled
review: [x] PASS (claude-opus, reports/review-S3.md)

- [x] T-21 bounded AFK authorizePayment declined branch: DECLINED with declinedAt and reason card_declined, emit PaymentDeclined, no retry
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:114-122, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:125-128, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:181-189
      test data: data.sql ORD-010
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-08
- [x] T-22 bounded AFK releaseStock: the order's RESERVED or CONFIRMED reservations become RELEASED with the releaseReason of the triggering event type (PAYMENT_DECLINED here), counters back to available; no-op, no event, when they are already RELEASED; one StockReleased per order
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:254-266, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:143-148, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:167-178
      test data: data.sql ORD-010, ORD-018 (already RELEASED)
      tests: InventoryServiceTest
      done: claude-sonnet sonnet
      blocked by: T-09
- [x] T-23 bounded AFK cancelOrder: load by orderId, CREATED or CONFIRMED to CANCELLED with cancellationReason and cancelledAt, emit OrderCancelled; no-op, no event, when already CANCELLED
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:299-309, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:112-114, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:166-176
      test data: data.sql ORD-018, ORD-014 (already CANCELLED)
      tests: OrdersCheckoutServiceTest
      done: claude-sonnet sonnet
      blocked by: T-10
- [x] T-24 bounded AFK sendOrderCancelledNotification sent branch: type ORDER_CANCELLED with the reason (for PAYMENT_VOID_FAILED the message says the hold may still show), idempotent by orderId and type, emit OrderCancelledNotificationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:322-334, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:96-98, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:123-133
      test data: data.sql ORD-014 (redelivery), ORD-018
      tests: NotificationsConsumerServiceTest
      done: claude-sonnet sonnet
      blocked by: T-15
- [x] T-25 bounded AFK Flow test orderCancelled by decline (pm_decline): stock back to available, Order CANCELLED, OrderCancelledNotificationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:340-345
      test data: data.sql SKU-002
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-16, T-21, T-22, T-23, T-24, T-54
- [x] T-54 mechanical AFK releaseStock on PaymentDeclined: the inventory listener mapper (PaymentsProcessingEventsListenerMapper) sets reason PAYMENT_DECLINED from the event type, not Enum.valueOf of the free-text reason (card_declined throws today; found by T-30)
      model: ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:143-148
      test data: data.sql ORD-010
      tests: InventoryServiceTest
      done: grok grok-4.7
      blocked by: T-30

## S4 payment retried, then completed
path: OrderCreated > authorizePayment[failed] > PaymentFailed > retryPayment[retried] > PaymentRetried
      > reauthorizePayment[authorized] > PaymentAuthorized > ... > end completed
review: [x] PASS (claude-opus fresh, reports/review-S4.md)

- [x] T-26 bounded AFK authorizePayment failed branch: FAILED with attemptCount and failureReason (processor_unavailable, processor_timeout, processor_error), emit PaymentFailed
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:114-122, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:191-198
      test data: data.sql ORD-008
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-08
- [x] T-27 bounded AFK retryPayment: add the missing PaymentFailed listener; null, no event, when there is no Payment; no-op, no event, unless the Payment is FAILED and input.attemptCount == Payment.attemptCount (redelivery); never increments attemptCount; retried below 3 attempts (emit PaymentRetried), retry-exhausted at 3 (RETRY_EXHAUSTED, emit PaymentRetryExhausted)
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:124-136, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:146-148, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:200-215
      test data: data.sql ORD-008, ORD-009, ORD-011
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-05, T-26
- [x] T-28 advanced AFK reauthorizePayment: add the missing PaymentRetried listener, which waits the backoff (5 s before attempt 2, 15 s before attempt 3) without holding a request or listener thread; FAILED to AUTHORIZATION_REQUESTED with attemptCount + 1 committed before the provider call (reload the Payment, never merge a stale copy); then the three outcomes of authorizePayment; null when no Payment, no-op on a stale input
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:59-65, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:138-146, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:135-138
      test data: data.sql ORD-008 (a1), ORD-009 (a3: at limit, no-op)
      tests: PaymentsProcessingServiceTest
      done: claude-opus opus
      blocked by: T-27
- [x] T-29 bounded AFK Flow test retry then completed (pm_fail_once): one PaymentFailed, one PaymentRetried, ends at OrderConfirmationSent with attemptCount 2
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:124-146
      test data: data.sql SKU-002
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-16, T-28, T-60

## S5 orderCancelled by retries exhausted
path: ... > retryPayment[retry-exhausted] > PaymentRetryExhausted > releaseStock > StockReleased > cancelOrder > OrderCancelled
      > sendOrderCancelledNotification[sent] > end orderCancelled
review: [x] PASS (claude-opus, reports/review-S5.md)

- [x] T-30 mechanical AFK releaseStock on PaymentRetryExhausted: releaseReason PAYMENT_RETRY_EXHAUSTED
      model: ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:143-148
      test data: data.sql ORD-011
      tests: InventoryServiceTest
      done: grok grok-4.7
      blocked by: T-22
- [x] T-31 bounded AFK Flow test orderCancelled by retries exhausted (pm_fail_always): three attempts, RETRY_EXHAUSTED, stock back, Order CANCELLED, OrderCancelledNotificationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:124-136, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:254-266
      test data: data.sql SKU-002
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-25, T-29, T-30

## S6 orderCancelled by fulfillment failed
path: OrderConfirmed > scheduleFulfillment[FulfillmentFailed] > FulfillmentFailed > voidPayment[voided] > PaymentVoided
      > releaseStock > StockReleased > cancelOrder > OrderCancelled > cancelFulfillment, sendOrderCancelledNotification[sent] > end orderCancelled
review: [x] PASS (claude-opus, reports/review-S6.md)

- [x] T-32 bounded AFK scheduleFulfillment failed branch: Fulfillment FAILED with failureReason carrier_unavailable, emit FulfillmentFailed
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:178-188, ../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl:131-138
      test data: data.sql ORD-005 (postal 00000)
      tests: FulfillmentShippingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-11
- [x] T-33 bounded AFK voidPayment voided branch: load by orderId; from AUTHORIZED or CAPTURE_FAILED to VOIDED through the provider port, emit PaymentVoided; null when no Payment, no-op, no event, in any other state (AUTHORIZATION_REQUESTED, FAILED, VOIDED...)
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:236-252, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:160-164, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:236-244
      test data: data.sql ORD-007, ORD-012, ORD-002 and ORD-008 (no-op), ORD-016 (redelivery)
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-12
- [x] T-34 mechanical AFK releaseStock on PaymentVoided: CONFIRMED reservations released with PAYMENT_VOIDED, sold back to available
      model: ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:143-148
      test data: data.sql ORD-016
      tests: InventoryServiceTest
      done: grok grok-4.7
      blocked by: T-22
- [x] T-35 bounded AFK cancelFulfillment: load by orderId; SCHEDULED or READY_TO_SHIP to CANCELLED with cancellationReason = OrderCancelled.reason, emit FulfillmentCancelled; null when no Fulfillment, no-op, no event, when FAILED or CANCELLED
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:311-320, ../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl:116-119, ../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl:151-157
      test data: data.sql ORD-013 (SCHEDULED), ORD-024 (redelivery), ORD-019 (FAILED), ORD-014 (none)
      tests: FulfillmentShippingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-11
- [x] T-36 bounded AFK Flow test orderCancelled by fulfillment failure (postal 00000): Fulfillment FAILED, Payment VOIDED, stock back, Order CANCELLED, OrderCancelledNotificationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:178-188, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:236-266
      test data: data.sql SKU-002
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-25, T-32, T-33, T-34, T-35

## S7 orderCancelled by capture failed
path: FulfillmentScheduled > capturePayment[PaymentCaptureFailed] > PaymentCaptureFailed > voidPayment[voided] > PaymentVoided
      > releaseStock > StockReleased > cancelOrder > OrderCancelled > cancelFulfillment > FulfillmentCancelled, sendOrderCancelledNotification[sent] > end orderCancelled
review: [x] PASS (claude-opus, reports/review-S7.md)

- [x] T-37 bounded AFK capturePayment failure branch: CAPTURE_FAILED with failureReason capture_rejected, emit PaymentCaptureFailed; add the missing PaymentCaptureFailed -> voidPayment listener; redelivery on CAPTURE_FAILED or VOIDED is a no-op (no provider call, no event)
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:190-200, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:151-164, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:228-234
      test data: data.sql ORD-006 (pm_capture_fail), ORD-012, ORD-013
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-05, T-33
- [x] T-38 bounded AFK Flow test orderCancelled by capture failure (pm_capture_fail): Payment VOIDED, Fulfillment CANCELLED (FulfillmentCancelled), Order CANCELLED, OrderCancelledNotificationSent
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:190-200, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:311-320
      test data: data.sql SKU-002
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-36, T-37

## S8 orderCancelled by void refused
path: FulfillmentFailed > voidPayment[void-failed] > PaymentVoidFailed > releaseStock > StockReleased > cancelOrder > OrderCancelled
      > sendOrderCancelledNotification[sent] > end orderCancelled
review: [x] PASS (claude-opus, reports/review-S8.md)

- [x] T-39 bounded AFK voidPayment void-failed branch: the provider refuses (stand-in pm_void_fail): VOID_FAILED with voidFailedAt, failureReason keeps the void reason, emit PaymentVoidFailed; redelivery on VOID_FAILED is a no-op
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:241-252, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:160-164, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:246-252
      test data: data.sql ORD-025, ORD-026
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-33
- [x] T-40 mechanical AFK releaseStock on PaymentVoidFailed: releaseReason PAYMENT_VOID_FAILED
      model: ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:143-148
      test data: data.sql ORD-025
      tests: InventoryServiceTest
      done: grok grok-4.7
      blocked by: T-22
- [x] T-41 bounded AFK Flow test orderCancelled by void refused (pm_void_fail, postal 00000): Payment VOID_FAILED, Order CANCELLED with PAYMENT_VOID_FAILED, cancellation message mentions the hold
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:236-266, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:322-334
      test data: data.sql SKU-005
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-36, T-39, T-40

## S9 orderCancelled by reservation expired
path: ReservationExpired > expireReservation > getPaymentStatus[NoPaymentResult] > StockReleased > cancelOrder > OrderCancelled
      > sendOrderCancelledNotification[sent] > end orderCancelled; a late PaymentAuthorized > confirmOrder[stock-not-held|order-cancelled]
      > OrderConfirmationRejected > voidPayment[voided] > PaymentVoided > releaseStock (no-op)
review: [x] PASS (claude-opus fresh, reports/review-S9.md; SHOULD FIX -> T-65)

- [x] T-42 bounded AFK getPaymentStatus: NoPaymentResult when there is no Payment for the orderId, PaymentStartedResult otherwise (AUTHORIZATION_REQUESTED included)
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:293-297, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:80-104, ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:167
      test data: data.sql ORD-027 (none), ORD-028 and ORD-002 (started)
      tests: PaymentsProcessingServiceTest
      done: claude-sonnet sonnet
      blocked by: T-08
- [x] T-43 bounded AFK expireReservation: call getPaymentStatus; on NoPaymentResult the order's RESERVED lines become RELEASED (RESERVATION_EXPIRED), counters back, emit StockReleased; on PaymentStartedResult nothing; no-op, no event, when no line is RESERVED or the deadline has not passed
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:268-291, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:156-158
      test data: data.sql ORD-027 (release), ORD-028 (no release), ORD-002 (before deadline)
      tests: InventoryServiceTest
      done: claude-sonnet sonnet
      blocked by: T-22, T-42
- [x] T-44 advanced AFK ReservationExpired timer: a Quarkus @Scheduled job (quarkus-scheduler) polls RESERVED reservations past expiresAt by the Clock, every arcadia.timers.reservation-expired.every (30s), calls expireReservation per orderId; off in the test profile; a test triggers it directly
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:268-278
      test data: data.sql ORD-027, ORD-028
      tests: InventoryServiceTest, ReservationExpiredSchedulerTest
      done: claude-opus opus
      blocked by: T-43
- [x] T-45 bounded AFK confirmStockReservation NOT_HELD branch: when any line of the order is no longer RESERVED, nothing changes and StockReservationNotHeldResult is returned, no event
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:166-176, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:96-98
      test data: data.sql ORD-022
      tests: InventoryServiceTest
      done: claude-sonnet sonnet
      blocked by: T-09
- [x] T-46 bounded AFK confirmOrder rejected branches: Order CANCELLED (order-cancelled) or confirmStockReservation NOT_HELD (stock-not-held) emit OrderConfirmationRejected with the reason, the Order is unchanged
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:148-164, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:106-109, ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:178-184
      test data: data.sql ORD-021 (ORDER_CANCELLED), ORD-022 (STOCK_NOT_HELD)
      tests: OrdersCheckoutServiceTest
      done: claude-sonnet sonnet
      blocked by: T-10, T-45
- [x] T-47 advanced AFK Flow tests reservation expired: (a) no payment: stock released RESERVATION_EXPIRED, Order CANCELLED, OrderCancelledNotificationSent; (b) late authorization after expiry: OrderConfirmationRejected, Payment VOIDED, releaseStock a no-op, a single OrderCancelled; (c) decide with a test whether PaymentDeclined racing the reservation timer releases once (reservations are read without a lock; review-S3 NOT CHECKED)
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:268-309
      test data: data.sql ORD-027, ORD-021, ORD-022
      tests: PlaceOrderFlowTest
      done: claude-opus opus
      blocked by: T-25, T-33, T-44, T-46

## S10 notificationFailed
path: OrderCancelled > sendOrderCancelledNotification[failed] > NotificationDeliveryFailed > end notificationFailed
      (and the failed outcome of sendOrderConfirmation and sendStockUnavailableNotification)
review: [x] PASS (claude-opus, reports/review-S10.md)

- [x] T-48 bounded AFK Notification delivery failure for the three send commands: the sender fails (recipient @fail.invalid): Notification FAILED with failureReason, emit NotificationDeliveryFailed with the type
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:207-234, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:328-345, ../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl:135-145
      test data: data.sql ORD-015
      tests: NotificationsConsumerServiceTest
      done: claude-sonnet sonnet
      blocked by: T-19, T-24
- [x] T-49 bounded AFK Flow test notificationFailed: an order cancelled by decline whose customerEmail is @fail.invalid ends at NotificationDeliveryFailed type ORDER_CANCELLED
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:336-345
      test data: data.sql SKU-002
      tests: PlaceOrderFlowTest
      done: claude-sonnet sonnet
      blocked by: T-25, T-48

## S11 Polish
review: [x] PASS (claude-opus fresh, reports/review-S11.md)

- [x] T-50 bounded AFK getOrder read side: 200 with the order (data.sql id 1), 404 when absent, 400 for an invalid id, as OrdersCheckoutApiIntegrationTest expects
      model: ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:117, ../arcadia-editions-modulith-api/orders-checkout-openapi.yml
      test data: data.sql ORD-001
      tests: OrdersCheckoutApiIntegrationTest
      done: claude-sonnet sonnet
      blocked by: T-04
- [x] T-58 mechanical AFK S2 review cleanup: OrdersCheckoutApiIntegrationTest testStartOrderCheckout_409 waits with Awaitility (no hand-rolled poll loop), asserts exact quantities with SKU-004 (available 0) instead of availableQuantity <= 9, variable named for a StockUnavailable body; OrdersCheckoutServiceImpl drops the redundant event.setOrderId; PlaceOrderFlowTest javadoc names every end it covers and the stockGone test asserts unavailableItems; PaymentsProcessingServiceImpl voidPayment formatting (payment =paymentRepository); PlaceOrderFlowTest javadoc names notificationFailed too, the notificationFailed test asserts reason mailbox_unavailable, and NotificationDeliveryFailed is recorded in a list so the test proves exactly one (review-S10)
      tests: OrdersCheckoutApiIntegrationTest, OrdersCheckoutServiceTest, PlaceOrderFlowTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S2.md (standards)
      done: claude-sonnet sonnet
- [x] T-59 mechanical AFK cancelOrderConfirmedMovesToCancelledTest uses a CONFIRMED fixture (ORD-017 or ORD-004), so the CONFIRMED -> CANCELLED transition is proved (ORD-003 is CREATED)
      model: ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:112-114
      test data: data.sql ORD-017
      tests: OrdersCheckoutServiceTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S3.md (SHOULD FIX T-23)
      done: grok grok-4.7
- [x] T-60 bounded AFK PlaceOrderFlowTest helpers: one startCheckout(customer, email, paymentMethod, sku, qty, price) and one counters(sku) used by every flow test (no copies); the decline test also asserts the end event reason PAYMENT_DECLINED and Payment attemptCount 1 (no retry); javadoc names every end covered
      tests: PlaceOrderFlowTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S3.md (SHOULD FIX standards, NOTE T-25)
      done: claude-sonnet sonnet
- [x] T-61 mechanical AFK Test and service dedupe: releaseStock mapper checks as one parameterized test (event -> expected reason) next to one releaseStock service test; NotificationsConsumerServiceImpl one private send(notification, ...) for the three send commands
      tests: InventoryServiceTest, NotificationsConsumerServiceTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S3.md (NOTES standards)
      done: grok grok-4.7
- [x] T-62 bounded AFK S4 review: the retry flow test asserts PaymentProviderProbe.statusDuringAuthorize is AUTHORIZATION_REQUESTED (proves the commit before the provider call on a real transaction); PaymentRetryBackoff logs a scheduled task that throws; the backoff no-block assertion tolerates CI timing (no < 100 ms); PlaceOrderFlowTest javadoc lists every end covered; the retries-exhausted test counts 3 PaymentFailed and 1 PaymentRetryExhausted and checks the ORDER_CANCELLED notification SENT with sentAt (review-S5 notes); the fulfillment-failure test asserts cancelFulfillment stayed a no-op (cancelledAt null, no FulfillmentCancelled) (review-S6 note); the capture-failure test awaits FulfillmentCancelled (race: sibling async listeners of OrderCancelled), asserts the ORD-024 end shape (Payment failureReason capture_rejected and voidedAt, Fulfillment cancelledAt and cancellationReason PAYMENT_VOIDED, PaymentCaptureFailed reason) and no PaymentCaptured or OrderConfirmationSent for the order (review-S7 SHOULD FIX and note)
      tests: PlaceOrderFlowTest, PaymentsProcessingServiceTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S4.md (SHOULD FIX T-28, NOTES)
      blocked by: T-31, T-38, T-41
      done: claude-sonnet sonnet
- [x] T-63 bounded AFK voidPayment voided branch keeps the void reason: failureReason = input.reason (as the VOID_FAILED branch and the approved fixtures ORD-016/017/019 do); tests use a real reason (carrier_unavailable) and assert failureReason; the no-op test proves no provider call (count calls as the capture tests do)
      model: ../arcadia-editions-modulith-api/payments-processing-domain-model.zdl:160-164
      test data: data.sql ORD-016, ORD-007
      tests: PaymentsProcessingServiceTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S6.md (SHOULD FIX T-33)
      done: claude-sonnet sonnet
- [x] T-64 bounded AFK S8 review notes: the void-refused flow test asserts the ORD-026 end shape (Payment failureReason carrier_unavailable and voidFailedAt, PaymentVoidFailed reason and failedAt, Fulfillment failureReason, cancelFulfillment stayed a no-op) and uses its own customer id CUS-FLOW-009; the void-failed PaymentsProcessingServiceTest tests use a real reason (carrier_unavailable) and the VOID_FAILED redelivery test counts provider calls (0)
      tests: PlaceOrderFlowTest, PaymentsProcessingServiceTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S8.md (NOTES)
      blocked by: T-62, T-47
      done: claude-sonnet sonnet
- [x] T-65 advanced AFK Late authorization racing the reservation timer (timer commits first) must still void the payment: today confirmStockReservation reads lines without a lock, fails on @Version, confirmOrder rolls back with no OrderConfirmationRejected, the Payment stays AUTHORIZED forever. First a PlaceOrderFlowTest race test (pm_ok variant of race (c): authorization delivered after the timer releases); then the fix: lock the order reservation lines on read (PESSIMISTIC_WRITE custom finder used by confirmStockReservation, expireReservation, releaseStock), or treat the version failure as NOT_HELD; end state Payment VOIDED, one OrderCancelled, stock released once
      model: ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:148-164, ../arcadia-editions-architecture/business-flows/place-order-flow.zfl:236-245
      tests: PlaceOrderFlowTest, InventoryServiceTest, StockReservationRepositoryIntegrationTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S9.md (SHOULD FIX)
      done: claude-opus opus
- [x] T-66 mechanical AFK S9 review standards notes: InventoryServiceImpl imports the payments types (no fully qualified names); inventory ServicesInMemoryConfig composes the real payments in-memory context instead of a reflection Proxy with a static set; ReservationExpiredScheduler reads FlowProperties.timers() or the unused Timers mapping is removed; PlaceOrderFlowTest resets dropAuthorization after the test that sets it, and the notificationFailed test (T-49) uses its own customer id (not CUS-FLOW-002)
      tests: InventoryServiceTest, ReservationExpiredSchedulerTest, PlaceOrderFlowTest
      fixes: .zenwave/handoff/place-order-flow/reports/review-S9.md (NOTES standards)
      blocked by: T-65
      done: grok grok-4.7
- [x] T-51 mechanical AFK ModuleBoundariesTest (ArchUnit): each module accesses another only through its service interface, its dtos and its domain events (the @calls and @listener of the ZDLs); no module reaches into another's repository, impl or mappers
      model: ../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl:98-114, ../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl:143-158
      tests: ModuleBoundariesTest
      blocked by: T-47
      done: grok grok-4.7
