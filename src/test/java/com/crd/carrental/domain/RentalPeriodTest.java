package com.crd.carrental.domain;

import com.crd.carrental.domain.exception.InvalidReservationRequestException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RentalPeriodTest {

    private static final Instant START = Instant.parse("2026-12-20T10:00:00Z");

    @Test
    void computesEndTimeAsStartPlusDays() {
        RentalPeriod period = RentalPeriod.of(START, 3);

        assertThat(period.startTime()).isEqualTo(START);
        assertThat(period.endTime()).isEqualTo(START.plus(3, ChronoUnit.DAYS));
        assertThat(period.numberOfDays()).isEqualTo(3);
    }

    @Test
    void rejectsZeroDays() {
        assertThatThrownBy(() -> RentalPeriod.of(START, 0))
                .isInstanceOf(InvalidReservationRequestException.class)
                .hasMessageContaining("numberOfDays");
    }

    @Test
    void rejectsMoreThan365Days() {
        assertThatThrownBy(() -> RentalPeriod.of(START, 366))
                .isInstanceOf(InvalidReservationRequestException.class)
                .hasMessageContaining("numberOfDays");
    }

    @Test
    void rejectsStartTimeInThePast() {
        RentalPeriod period = RentalPeriod.of(START.minus(1, ChronoUnit.SECONDS), 2);

        assertThatThrownBy(() -> period.validateStartNotInPast(START))
                .isInstanceOf(InvalidReservationRequestException.class)
                .hasMessageContaining("past");
    }

    @Test
    void allowsStartTimeEqualToNow() {
        RentalPeriod period = RentalPeriod.of(START, 2);

        period.validateStartNotInPast(START);
    }

    @Test
    void allowsStartTimeInTheFuture() {
        RentalPeriod period = RentalPeriod.of(START.plus(1, ChronoUnit.HOURS), 2);

        period.validateStartNotInPast(START);
    }

}
