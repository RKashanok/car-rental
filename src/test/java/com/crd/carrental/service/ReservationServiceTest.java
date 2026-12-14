package com.crd.carrental.service;

import com.crd.carrental.domain.Car;
import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.FleetInventory;
import com.crd.carrental.domain.RentalPeriod;
import com.crd.carrental.domain.Reservation;
import com.crd.carrental.domain.ReservationStatus;
import com.crd.carrental.domain.exception.InvalidReservationRequestException;
import com.crd.carrental.domain.exception.InvalidReservationStateException;
import com.crd.carrental.domain.exception.NoAvailabilityException;
import com.crd.carrental.domain.exception.ReservationNotFoundException;
import com.crd.carrental.repository.CarRepository;
import com.crd.carrental.repository.FleetRepository;
import com.crd.carrental.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant FUTURE = NOW.plus(1, ChronoUnit.DAYS);

    @Mock
    private FleetRepository fleetRepository;
    @Mock
    private CarRepository carRepository;
    @Mock
    private ReservationRepository reservationRepository;

    private ReservationService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        ReservationTransactionService transactionService = new ReservationTransactionService(
                fleetRepository, carRepository, reservationRepository, clock);
        service = new ReservationService(reservationRepository, transactionService);
    }

    @Test
    void reservesFirstFreeCarOfRequestedType() {
        Car occupiedCar = new Car(1L, CarType.SUV, "SUV-1");
        Car freeCar = new Car(2L, CarType.SUV, "SUV-2");
        when(fleetRepository.lockByTypeForUpdate(CarType.SUV))
                .thenReturn(Optional.of(new FleetInventory(CarType.SUV, 2)));
        when(carRepository.findByType(CarType.SUV)).thenReturn(List.of(occupiedCar, freeCar));
        when(reservationRepository.findOccupiedCarIds(
                CarType.SUV, FUTURE, FUTURE.plus(2, ChronoUnit.DAYS)))
                .thenReturn(Set.of(occupiedCar.id()));
        when(reservationRepository.insert(any(Reservation.class))).thenReturn(42L);

        Reservation result = service.reserve(command(CarType.SUV, FUTURE, 2));

        assertThat(result.id()).isEqualTo(42L);
        assertThat(result.car()).isEqualTo(freeCar);
        assertThat(result.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(result.period().endTime()).isEqualTo(FUTURE.plus(2, ChronoUnit.DAYS));
        verify(reservationRepository).insert(
                org.mockito.ArgumentMatchers.argThat(r -> r.car().equals(freeCar)));
    }

    @Test
    void rejectsReservationWhenAllCarsOfTypeAreOccupied() {
        Car first = new Car(1L, CarType.SUV, "SUV-1");
        Car second = new Car(2L, CarType.SUV, "SUV-2");
        when(fleetRepository.lockByTypeForUpdate(CarType.SUV))
                .thenReturn(Optional.of(new FleetInventory(CarType.SUV, 2)));
        when(carRepository.findByType(CarType.SUV)).thenReturn(List.of(first, second));
        when(reservationRepository.findOccupiedCarIds(any(), any(), any()))
                .thenReturn(Set.of(first.id(), second.id()));

        assertThatThrownBy(() -> service.reserve(command(CarType.SUV, FUTURE, 2)))
                .isInstanceOf(NoAvailabilityException.class);

        verify(reservationRepository, never()).insert(any(Reservation.class));
    }

    @Test
    void rejectsReservationWhenFleetCapacityIsZero() {
        when(fleetRepository.lockByTypeForUpdate(CarType.VAN))
                .thenReturn(Optional.of(new FleetInventory(CarType.VAN, 0)));

        assertThatThrownBy(() -> service.reserve(command(CarType.VAN, FUTURE, 1)))
                .isInstanceOf(NoAvailabilityException.class);

        verifyNoInteractions(carRepository, reservationRepository);
    }

    @Test
    void rejectsStartTimeInThePast() {
        assertThatThrownBy(() -> service.reserve(
                command(CarType.SEDAN, NOW.minus(1, ChronoUnit.SECONDS), 1)))
                .isInstanceOf(InvalidReservationRequestException.class)
                .hasMessageContaining("past");

        verifyNoInteractions(fleetRepository, carRepository, reservationRepository);
    }

    @Test
    void locksAndQueriesOnlyTheRequestedCarType() {
        Car sedan = new Car(20L, CarType.SEDAN, "SEDAN-1");
        when(fleetRepository.lockByTypeForUpdate(CarType.SEDAN))
                .thenReturn(Optional.of(new FleetInventory(CarType.SEDAN, 3)));
        when(carRepository.findByType(CarType.SEDAN)).thenReturn(List.of(sedan));
        when(reservationRepository.findOccupiedCarIds(eq(CarType.SEDAN), any(), any()))
                .thenReturn(Set.of());
        when(reservationRepository.insert(any(Reservation.class))).thenReturn(7L);

        Reservation result = service.reserve(command(CarType.SEDAN, FUTURE, 1));

        assertThat(result.car()).isEqualTo(sedan);
        verify(fleetRepository).lockByTypeForUpdate(CarType.SEDAN);
        verify(fleetRepository, never()).lockByTypeForUpdate(CarType.SUV);
    }

    @Test
    void cancelsConfirmedReservation() {
        Reservation confirmed = confirmedReservation(7L, FUTURE);
        when(reservationRepository.findCarTypeById(7L)).thenReturn(Optional.of(CarType.SUV));
        when(reservationRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(confirmed));

        Reservation result = service.cancel(7L);

        assertThat(result.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(result.cancelledAt()).isEqualTo(NOW);
        verify(reservationRepository).update(result);
    }

    @Test
    void rejectsSecondCancellation() {
        Reservation cancelled = confirmedReservation(7L, FUTURE).cancel(NOW);
        when(reservationRepository.findCarTypeById(7L)).thenReturn(Optional.of(CarType.SUV));
        when(reservationRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> service.cancel(7L))
                .isInstanceOf(InvalidReservationStateException.class);

        verify(reservationRepository, never()).update(any(Reservation.class));
    }

    @Test
    void completesStartedReservation() {
        Reservation started = confirmedReservation(9L, NOW.minus(1, ChronoUnit.DAYS));
        when(reservationRepository.findCarTypeById(9L)).thenReturn(Optional.of(CarType.SUV));
        when(reservationRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(started));

        Reservation result = service.complete(9L);

        assertThat(result.status()).isEqualTo(ReservationStatus.COMPLETED);
        assertThat(result.completedAt()).isEqualTo(NOW);
        verify(reservationRepository).update(result);
    }

    @Test
    void rejectsCompletionBeforeRentalStart() {
        Reservation future = confirmedReservation(11L, FUTURE);
        when(reservationRepository.findCarTypeById(11L)).thenReturn(Optional.of(CarType.SUV));
        when(reservationRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(future));

        assertThatThrownBy(() -> service.complete(11L))
                .isInstanceOf(InvalidReservationStateException.class);

        verify(reservationRepository, never()).update(any(Reservation.class));
    }

    @Test
    void returnsNotFoundForUnknownReservationOnCancel() {
        when(reservationRepository.findCarTypeById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(99L))
                .isInstanceOf(ReservationNotFoundException.class);

        verify(reservationRepository, never()).findByIdForUpdate(99L);
    }

    @Test
    void returnsNotFoundForUnknownReservationOnGet() {
        when(reservationRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(404L))
                .isInstanceOf(ReservationNotFoundException.class);
    }

    private static ReserveCommand command(CarType type, Instant start, int days) {
        return new ReserveCommand(type, start, days, "Jane Doe", "jane@example.com");
    }

    private static Reservation confirmedReservation(long id, Instant start) {
        return Reservation.create(
                new Car(1L, CarType.SUV, "SUV-1"),
                "Jane Doe",
                "jane@example.com",
                RentalPeriod.of(start, 2),
                NOW)
                .withId(id);
    }
}
