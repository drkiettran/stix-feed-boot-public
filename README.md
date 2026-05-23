# stix-feed-boot-public

Spring Boot 3.3 reference implementation of the STIX 2.1 Indicator Feed Processor.
Same API contract as [stix-feed-raw-public](https://github.com/drkiettran/stix-feed-raw-public)
— intended to sit alongside it for direct comparison.

## What's in here

| Layer        | Approach                                                          |
| ------------ | ----------------------------------------------------------------- |
| HTTP server  | embedded Tomcat (Spring default)                                  |
| Routing      | `@RestController` annotations                                     |
| Filters      | Spring Security filter chain + custom `TraceIdFilter`             |
| JWT verify   | `spring-security-oauth2-resource-server` (zero code)              |
| JWT issue    | `jjwt` directly in `TokenIssuer`                                  |
| Validation   | `jakarta.validation` (`@Valid` + custom `@ValidIndicator`)        |
| JSON         | Spring's auto-configured Jackson                                  |
| Kafka producer | `spring-kafka` `KafkaTemplate`                                  |
| Storage      | `ConcurrentHashMap` (same as raw, kept identical for parity)      |
| Auth model   | `UserStore` with `BCryptPasswordEncoder`                           |
| OpenAPI/docs | `springdoc-openapi` (auto-generated from controllers)             |
| Health/Ready | `/health`, `/ready` controllers + Spring Boot Actuator at `/actuator/*` |
| Tests        | `@SpringBootTest` + `TestRestTemplate`                            |
| Coverage     | JaCoCo                                                            |

## Build and run on Ubuntu 24

```bash
java -version       # 21+
mvn -version        # 3.9+ (3.8 also works)
docker --version
docker compose version
```

### Run with Docker Compose

```bash
docker compose up --build
```

Service on `http://localhost:8080`. Kafka on `localhost:9094` (host) and
`kafka:9092` (compose network).

### Run locally without Docker

```bash
docker compose up -d kafka       # bring up just Kafka
mvn package
JWT_SECRET="this-is-a-32-byte-secret-for-dev!" \
  KAFKA_BOOTSTRAP_SERVERS="localhost:9094" \
  java -jar target/stix-feed-boot-public-1.0.0.jar
```

### Smoke test

```bash
./scripts/smoke.sh
```

### Tests + coverage

```bash
mvn clean test
xdg-open target/site/jacoco/index.html
```

## Environment variables

| Variable                  | Required | Default              |
| ------------------------- | -------- | -------------------- |
| `JWT_SECRET`              | yes      | —                    |
| `JWT_TTL_SECONDS`         | no       | `3600`               |
| `JWT_ISSUER`              | no       | `stix-feed-boot-public`     |
| `SERVER_PORT`             | no       | `8080`               |
| `KAFKA_BOOTSTRAP_SERVERS` | no       | `localhost:9092`     |
| `KAFKA_TOPIC`             | no       | `stix.indicators.v1` |

## Test users

| Username  | Password         | Roles               |
| --------- | ---------------- | ------------------- |
| `analyst` | `analyst-pass`   | `analyst`, `reader` |
| `reader`  | `reader-pass`    | `reader`            |
| `admin`   | `admin-pass`     | `analyst`, `reader` |

## API documentation

- Swagger UI:  http://localhost:8080/docs
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- OpenAPI YAML: http://localhost:8080/v3/api-docs.yaml

## Comparison with stix-feed-raw-public

| Concern              | stix-feed-raw-public       | stix-feed-boot-public                   | Notes                                              |
| -------------------- | ------------------- | -------------------------------- | -------------------------------------------------- |
| HTTP routing         | hand-rolled `Router`| `@RestController`                | annotation discovery vs explicit registration      |
| Validation           | `IndicatorValidator`| `@Valid` + `@ValidIndicator`     | declarative vs imperative                          |
| JWT verification     | ~80 LOC             | 0 LOC (config only)              | resource-server filter chain handles it             |
| JWT issuance         | ~30 LOC             | ~30 LOC                          | unchanged — Spring doesn't mint tokens by default  |
| Error handling       | `ErrorFilter`       | `@RestControllerAdvice`          | dispatch-based vs filter chain                     |
| Kafka producer       | manual config       | `KafkaTemplate` + YAML config    | declarative producer                               |
| OpenAPI docs         | hand-written YAML   | auto-generated from controllers  | code-first vs spec-first                           |
| Startup time         | ~1 second           | ~5–10 seconds                    | classpath scanning, autoconfig                     |
| Classpath size       | ~10 jars            | ~80 jars                         | includes Tomcat, Spring core, Boot autoconfig      |
| Application LOC      | ~1100               | ~700                             | framework absorbs ~35–40% of the boilerplate       |

## License

MIT License — see the `LICENSE` file at the project root for the full text.
