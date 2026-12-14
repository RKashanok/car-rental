package com.crd.carrental.web.dto;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.Reservation;
import com.crd.carrental.domain.ReservationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "Reservation", description = "A car reservation")
public record ReservationResponse(
        @Schema(example = "1") long id,
        @Schema(example = "4") long carId,
        @Schema(example = "SUV") CarType carType,
        @Schema(example = "SUV-1") String licensePlate,
        Instant startTime,
        Instant endTime,
        @Schema(example = "3") int numberOfDays,
        @Schema(example = "Jane Doe") String customerName,
        @Schema(example = "jane@example.com") String customerEmail,
        @Schema(example = "CONFIRMED") ReservationStatus status,
        Instant createdAt,
        Instant cancelledAt,
        Instant completedAt
) {

    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(
                reservation.id(),
                reservation.car().id(),
                reservation.car().type(),
                reservation.car().licensePlate(),
                reservation.period().startTime(),
                reservation.period().endTime(),
                reservation.period().numberOfDays(),
                reservation.customerName(),
                reservation.customerEmail(),
                reservation.status(),
                reservation.createdAt(),
                reservation.cancelledAt(),
                reservation.completedAt());
    }
}
