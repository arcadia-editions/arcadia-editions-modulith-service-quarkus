# Arcadia Editions Modulith (Quarkus)

The Arcadia Editions bounded contexts (orders checkout, catalog inventory, catalog products, payments processing, fulfillment shipping, notifications consumer) as one Java + Quarkus modulith. Same models as `arcadia-editions-modulith-service-java` / `-kotlin`, generated with the [zenwave-quarkus](https://github.com/ZenWave360/zenwave-quarkus) templates: JAX-RS, CDI, Hibernate ORM, MapStruct, Flyway.

Created from the zenwave-quarkus e2e archetype (`quarkus create` 3.40.1, see `zenwave-quarkus/docs/e2e-scaffold.md`). No AsyncAPI, no Kafka: modules talk through in-process CDI events (`@Observes(during = AFTER_SUCCESS)` + `@Transactional(REQUIRES_NEW)`), the Quarkus counterpart of Spring Modulith `@ApplicationModuleListener`, without an event publication registry.

## Run

Needs Java 21+, Maven, Docker.

```bash
./mvnw quarkus:dev                # Dev Services (Postgres); Swagger UI at http://localhost:8080/q/swagger-ui
docker compose up -d && ./mvnw quarkus:dev -Dquarkus.profile=dev,compose
./mvnw test
```

Prod profile: Flyway `migrate-at-start`, Hibernate `validate`. Reads `DB_URL`, `DB_USER`, `DB_PASSWORD`.

## Generate

Models: `com.arcadiaeditions.modulith.application.arcadia-editions-modulith:service-all` (from `arcadia-editions-modulith-api`). Plugins and options: [zenwave-scripts.zw](zenwave-scripts.zw). From the CLI (`mvn install` zenwave-quarkus first):

```bash
DEPS=io.zenwave360.sdk:quarkus-backend-application:2.10.0-SNAPSHOT,com.arcadiaeditions.modulith.application.arcadia-editions-modulith:service-all:0.10.3
jbang zw -d $DEPS -p BackendApplicationDefaultPlugin targetFolder=. \
  templates="new io.zenwave360.sdk.plugins.quarkus.BackendApplicationQuarkusTemplates" \
  zdlFile=classpath:/com/arcadiaeditions/modulith/application/arcadia-editions-modulith/orders-checkout-domain-model.zdl \
  basePackage=com.arcadiaeditions ...   # + the config options of zenwave-scripts.zw
```

`mvn generate-sources` generates the OpenAPI DTOs (models only) into `target/generated-sources/openapi`.
