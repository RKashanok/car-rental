package com.crd.carrental.domain.exception;

public class ReservationNotFoundException extends RuntimeException {

    private final long reservationId;

    public ReservationNotFoundException(long reservationId) {
        super("Reservation %d was not found".formatted(reservationId));
        this.reservationId = reservationId;
    }

    public long reservationId() {
        return reservationId;
    }
}
