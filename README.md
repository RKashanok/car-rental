# Car Rental Reservation Service

Simulated car rental system built with Spring Boot 4.2, Java 25, plain JDBC
(`NamedParameterJdbcTemplate`) and PostgreSQL. It supports reserving a car of a
given type at a requested start date/time for a number of days, canceling and
completing reservations, checking availability, and protecting against
overbooking under concurrent requests.

## Requirements covered

- Reserve a car of a given type (`SEDAN`, `SUV`, `VAN`) at a desired date/time
  for a requested number of days.
- The system is seeded on startup with 3 cars of each type (9 physical cars).
- Concurrent reservation requests cannot exceed the seeded fleet size.
- Unit tests and Testcontainers integration tests prove the behavior.

## Stack

- Java 25 / Spring Boot 4.2.0
- Spring Web MVC, Bean Validation
- Spring JDBC with `NamedParameterJdbcTemplate` and explicit SQL (no ORM)
- PostgreSQL 16, Flyway migrations
- springdoc-openapi 3.3.0 (Swagger UI)
- JUnit 5, AssertJ, Mockito, Testcontainers 2.x

## Run locally

PostgreSQL is exposed on host port **5433** to avoid clashing with a local
instance on 5432.

```bash
docker compose up -d
./mvnw spring-boot:run
```

Configuration can be overridden with environment variables:

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/carrental?createDatabaseIfNotExist=true` |
| `DB_USERNAME` | `carrental` |
| `DB_PASSWORD` | `carrental` |

The `createDatabaseIfNotExist=true` option lets the application create the
`carrental` database when the configured user has permission to do so.

Flyway initializes the database on startup:

- [V1__create_schema.sql](src/main/resources/db/migration/V1__create_schema.sql)
  creates the tables, indexes and constraints.
- [V2__seed_cars.sql](src/main/resources/db/migration/V2__seed_cars.sql) inserts
  three Sedans, three SUVs and three Vans, plus the matching
  `fleet_inventory` rows.

There is no application-level fleet reconciliation: initialization is a plain,
one-time SQL migration per database.

## API

Swagger UI: <http://localhost:8080/swagger-ui.html>  
OpenAPI JSON: <http://localhost:8080/v3/api-docs>

### Check availability

```bash
curl "http://localhost:8080/api/v1/availability?carType=SUV&startDateTime=2026-12-20T10:00:00Z&numberOfDays=3"
```

```json
{
  "carType": "SUV",
  "startTime": "2026-12-20T10:00:00Z",
  "endTime": "2026-12-23T10:00:00Z",
  "totalCars": 2,
  "availableCars": 2
}
```

### Create a reservation

The start must not be in the past. `numberOfDays` is `1..365`.

```bash
curl -i -X POST http://localhost:8080/api/v1/reservations \
  -H 'Content-Type: application/json' \
  -d '{
        "carType": "SUV",
        "startDateTime": "2026-12-20T10:00:00Z",
        "numberOfDays": 3,
        "customerName": "Jane Doe",
        "customerEmail": "jane@example.com"
      }'
```

`201 Created` with a `Location` header:

```json
{
  "id": 1,
  "carId": 4,
  "carType": "SUV",
  "licensePlate": "SUV-1",
  "startTime": "2026-12-20T10:00:00Z",
  "endTime": "2026-12-23T10:00:00Z",
  "numberOfDays": 3,
  "customerName": "Jane Doe",
  "customerEmail": "jane@example.com",
  "status": "CONFIRMED",
  "createdAt": "2026-12-14T11:00:00Z",
  "cancelledAt": null,
  "completedAt": null
}
```

### Fetch a reservation

```bash
curl http://localhost:8080/api/v1/reservations/1
```

### Cancel a reservation

```bash
curl -X POST http://localhost:8080/api/v1/reservations/1/cancel
```

Only `CONFIRMED` reservations can be cancelled. A second cancellation returns
`409 Conflict`. Cancellation frees the car immediately.

### Complete a reservation

```bash
curl -X POST http://localhost:8080/api/v1/reservations/1/complete
```

Only a `CONFIRMED` reservation whose rental has already started can be
completed. Completion marks the car as free, so early returns are supported.

### Error responses

Errors use RFC 9457 `ProblemDetail`:

| Status | Meaning |
|---|---|
| `400` | validation error, malformed body/parameter, start in the past |
| `404` | reservation not found |
| `409` | fleet exhausted, invalid state transition, concurrent conflict |

## Status lifecycle

```text
CONFIRMED ──cancel──────────────> CANCELLED
CONFIRMED ──complete (started)──> COMPLETED
```

`CANCELLED` and `COMPLETED` are terminal.

## Domain and persistence

- IDs are `bigint` identity columns; Java uses primitive `long`.
- `RentalPeriod` is a half-open interval `[startTime, endTime)`.
  A one-day rental is exactly 24 hours, so a reservation may start exactly when
  another ends.
- `Reservation` is immutable; state transitions return the next state.
- `ReservationRepository`, `CarRepository` and `FleetRepository` use plain SQL
  through `NamedParameterJdbcTemplate`.
- Flyway owns the schema and the startup seed
  (`src/main/resources/db/migration`).

## Concurrency control

Reservation creation uses two complementary layers.

### 1. Service-level JVM lock

`ReservationService` has one fair `ReentrantLock` per `CarType`
(`java.util.concurrent.locks`). The lock is acquired before calling the
`@Transactional` `ReservationTransactionService` and released after that call
returns. Because the transaction proxy commits before returning, the lock covers
the entire transaction without holding a database connection while waiting for
the lock. This:

- serializes all reservation writes for a type inside one JVM,
- provides FIFO fairness,
- keeps lock hold time explicit and bounded by a short database transaction.

The same lock is used for cancel/complete, after the reservation's car type is
looked up, so all state changes for a type are locally ordered.

### 2. Database lock and constraint

Inside the transaction, reservation creation executes:

```sql
SELECT total_cars
  FROM fleet_inventory
 WHERE car_type = :type
   FOR UPDATE;
