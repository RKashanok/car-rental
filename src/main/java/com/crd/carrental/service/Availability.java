package com.crd.carrental.service;

import com.crd.carrental.domain.CarType;

import java.time.Instant;

public record Availability(
        CarType carType,
        Instant startTime,
        Instant endTime,
        int totalCars,
        int availableCars
) {
}
