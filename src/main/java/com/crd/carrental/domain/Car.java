package com.crd.carrental.domain;

import java.util.Objects;

public record Car(long id, CarType type, String licensePlate) {

    public Car {
        Objects.requireNonNull(type, "type");
        if (licensePlate == null || licensePlate.isBlank()) {
            throw new IllegalArgumentException("licensePlate must not be blank");
        }
    }
}