```

This row is the per-type mutex. It coordinates **all application instances**
sharing the database, which JVM locks cannot do. Because the availability query
runs after this lock is acquired, it sees every previously committed
reservation.

The final safety net is a partial PostgreSQL GiST exclusion constraint:

```sql
ALTER TABLE reservations
    ADD CONSTRAINT reservations_no_overlap
    EXCLUDE USING gist (
        car_id WITH =,
        (tstzrange(start_time, end_time, '[)')) WITH &&
    )
    WHERE (status = 'CONFIRMED');
```

Even if application locking were bypassed, the database can never store two
overlapping `CONFIRMED` reservations for the same physical car. Cancelled and
completed rows leave the partial constraint and free the car.

### Deadlock analysis

- A reservation transaction locks exactly one `fleet_inventory` row.
- A cancel/complete transaction locks exactly one `reservations` row.
- Cancellation does not take the fleet lock, so it cannot deadlock with a
  reservation creation.
- Reservation creation only reads reservation rows (MVCC) and inserts a new one.
- No lock-order cycles exist.

### Availability reads

`GET /availability` is intentionally lock-free and informational. Under a
concurrent write it may be momentarily stale; the reservation transaction is
authoritative. A concurrent reservation either succeeds atomically or receives
`409`.

### Multi-instance behavior

Run multiple application instances against one PostgreSQL database:

- JVM locks are per instance and only reduce local contention.
- The `fleet_inventory` row lock serializes across instances.
- The exclusion constraint remains a hard invariant regardless of instance
  count.

## Tests

```bash
./mvnw test
```

Docker must be running: integration tests use Testcontainers (`postgres:16-alpine`).

### Unit tests

- `RentalPeriodTest` — day bounds, 24-hour end calculation, overlap and
  adjacent-period semantics.
- `ReservationTest` — immutable state transitions for cancel/complete.
- `ReservationServiceTest` — first-free-car selection, fleet exhaustion, type
  isolation, past-start rejection, cancellation/completion transitions, unknown
  reservations.

### Integration tests (Testcontainers + MockMvc)

Integration tests run the full Spring MVC stack in-process via MockMvc against a
real PostgreSQL Testcontainers database.

- `ApplicationContextIntegrationTest` — Flyway seeds three cars per type, and
  Swagger endpoints are available.
- `ReservationFlowIntegrationTest` — create/fetch/availability flow, fleet
  exhaustion, type isolation, half-open period boundaries, and the database
  exclusion-constraint backstop.
- `CancellationIntegrationTest` — cancellation frees capacity, rebooking,
  double cancellation (`409`) and unknown reservation (`404`).
- `ReservationCompletionIntegrationTest` — `COMPLETED` transition and terminal
  state.
- `ConcurrentReservationIntegrationTest` — 10 simultaneous requests against an
  SUV fleet of 3 produce exactly 3 successes and 7 conflicts; 5 simultaneous
  cancellations of one reservation produce exactly one success.

## Design notes / limitations

- No authentication, pricing, payments, customer accounts or event streaming.
- Reservation creation is not idempotent; a client retry after a timeout may
  create a second reservation if capacity remains.
- `GET /availability` does not lock; use the reservation response as the source
  of truth.
