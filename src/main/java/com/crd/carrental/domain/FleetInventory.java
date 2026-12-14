package com.crd.carrental.domain;

import jakarta.validation.constraints.NotNull;

public record FleetInventory(@NotNull CarType carType, int totalCars) {

    public FleetInventory {
        if (totalCars < 0) {
            throw new IllegalArgumentException("totalCars must not be negative");
        }
    }
}
