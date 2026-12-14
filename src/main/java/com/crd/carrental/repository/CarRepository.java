package com.crd.carrental.repository;

import com.crd.carrental.domain.Car;
import com.crd.carrental.domain.CarType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class CarRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CarRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Car> findByType(CarType type) {
        return jdbc.query("""
                SELECT id, car_type, license_plate
                  FROM cars
                 WHERE car_type = :type
                 ORDER BY id
                """, new MapSqlParameterSource("type", type.name()),
                (rs, rowNum) -> new Car(
                        rs.getLong("id"),
                        CarType.valueOf(rs.getString("car_type")),
                        rs.getString("license_plate")));
    }
}
