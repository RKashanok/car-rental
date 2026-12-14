package com.crd.carrental.web.dto;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.service.ReserveCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.Objects;

@Schema(name = "CreateReservationRequest", description = "Request to reserve a car of a given type")
public record CreateReservationRequest(

        @NotNull
        @Schema(description = "Car type", example = "SUV")
        CarType carType,

        @NotNull
        @Schema(description = "Reservation start in ISO-8601 format with an offset",
                example = "2026-12-20T10:00:00Z")
        OffsetDateTime startDateTime,

        @Min(1)
        @Max(365)
        @Schema(description = "Number of 24-hour rental days", example = "3", minimum = "1", maximum = "365")
        int numberOfDays,

        @NotBlank
        @Size(max = 120)
        @Schema(description = "Customer name", example = "Jane Doe")
        String customerName,

        @NotBlank
        @Email
        @Size(max = 254)
        @Schema(description = "Customer email", example = "jane@example.com")
        String customerEmail
) {

    public ReserveCommand toCommand() {
        return new ReserveCommand(
                Objects.requireNonNull(carType, "carType"),
                Objects.requireNonNull(startDateTime, "startDateTime").toInstant(),
                numberOfDays,
                customerName,
                customerEmail);
    }
}
