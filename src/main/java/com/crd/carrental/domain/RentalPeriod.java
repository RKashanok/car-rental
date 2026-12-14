package com.crd.carrental.domain;

import com.crd.carrental.domain.exception.InvalidReservationRequestException;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public record RentalPeriod(@NotNull Instant startTime, @NotNull Instant endTime, int numberOfDays) {

    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 365;

    public RentalPeriod {
        validateDays(numberOfDays);
        if (!endTime.isAfter(startTime)) {
            throw new InvalidReservationRequestException("endTime must be after startTime");
        }
    }

    public static RentalPeriod of(@NotNull Instant startTime, int numberOfDays) {
        validateDays(numberOfDays);
        return new RentalPeriod(
                startTime,
                startTime.plus(numberOfDays, ChronoUnit.DAYS),
                numberOfDays);
    }

    public void validateStartNotInPast(Instant now) {
        Objects.requireNonNull(now, "now");
        if (startTime.isBefore(now)) {
            throw new InvalidReservationRequestException("startTime must not be in the past");
        }
    }

    private static void validateDays(int numberOfDays) {
        if (numberOfDays < MIN_DAYS || numberOfDays > MAX_DAYS) {
            throw new InvalidReservationRequestException(
                    "numberOfDays must be between " + MIN_DAYS + " and " + MAX_DAYS);
        }
    }
}
