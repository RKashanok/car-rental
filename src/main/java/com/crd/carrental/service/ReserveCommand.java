package com.crd.carrental.service;

import com.crd.carrental.domain.CarType;

import java.time.Instant;
import java.util.Objects;

public record ReserveCommand(
        CarType carType,
        Instant startTime,
        int numberOfDays,
        String customerName,
        String customerEmail
) {

    public ReserveCommand {
        Objects.requireNonNull(carType, "carType");
        Objects.requireNonNull(startTime, "startTime");
    }
}
