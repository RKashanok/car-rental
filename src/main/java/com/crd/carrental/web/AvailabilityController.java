package com.crd.carrental.web;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.service.Availability;
import com.crd.carrental.service.AvailabilityService;
import com.crd.carrental.web.dto.AvailabilityResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/v1/availability")
@Tag(name = "Availability", description = "Check remaining fleet capacity")
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    public AvailabilityController(AvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping
    @Operation(summary = "Check availability for a car type and period")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Availability calculated"),
            @ApiResponse(responseCode = "400", description = "Invalid query parameters")
    })
    public AvailabilityResponse availability(
            @RequestParam
            @Parameter(description = "Car type", example = "SUV")
            CarType carType,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @Parameter(description = "Start in ISO-8601 format with an offset",
                    example = "2026-12-20T10:00:00Z")
            OffsetDateTime startDateTime,

            @RequestParam
            @Parameter(description = "Number of 24-hour rental days", example = "3")
            int numberOfDays) {

        Availability availability = availabilityService.check(
                carType, startDateTime.toInstant(), numberOfDays);
        return AvailabilityResponse.from(availability);
    }
}
