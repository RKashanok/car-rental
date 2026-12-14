package com.crd.carrental.repository;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.FleetInventory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class FleetRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public FleetRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<FleetInventory> findByType(CarType type) {
        List<FleetInventory> rows = jdbc.query("""
                SELECT car_type, total_cars
                  FROM fleet_inventory
                 WHERE car_type = :type
                """, Map.of("type", type.name()), (rs, rowNum) -> new FleetInventory(
                        CarType.valueOf(rs.getString("car_type")),
                        rs.getInt("total_cars")));
        return rows.stream().findFirst();
    }

    public Optional<FleetInventory> lockByTypeForUpdate(CarType type) {
        List<FleetInventory> rows = jdbc.query("""
                SELECT car_type, total_cars
                  FROM fleet_inventory
                 WHERE car_type = :type
                   FOR UPDATE
                """, Map.of("type", type.name()), (rs, rowNum) -> new FleetInventory(
                        CarType.valueOf(rs.getString("car_type")),
                        rs.getInt("total_cars")));
        return rows.stream().findFirst();
    }
}
