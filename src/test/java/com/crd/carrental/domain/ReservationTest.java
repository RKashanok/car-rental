package com.crd.carrental.domain;

import com.crd.carrental.domain.exception.InvalidReservationStateException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReservationTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final Car CAR = new Car(10L, CarType.SUV, "SUV-1");

    private static Reservation reservationStartingAt(Instant start) {
        return Reservation.create(
                CAR, "Jane Doe", "jane@example.com", RentalPeriod.of(start, 2), NOW);
    }

    @Test
    void createsConfirmedReservation() {
        Reservation reservation = reservationStartingAt(NOW.plus(1, ChronoUnit.DAYS));

        assertThat(reservation.id()).isZero();
        assertThat(reservation.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(reservation.cancelledAt()).isNull();
        assertThat(reservation.completedAt()).isNull();
        assertThat(reservation.isConfirmed()).isTrue();
    }

    @Test
    void assignsId() {
        Reservation reservation = reservationStartingAt(NOW.plus(1, ChronoUnit.DAYS)).withId(99L);

        assertThat(reservation.id()).isEqualTo(99L);
    }

    @Test
    void cancelsConfirmedReservation() {
        Reservation cancelled = reservationStartingAt(NOW.plus(1, ChronoUnit.DAYS)).cancel(NOW);

        assertThat(cancelled.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(cancelled.cancelledAt()).isEqualTo(NOW);
        assertThat(cancelled.completedAt()).isNull();
    }

    @Test
    void rejectsSecondCancellation() {
        Reservation cancelled = reservationStartingAt(NOW.plus(1, ChronoUnit.DAYS)).cancel(NOW);

        assertThatThrownBy(() -> cancelled.cancel(NOW))
                .isInstanceOf(InvalidReservationStateException.class);
    }

    @Test
    void completesStartedReservation() {
        Reservation started = reservationStartingAt(NOW.minus(1, ChronoUnit.DAYS));

        Reservation completed = started.complete(NOW);

        assertThat(completed.status()).isEqualTo(ReservationStatus.COMPLETED);
        assertThat(completed.completedAt()).isEqualTo(NOW);
        assertThat(completed.cancelledAt()).isNull();
    }

    @Test
    void rejectsCompletionBeforeStart() {
        Reservation future = reservationStartingAt(NOW.plus(1, ChronoUnit.DAYS));

        assertThatThrownBy(() -> future.complete(NOW))
                .isInstanceOf(InvalidReservationStateException.class)
                .hasMessageContaining("before its start time");
    }

    @Test
    void rejectsCompletionOfCancelledReservation() {
        Reservation cancelled = reservationStartingAt(NOW.minus(1, ChronoUnit.DAYS)).cancel(NOW);

        assertThatThrownBy(() -> cancelled.complete(NOW))
                .isInstanceOf(InvalidReservationStateException.class);
    }

    @Test
    void completedReservationIsTerminal() {
        Reservation completed = reservationStartingAt(NOW.minus(1, ChronoUnit.DAYS)).complete(NOW);

        assertThatThrownBy(() -> completed.cancel(NOW))
                .isInstanceOf(InvalidReservationStateException.class);
    }
}
