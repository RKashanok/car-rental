package com.crd.carrental.domain;

import jakarta.validation.constraints.NotNull;

public record Car(long id, @NotNull CarType type, String licensePlate) {

    public Car {
        if (licensePlate == null || licensePlate.isBlank()) {
            throw new IllegalArgumentException("licensePlate must not be blank");
        }
    }
}
