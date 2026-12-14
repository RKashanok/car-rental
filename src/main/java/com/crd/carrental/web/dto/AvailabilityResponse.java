package com.crd.carrental.web.dto;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.service.Availability;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "Availability", description = "Remaining cars of a type for a requested period")
public record AvailabilityResponse(
        @Schema(example = "SEDAN") CarType carType,
        Instant startTime,
        Instant endTime,
        @Schema(example = "3") int totalCars,
        @Schema(example = "2") int availableCars
) {

    public static AvailabilityResponse from(Availability availability) {
        return new AvailabilityResponse(
                availability.carType(),
                availability.startTime(),
                availability.endTime(),
                availability.totalCars(),
                availability.availableCars());
    }
}
