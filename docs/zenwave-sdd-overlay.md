# Arcadia Editions Modulith (Quarkus): ZenWave SDD overlay

What every zenwave-sdd skill and agent needs to know about this project: where the models are, its shape, its
commands, and where its test data is. `AGENTS.md` points here.

The placeholders marked `<after generation: ...>` and `<after test data: ...>` are filled in by the skill that
produces the fact (`zenwave-test-data` / `zenwave-test-scenarios` the test data row; `zenwave-gate-check` suggests the
full-suite duration).

## Where things are

Paths are relative to this repository's root. The models live in sibling repositories that must be cloned next to
this one: `../arcadia-editions-architecture` (flows) and `../arcadia-editions-modulith-api` (ZDL, OpenAPI). Same
models (and same `service-all` version) as `../arcadia-editions-modulith-service-java`, whose AFK loop already
implemented `place-order-flow` (reference only: never copy its Spring code blindly).

| What | Path |
|---|---|
| Business flows (ZFL) | `../arcadia-editions-architecture/business-flows/place-order-flow.zfl` (`place-order-business-flow.zfl` and `*.experimental.zfl` there are untracked drafts: ignore) |
| Domain models (ZDL), one per bounded context | `../arcadia-editions-modulith-api/*-domain-model.zdl` |
| API contracts | `../arcadia-editions-modulith-api/orders-checkout-openapi.yml` (no AsyncAPI: events are in-process CDI events) |
| Glossary and ADRs | none in this repository; decisions in "Project rules" below |
| Domain summary | none; the ZFL is the summary |
| Board of the flow in progress | `docs/tasks.md` (archived boards in `docs/tasks/`) |
| Model gap proposals | `docs/proposals/` |
| Test data and scenario matrix | `src/test/resources/data.sql` (header: scenario and coverage matrices, chains `ORD-001`..`ORD-028` with stock `SKU-001`..`SKU-005`, assumptions incl. the stand-in trigger values `pm_*` / postal `00000` / `@fail.invalid`, the fixed test "now" `2026-10-14T10:00:00Z` read by tests through a fixed `Clock`; loaded by `%test.quarkus.hibernate-orm.sql-load-script`) and `src/test/resources/data/jpa/<Entity>/<n>.json` |
| Generation script | `zenwave-scripts.zw` |
| Protected files | `JMoleculesArchitectureTest`, `DockerComposeInitializer`, `TestDataLoader`, `BaseQuarkusHttpTest`, `BaseRepositoryIntegrationTest`, `data.sql` and fixtures; every `*Repository.java` / `*RepositoryImpl.java` and its in-memory twin may only gain custom finders |

**`zenwave-scripts.zw` reads the models from a packaged artifact** (`@import(...)` and `classpath:/...`):

- artifact and version: the `@import(...)` line of `zenwave-scripts.zw`
  (`com.arcadiaeditions.modulith.application.arcadia-editions-modulith:service-all:0.10.3`; `pom.xml`
  `arcadia-models.version` must match), folder `com/arcadiaeditions/modulith/application/arcadia-editions-modulith/`;
- extract the models when their repository is not cloned:

  ```bash
  P=com/arcadiaeditions/modulith/application/arcadia-editions-modulith
  V=$(grep -o 'service-all:[^")]*' zenwave-scripts.zw | head -1 | cut -d: -f2)
  JAR=~/.m2/repository/$P/service-all/$V/service-all-$V.jar
  mkdir -p target/models && unzip -o -q -j "$JAR" "$P/*.zdl" "$P/*.yml" -d target/models
  ```

- staleness check (prints nothing when the packaged copy matches the working copy):
  `for f in ../arcadia-editions-modulith-api/*.zdl ../arcadia-editions-modulith-api/*-openapi.yml; do diff -q --strip-trailing-cr "$f" "target/models/$(basename "$f")"; done`
- repackage: release a new `service-all` version with the `artifact-release.yml` workflow of
  `arcadia-editions-modulith-api`, then bump `arcadia-models.version` in `pom.xml` and the `@import` of
  `zenwave-scripts.zw`. Local experiments: `bash ../arcadia-editions-modulith-api/package-local-service-all.sh`.

**The ZFL's `@zdl(...)` paths are written for the microservices layout.** In this modulith:

| ZFL `@zdl(...)` | ZDL file |
|---|---|
| `orders-checkout-api/domain-model.zdl` | `../arcadia-editions-modulith-api/orders-checkout-domain-model.zdl` |
| `catalog-inventory-api/domain-model.zdl` | `../arcadia-editions-modulith-api/catalog-inventory-domain-model.zdl` |
| `payments-processing-api/domain-model.zdl` | `../arcadia-editions-modulith-api/payments-processing-domain-model.zdl` |
| `fulfillment-shipping-api/domain-model.zdl` | `../arcadia-editions-modulith-api/fulfillment-shipping-domain-model.zdl` |
| `notifications-consumer-api/domain-model.zdl` | `../arcadia-editions-modulith-api/notifications-consumer-domain-model.zdl` |

