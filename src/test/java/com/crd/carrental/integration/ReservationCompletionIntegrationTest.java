package com.crd.carrental.integration;

import com.crd.carrental.domain.ReservationStatus;
import com.crd.carrental.web.dto.ReservationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ReservationCompletionIntegrationTest extends AbstractIntegrationTest {

    @Test
    void completesAStartedReservationAndRejectsSecondCompletion() throws Exception {
        Instant pastStart = Instant.now().minus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Long carId = jdbc.getJdbcTemplate().queryForObject(
                "SELECT id FROM cars WHERE car_type = 'SUV' ORDER BY id LIMIT 1", Long.class);
        assertThat(carId).isNotNull();

        Long reservationId = jdbc.getJdbcTemplate().queryForObject("""
                INSERT INTO reservations
                    (car_id, customer_name, customer_email, start_time, end_time,
                     number_of_days, status, created_at)
                VALUES (?, ?, ?, ?, ?, 2, 'CONFIRMED', ?)
                RETURNING id
                """, Long.class,
                carId,
                "Returned Customer",
                "returned@example.com",
                OffsetDateTime.ofInstant(pastStart, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(pastStart.plus(2, ChronoUnit.DAYS), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC));
        assertThat(reservationId).isNotNull();

        ReservationResponse completed = complete(reservationId);

        assertThat(completed.status()).isEqualTo(ReservationStatus.COMPLETED);
        assertThat(completed.completedAt()).isNotNull();
        assertThat(completed.cancelledAt()).isNull();

        MvcResult secondCompletion = completeRequest(reservationId);
        assertThat(status(secondCompletion)).isEqualTo(409);
    }
}
