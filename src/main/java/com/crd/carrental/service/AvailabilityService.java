package com.crd.carrental.service;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.FleetInventory;
import com.crd.carrental.domain.RentalPeriod;
import com.crd.carrental.repository.FleetRepository;
import com.crd.carrental.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AvailabilityService {

    private final FleetRepository fleetRepository;
    private final ReservationRepository reservationRepository;

    public AvailabilityService(FleetRepository fleetRepository,
                               ReservationRepository reservationRepository) {
        this.fleetRepository = fleetRepository;
        this.reservationRepository = reservationRepository;
    }

    public Availability check(CarType carType, Instant startTime, int numberOfDays) {
        RentalPeriod period = RentalPeriod.of(startTime, numberOfDays);
        int totalCars = fleetRepository.findByType(carType)
                .map(FleetInventory::totalCars)
                .orElseThrow(() -> new IllegalStateException(
                        "Fleet inventory is not configured for " + carType));
        int occupiedCars = reservationRepository.countOccupiedCars(
                carType, period.startTime(), period.endTime());
        return new Availability(
                carType,
                period.startTime(),
                period.endTime(),
                totalCars,
                Math.max(0, totalCars - occupiedCars));
    }
}
