package com.crd.carrental.service;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.Reservation;
import com.crd.carrental.domain.exception.ReservationNotFoundException;
import com.crd.carrental.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Reservation application service.
 *
 * <p>Concurrency control has two layers:</p>
 * <ol>
 *   <li>A fair {@link ReentrantLock} per car type serializes all reservation
 *       writes for that type within this JVM. The lock is acquired before the
 *       transactional collaborator is invoked and released after it returns.
 *       Since the collaborator is a Spring {@code @Transactional} proxy, the
 *       database commit happens before the call returns, so the lock spans the
 *       full transaction. This removes local contention and guarantees FIFO
 *       fairness without holding a database connection while waiting for the
 *       lock.</li>
 *   <li>Inside the transaction, a PostgreSQL {@code SELECT ... FOR UPDATE} on
 *       the type's single {@code fleet_inventory} row serializes the same
 *       operation across JVM instances. The partial GiST exclusion constraint
 *       is the final database-level guarantee.</li>
 * </ol>
 *
 * <p>The JVM locks alone would not be sufficient in a multi-instance
 * deployment; the database locks alone would not provide fair local ordering.</p>
 */
@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final ReservationTransactionService transactions;
    private final ReentrantLock[] typeLocks;

    public ReservationService(ReservationRepository reservationRepository,
                              ReservationTransactionService transactions) {
        this.reservationRepository = reservationRepository;
        this.transactions = transactions;
        this.typeLocks = new ReentrantLock[CarType.values().length];
        for (int i = 0; i < typeLocks.length; i++) {
            this.typeLocks[i] = new ReentrantLock(true);
        }
    }

    public Reservation reserve(ReserveCommand command) {
        Objects.requireNonNull(command, "command");
        return withTypeLock(command.carType(), () -> transactions.reserve(command));
    }

    public Reservation get(long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ReservationNotFoundException(id));
    }

    public Reservation cancel(long id) {
        CarType carType = reservationRepository.findCarTypeById(id)
                .orElseThrow(() -> new ReservationNotFoundException(id));
        return withTypeLock(carType, () -> transactions.cancel(id));
    }

    public Reservation complete(long id) {
        CarType carType = reservationRepository.findCarTypeById(id)
                .orElseThrow(() -> new ReservationNotFoundException(id));
        return withTypeLock(carType, () -> transactions.complete(id));
    }

    private <T> T withTypeLock(CarType carType, Supplier<T> action) {
        ReentrantLock lock = typeLocks[carType.ordinal()];
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
