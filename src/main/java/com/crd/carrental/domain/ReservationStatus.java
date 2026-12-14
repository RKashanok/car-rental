package com.crd.carrental.domain;

public enum ReservationStatus {
    CONFIRMED,
    CANCELLED,
    COMPLETED;

    public boolean isTerminal() {
        return this != CONFIRMED;
    }
}
