package com.crd.carrental.domain;

import com.crd.carrental.domain.exception.InvalidReservationStateException;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record Reservation(
        long id,
        @NotNull Car car,
        String customerName,
        String customerEmail,
        @NotNull RentalPeriod period,
        @NotNull ReservationStatus status,
        @NotNull Instant createdAt,
        Instant cancelledAt,
        Instant completedAt
) {

    public Reservation {
        if (customerName == null || customerName.isBlank()) {
            throw new IllegalArgumentException("customerName must not be blank");
        }
        if (customerEmail == null || customerEmail.isBlank()) {
            throw new IllegalArgumentException("customerEmail must not be blank");
        }
    }

    public static Reservation create(Car car,
                                     String customerName,
                                     String customerEmail,
                                     RentalPeriod period,
                                     Instant now) {
        return new Reservation(0L, car, customerName, customerEmail, period,
                ReservationStatus.CONFIRMED, now, null, null);
    }

    public Reservation withId(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("id must be positive");
        }
        return new Reservation(id, car, customerName, customerEmail, period,
                status, createdAt, cancelledAt, completedAt);
    }

    public Reservation cancel(@NotNull Instant now) {
        requireStatus(ReservationStatus.CONFIRMED, "cancel");
        return new Reservation(id, car, customerName, customerEmail, period,
                ReservationStatus.CANCELLED, createdAt, now, completedAt);
    }

    public Reservation complete(@NotNull Instant now) {
        requireStatus(ReservationStatus.CONFIRMED, "complete");
        if (now.isBefore(period.startTime())) {
            throw new InvalidReservationStateException(
                    "Reservation %d cannot be completed before its start time".formatted(id));
        }
        return new Reservation(id, car, customerName, customerEmail, period,
                ReservationStatus.COMPLETED, createdAt, cancelledAt, now);
    }

    public boolean isConfirmed() {
        return status == ReservationStatus.CONFIRMED;
    }

    private void requireStatus(ReservationStatus expected, String action) {
        if (status != expected) {
            throw new InvalidReservationStateException(
                    "Cannot %s reservation %d in status %s".formatted(action, id, status));
        }
    }
}
