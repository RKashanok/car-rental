package com.crd.carrental.repository;

import com.crd.carrental.domain.Car;
import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.RentalPeriod;
import com.crd.carrental.domain.Reservation;
import com.crd.carrental.domain.ReservationStatus;
import com.crd.carrental.domain.exception.ReservationNotFoundException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public class ReservationRepository {

    private static final String SELECT_RESERVATION = """
            SELECT r.id, r.customer_name, r.customer_email, r.start_time, r.end_time,
                   r.number_of_days, r.status, r.created_at, r.cancelled_at, r.completed_at,
                   c.id AS car_id, c.car_type, c.license_plate
              FROM reservations r
              JOIN cars c ON c.id = r.car_id
            """;

    private static final RowMapper<Reservation> ROW_MAPPER = (rs, rowNum) -> new Reservation(
            rs.getLong("id"),
            new Car(
                    rs.getLong("car_id"),
                    CarType.valueOf(rs.getString("car_type")),
                    rs.getString("license_plate")),
            rs.getString("customer_name"),
            rs.getString("customer_email"),
            new RentalPeriod(
                    instant(rs, "start_time"),
                    instant(rs, "end_time"),
                    rs.getInt("number_of_days")),
            ReservationStatus.valueOf(rs.getString("status")),
            instant(rs, "created_at"),
            instant(rs, "cancelled_at"),
            instant(rs, "completed_at"));

    private final NamedParameterJdbcTemplate jdbc;

    public ReservationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Reservation> findById(long id) {
        List<Reservation> reservations = jdbc.query(
                SELECT_RESERVATION + " WHERE r.id = :id",
                new MapSqlParameterSource("id", id),
                ROW_MAPPER);
        return reservations.stream().findFirst();
    }

    /**
     * Locks the reservation row for the duration of the current transaction.
     * Used by cancellation/completion to make the state transition atomic.
     */
    public Optional<Reservation> findByIdForUpdate(long id) {
        List<Reservation> reservations = jdbc.query(
                SELECT_RESERVATION + " WHERE r.id = :id FOR UPDATE OF r",
                new MapSqlParameterSource("id", id),
                ROW_MAPPER);
        return reservations.stream().findFirst();
    }

    public Optional<CarType> findCarTypeById(long id) {
        List<String> types = jdbc.query("""
                SELECT c.car_type
                  FROM reservations r
                  JOIN cars c ON c.id = r.car_id
                 WHERE r.id = :id
                """, new MapSqlParameterSource("id", id), (rs, rowNum) -> rs.getString("car_type"));
        return types.stream().findFirst().map(CarType::valueOf);
    }

    public Set<Long> findOccupiedCarIds(CarType type, Instant startTime, Instant endTime) {
        MapSqlParameterSource params = windowParams(type, startTime, endTime);
        List<Long> ids = jdbc.query("""
                SELECT DISTINCT r.car_id
                  FROM reservations r
                  JOIN cars c ON c.id = r.car_id
                 WHERE c.car_type = :type
                   AND r.status = 'CONFIRMED'
                   AND r.start_time < :endTime
                   AND r.end_time > :startTime
                """, params, (rs, rowNum) -> rs.getLong("car_id"));
        return Set.copyOf(new HashSet<>(ids));
    }

    public int countOccupiedCars(CarType type, Instant startTime, Instant endTime) {
        Integer count = jdbc.queryForObject("""
                SELECT count(DISTINCT r.car_id)
                  FROM reservations r
                  JOIN cars c ON c.id = r.car_id
                 WHERE c.car_type = :type
                   AND r.status = 'CONFIRMED'
                   AND r.start_time < :endTime
                   AND r.end_time > :startTime
                """, windowParams(type, startTime, endTime), Integer.class);
        return count == null ? 0 : count;
    }

    public long insert(Reservation reservation) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("carId", reservation.car().id())
                .addValue("customerName", reservation.customerName())
                .addValue("customerEmail", reservation.customerEmail())
                .addValue("startTime", toOffsetDateTime(reservation.period().startTime()),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("endTime", toOffsetDateTime(reservation.period().endTime()),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("numberOfDays", reservation.period().numberOfDays())
                .addValue("status", reservation.status().name());
        addInstant(params, "createdAt", reservation.createdAt());
        addInstant(params, "cancelledAt", reservation.cancelledAt());
        addInstant(params, "completedAt", reservation.completedAt());

        Long id = jdbc.queryForObject("""
                INSERT INTO reservations
                    (car_id, customer_name, customer_email, start_time, end_time,
                     number_of_days, status, created_at, cancelled_at, completed_at)
                VALUES
                    (:carId, :customerName, :customerEmail, :startTime, :endTime,
                     :numberOfDays, :status, :createdAt, :cancelledAt, :completedAt)
                RETURNING id
                """, params, Long.class);
        if (id == null) {
            throw new IllegalStateException("Database did not return a reservation id");
        }
        return id;
    }

    public void update(Reservation reservation) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", reservation.id())
                .addValue("status", reservation.status().name());
        addInstant(params, "cancelledAt", reservation.cancelledAt());
        addInstant(params, "completedAt", reservation.completedAt());

        int updated = jdbc.update("""
                UPDATE reservations
                   SET status = :status,
                       cancelled_at = :cancelledAt,
                       completed_at = :completedAt
                 WHERE id = :id
                """, params);
        if (updated != 1) {
            throw new ReservationNotFoundException(reservation.id());
        }
    }

    private static MapSqlParameterSource windowParams(CarType type, Instant startTime, Instant endTime) {
        return new MapSqlParameterSource()
                .addValue("type", type.name())
                .addValue("startTime", toOffsetDateTime(startTime), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("endTime", toOffsetDateTime(endTime), Types.TIMESTAMP_WITH_TIMEZONE);
    }

    private static void addInstant(MapSqlParameterSource params, String name, Instant instant) {
        params.addValue(name, toOffsetDateTime(instant), Types.TIMESTAMP_WITH_TIMEZONE);
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