`catalog-products-domain-model.zdl` is not in the flow; it is still a module of this service.

## Shape

- Deployment: **modulith** (bounded contexts are packages of one Quarkus app; in-process CDI events,
  `@Observes(during = AFTER_SUCCESS)` + `@Transactional(REQUIRES_NEW)`, no event publication registry; ZDL consumers
  use `@listener`).
- Code already in place: yes (`zenwave-tasks-from-code-and-models`). Generated with ZenWave SDK: yes
  (`quarkus-backend-application` 2.10.0-SNAPSHOT, zenwave-quarkus templates, from the zenwave-quarkus e2e archetype).
- Stack: Java 21, Quarkus 3.40.1, Hibernate ORM (Panache-free repositories), CDI, JAX-RS, MapStruct, jMolecules,
  Flyway (prod only), Maven wrapper (`./mvnw`).
- Persistence: `jpa` (PostgreSQL; Quarkus Dev Services start it in tests; `drop-and-create` + load script in
  dev/test).
- Organization prefix and packages: `com.arcadiaeditions` (ids `urn:com.arcadiaeditions:...`), modules
  `catalog.inventory`, `catalog.products`, `fulfillment.shipping`, `notifications.consumer`, `orders.checkout`,
  `payments.processing` (each with its own layout flavor: layered, simple, hexagonal); shared code in
  `com.arcadiaeditions.common`.

## Commands

```bash
# JDK and tools: Java 21+ on PATH, JBang (`jbang zw`), Docker
# regenerate after a model change: a HITL step, by the person (never the orchestrator or its workers).
# One call per plugin block of zenwave-scripts.zw (IDE play button, or the `jbang zw -p <Plugin> --deps ...` in README.md)
# compile, and collect MapStruct warnings
mkdir -p target && ./mvnw -q -DskipTests clean compile 2>&1 | tee target/compile.log
# focused tests of a task (the implementer runs only these)
./mvnw -q test -Dtest='<TestClass>' -Dsurefire.failIfNoSpecifiedTests=false
# full suite with integration tests and containers (once per slice review)
# about 2 to 5 minutes (106 s 2026-12-01 with images cached, 294 s with image pulls); needs Docker (Quarkus Dev
# Services start PostgreSQL). Failing tests do not stop it with -Dmaven.test.failure.ignore=true.
./mvnw -q verify
# known failing at the baseline (2026-12-01, models 0.10.3), each fixed by a board task:
#   ArchitectureTest (3 rules: archetype's hexagonal rules over the whole app) -> T-01
#   OrdersCheckoutApiControllerTest.startOrderCheckoutTest (NPE baseMapper) -> T-04, T-07
#   OrdersCheckoutApiIntegrationTest.testStartOrderCheckout_201 -> T-07, testStartOrderCheckout_409 -> T-18,
#     testGetOrder_200 / testGetOrder_400 -> T-50
#   flaky: {Notification,Order,Payment}RepositoryIntegrationTest.updateTest (Instant.now() nanos) -> T-02
# lint the models
bash .zenwave/bin/lint-zdl.sh --strict ../arcadia-editions-modulith-api
```

The orchestrator gives the workers the focused command (with the task's `tests:`) and the reviewer the full one.

## Project rules

- Naming conventions (ids, channels, topics): `.claude/skills/zenwave-grill-models/references/zenwave-languages/asyncapi-naming-conventions.md`
- ZDL/ZFL comments were LLM-generated and are not authoritative: cite structure (fields, inputs, annotations, ZFL
  edges) as evidence, never a comment alone.
- Decisions already taken that the models don't show (same as `../arcadia-editions-modulith-service-java`):
  - **Correlation by `orderId`.** `confirmOrder`, `cancelOrder`, `retryPayment`, `capturePayment` and `voidPayment`
    take an input carrying `orderId`; the service loads the aggregate with `findByOrderId(input.orderId)`.
  - **Payment retry data.** On `PaymentRetried`, `authorizePayment`'s input carries no payment data: the service
    loads the stored `Payment` by `orderId` (get-or-create). One `Payment` per order.
  - **Branch outcomes.** `@transition(to:)` names the happy-path target; alternative outcomes set their lifecycle
    state in code (e.g. capture failure → `CAPTURE_FAILED`).
  - **Reservation expiry.** A scheduler polls for reservations past their deadline (`expireReservation`); off in the
    `test` profile.
  - **Stock unavailable.** The order is not persisted; the request is answered 409 with the unavailable items.
    `StockUnavailable` still carries a generated `orderId` as correlation id.
  - **Prices.** The client's `items[].unitPrice` and `currency` are accepted as sent; `totalAmount` =
    Σ quantity × unitPrice.
  - **Listeners run asynchronously after commit** (person, 2026-12-01), like Spring Modulith
    `@ApplicationModuleListener`: after the publisher's commit, off the publishing thread (ManagedExecutor), each in
    its own transaction; POST start-checkout answers after its own commit, not after the whole flow (board T-05).
  - **Time.** Tests read a fixed "now" through an injected `java.time.Clock` (CDI producer; fixed in tests).
