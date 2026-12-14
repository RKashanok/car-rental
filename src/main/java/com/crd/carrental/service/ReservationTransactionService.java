package com.crd.carrental.service;

import com.crd.carrental.domain.Car;
import com.crd.carrental.domain.FleetInventory;
import com.crd.carrental.domain.RentalPeriod;
import com.crd.carrental.domain.Reservation;
import com.crd.carrental.domain.exception.NoAvailabilityException;
import com.crd.carrental.domain.exception.ReservationNotFoundException;
import com.crd.carrental.repository.CarRepository;
import com.crd.carrental.repository.FleetRepository;
import com.crd.carrental.repository.ReservationRepository;

import jakarta.validation.constraints.NotNull;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * Database transaction boundary for reservation writes.
 *
 * <p>This is a separate bean on purpose: {@link ReservationService} acquires
 * its per-type {@link java.util.concurrent.locks.ReentrantLock} before calling
 * these methods. Because the Spring transaction proxy commits before control
 * returns to the caller, the caller's lock is held across the commit as well
 * as the database work.</p>
 */
@Service
public class ReservationTransactionService {

    private final FleetRepository fleetRepository;
    private final CarRepository carRepository;
    private final ReservationRepository reservationRepository;
    private final Clock clock;

    @Autowired
    public ReservationTransactionService(FleetRepository fleetRepository,
                                         CarRepository carRepository,
                                         ReservationRepository reservationRepository) {
        this(fleetRepository, carRepository, reservationRepository, Clock.systemUTC());
    }

    ReservationTransactionService(FleetRepository fleetRepository,
                                  CarRepository carRepository,
                                  ReservationRepository reservationRepository,
                                  Clock clock) {
        this.fleetRepository = fleetRepository;
        this.carRepository = carRepository;
        this.reservationRepository = reservationRepository;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Transactional
    public Reservation reserve(@NotNull ReserveCommand command) {
        Instant now = clock.instant();
        RentalPeriod period = RentalPeriod.of(command.startTime(), command.numberOfDays());
        period.validateStartNotInPast(now);

        int totalCars = fleetRepository.lockByTypeForUpdate(command.carType())
                .map(FleetInventory::totalCars)
                .orElseThrow(() -> new IllegalStateException(
                        "Fleet inventory is not configured for " + command.carType()));
        if (totalCars == 0) {
            throw new NoAvailabilityException(command.carType(), period, totalCars);
        }

        Set<Long> occupiedCarIds = reservationRepository.findOccupiedCarIds(
                command.carType(), period.startTime(), period.endTime());
        Car car = carRepository.findByType(command.carType()).stream()
                .filter(candidate -> !occupiedCarIds.contains(candidate.id()))
                .findFirst()
                .orElseThrow(() -> new NoAvailabilityException(
                        command.carType(), period, totalCars));

        Reservation draft = Reservation.create(
                car, command.customerName(), command.customerEmail(), period, now);
        long id = reservationRepository.insert(draft);
        return draft.withId(id);
    }

    @Transactional
    public Reservation cancel(long id) {
        Reservation reservation = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ReservationNotFoundException(id));
        Reservation cancelled = reservation.cancel(clock.instant());
        reservationRepository.update(cancelled);
        return cancelled;
    }

    @Transactional
    public Reservation complete(long id) {
        Reservation reservation = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ReservationNotFoundException(id));
        Reservation completed = reservation.complete(clock.instant());
        reservationRepository.update(completed);
        return completed;
    }
}
