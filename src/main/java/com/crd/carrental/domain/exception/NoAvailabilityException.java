package com.crd.carrental.domain.exception;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.RentalPeriod;

public class NoAvailabilityException extends RuntimeException {

    private final CarType carType;
    private final RentalPeriod period;
    private final int totalCars;

    public NoAvailabilityException(CarType carType, RentalPeriod period, int totalCars) {
        super("No %s available from %s to %s (fleet size: %d)"
                .formatted(carType, period.startTime(), period.endTime(), totalCars));
        this.carType = carType;
        this.period = period;
        this.totalCars = totalCars;
    }

    public CarType carType() {
        return carType;
    }

    public RentalPeriod period() {
        return period;
    }

    public int totalCars() {
        return totalCars;
    }
}
