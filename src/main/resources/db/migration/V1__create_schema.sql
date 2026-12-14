CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE cars (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    car_type      varchar(16) NOT NULL,
    license_plate varchar(16) NOT NULL,
    CONSTRAINT cars_type_check CHECK (car_type IN ('SEDAN', 'SUV', 'VAN')),
    CONSTRAINT cars_license_plate_unique UNIQUE (license_plate)
);

CREATE INDEX idx_cars_type ON cars (car_type);

CREATE TABLE fleet_inventory (
    car_type   varchar(16) PRIMARY KEY,
    total_cars integer NOT NULL,
    CONSTRAINT fleet_inventory_type_check CHECK (car_type IN ('SEDAN', 'SUV', 'VAN')),
    CONSTRAINT fleet_inventory_total_check CHECK (total_cars >= 0)
);

CREATE TABLE reservations (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    car_id          bigint NOT NULL REFERENCES cars (id),
    customer_name   varchar(120) NOT NULL,
    customer_email  varchar(254) NOT NULL,
    start_time      timestamptz NOT NULL,
    end_time        timestamptz NOT NULL,
    number_of_days  integer NOT NULL,
    status          varchar(16) NOT NULL,
    created_at      timestamptz NOT NULL,
    cancelled_at    timestamptz,
    completed_at    timestamptz,
    CONSTRAINT reservations_days_check CHECK (number_of_days BETWEEN 1 AND 365),
    CONSTRAINT reservations_status_check CHECK (status IN ('CONFIRMED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT reservations_period_check CHECK (end_time > start_time),
    CONSTRAINT reservations_cancelled_at_check
        CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    CONSTRAINT reservations_completed_at_check
        CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);

ALTER TABLE reservations
    ADD CONSTRAINT reservations_no_overlap
    EXCLUDE USING gist (
        car_id WITH =,
        (tstzrange(start_time, end_time, '[)')) WITH &&
    )
    WHERE (status = 'CONFIRMED');

CREATE INDEX idx_reservations_car_id ON reservations (car_id);
CREATE INDEX idx_reservations_confirmed_window
    ON reservations (start_time, end_time)
    WHERE status = 'CONFIRMED';
