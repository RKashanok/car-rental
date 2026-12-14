package com.crd.carrental.integration;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.web.dto.AvailabilityResponse;
import com.crd.carrental.web.dto.CreateReservationRequest;
import com.crd.carrental.web.dto.ReservationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Shared PostgreSQL container for the integration suite. Requests go through
 * the full Spring MVC stack via MockMvc; the database is a real PostgreSQL
 * container.
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected NamedParameterJdbcTemplate jdbc;

    @BeforeEach
    void cleanReservations() {
        jdbc.getJdbcTemplate().update("DELETE FROM reservations");
    }

    protected Instant futureStart() {
        return Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    }

    protected MvcResult createReservationRequest(
            CarType carType, Instant start, int days, String name, String email) throws Exception {
        CreateReservationRequest request = new CreateReservationRequest(
                carType, start.atOffset(ZoneOffset.UTC), days, name, email);
        return mockMvc.perform(post("/api/v1/reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andReturn();
    }

    protected ReservationResponse createReservation(
            CarType carType, Instant start, int days, String name, String email) throws Exception {
        MvcResult result = createReservationRequest(carType, start, days, name, email);
        assertThat(status(result)).isEqualTo(201);
        return body(result, ReservationResponse.class);
    }

    protected MvcResult getReservationRequest(long id) throws Exception {
        return mockMvc.perform(get("/api/v1/reservations/{id}", id)
                .accept(MediaType.APPLICATION_JSON))
                .andReturn();
    }

    protected MvcResult availabilityRequest(CarType carType, Instant start, int days) throws Exception {
        return mockMvc.perform(get("/api/v1/availability")
                .queryParam("carType", carType.name())
                .queryParam("startDateTime", start.toString())
                .queryParam("numberOfDays", Integer.toString(days))
                .accept(MediaType.APPLICATION_JSON))
                .andReturn();
    }

    protected AvailabilityResponse availability(
            CarType carType, Instant start, int days) throws Exception {
        MvcResult result = availabilityRequest(carType, start, days);
        assertThat(status(result)).isEqualTo(200);
        return body(result, AvailabilityResponse.class);
    }

    protected MvcResult cancelRequest(long id) throws Exception {
        return mockMvc.perform(post("/api/v1/reservations/{id}/cancel", id)
                .accept(MediaType.APPLICATION_JSON))
                .andReturn();
    }

    protected ReservationResponse cancel(long id) throws Exception {
        MvcResult result = cancelRequest(id);
        assertThat(status(result)).isEqualTo(200);
        return body(result, ReservationResponse.class);
    }

    protected MvcResult completeRequest(long id) throws Exception {
        return mockMvc.perform(post("/api/v1/reservations/{id}/complete", id)
                .accept(MediaType.APPLICATION_JSON))
                .andReturn();
    }

    protected ReservationResponse complete(long id) throws Exception {
        MvcResult result = completeRequest(id);
        assertThat(status(result)).isEqualTo(200);
        return body(result, ReservationResponse.class);
    }

    protected static int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    protected static String content(MvcResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    protected <T> T body(MvcResult result, Class<T> type) throws Exception {
        return objectMapper.readValue(content(result), type);
    }
}
