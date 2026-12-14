package com.crd.carrental.integration;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.ReservationStatus;
import com.crd.carrental.web.dto.AvailabilityResponse;
import com.crd.carrental.web.dto.ReservationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReservationFlowIntegrationTest extends AbstractIntegrationTest {

    @Test
    void reservesCarAndReducesAvailability() throws Exception {
        Instant start = futureStart();

        AvailabilityResponse before = availability(CarType.SEDAN, start, 2);
        assertThat(before.totalCars()).isEqualTo(3);
        assertThat(before.availableCars()).isEqualTo(3);

        MvcResult response = createReservationRequest(
                CarType.SEDAN, start, 2, "Alice", "alice@example.com");
        assertThat(status(response)).isEqualTo(201);

        ReservationResponse created = body(response, ReservationResponse.class);
        assertThat(created.id()).isPositive();
        assertThat(created.carType()).isEqualTo(CarType.SEDAN);
        assertThat(created.licensePlate()).startsWith("SEDAN-");
        assertThat(created.startTime()).isEqualTo(start);
        assertThat(created.endTime()).isEqualTo(start.plus(2, ChronoUnit.DAYS));
        assertThat(created.numberOfDays()).isEqualTo(2);
        assertThat(created.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(created.cancelledAt()).isNull();
        assertThat(created.completedAt()).isNull();
        assertThat(response.getResponse().getHeader("Location"))
                .endsWith("/api/v1/reservations/" + created.id());

        MvcResult fetched = getReservationRequest(created.id());
        assertThat(status(fetched)).isEqualTo(200);
        ReservationResponse fetchedBody = body(fetched, ReservationResponse.class);
        assertThat(fetchedBody.id()).isEqualTo(created.id());
        assertThat(fetchedBody.carId()).isEqualTo(created.carId());
        assertThat(fetchedBody.licensePlate()).isEqualTo(created.licensePlate());
        assertThat(fetchedBody.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(fetchedBody.startTime()).isEqualTo(start);

        AvailabilityResponse after = availability(CarType.SEDAN, start, 2);
        assertThat(after.availableCars()).isEqualTo(2);
    }

    @Test
    void rejectsReservationWhenFleetIsExhaustedButKeepsOtherTypesAvailable() throws Exception {
        Instant start = futureStart();

        for (int i = 0; i < 3; i++) {
            createReservation(
                    CarType.SEDAN, start, 2, "Customer " + i, "customer" + i + "@example.com");
        }

        MvcResult fourth = createReservationRequest(
                CarType.SEDAN, start, 2, "Overflow", "overflow@example.com");
        assertThat(status(fourth)).isEqualTo(409);
        assertThat(fourth.getResponse().getContentType()).isNotNull();
        assertThat(content(fourth)).contains("No cars available");

        AvailabilityResponse sedanAvailability = availability(CarType.SEDAN, start, 2);
        assertThat(sedanAvailability.availableCars()).isZero();

        createReservation(CarType.SUV, start, 2, "Suv Customer", "suv@example.com");
    }

    @Test
    void treatsPeriodsAsHalfOpenIntervals() throws Exception {
        Instant start = futureStart();

        for (int i = 0; i < 3; i++) {
            createReservation(
                    CarType.VAN, start, 1, "First " + i, "first" + i + "@example.com");
        }

        createReservation(
                CarType.VAN, start.plus(1, ChronoUnit.DAYS), 1, "Adjacent", "adjacent@example.com");

        MvcResult overlapping = createReservationRequest(
                CarType.VAN, start.plus(12, ChronoUnit.HOURS), 1, "Overlap", "overlap@example.com");
        assertThat(status(overlapping)).isEqualTo(409);
    }

    @Test
    void databaseConstraintRejectsDirectlyInsertedOverlap() throws Exception {
        Instant start = futureStart();
        ReservationResponse created = createReservation(
                CarType.VAN, start, 2, "Constraint", "constraint@example.com");

        assertThatThrownBy(() -> jdbc.getJdbcTemplate().update("""
                INSERT INTO reservations
                    (car_id, customer_name, customer_email, start_time, end_time,
                     number_of_days, status, created_at)
                VALUES (?, ?, ?, ?, ?, 1, 'CONFIRMED', ?)
                """,
                created.carId(),
                "Direct Insert",
                "direct@example.com",
                OffsetDateTime.ofInstant(start.plus(12, ChronoUnit.HOURS), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(start.plus(36, ChronoUnit.HOURS), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
