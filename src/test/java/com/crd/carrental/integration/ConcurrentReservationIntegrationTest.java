package com.crd.carrental.integration;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.web.dto.AvailabilityResponse;
import com.crd.carrental.web.dto.CreateReservationRequest;
import com.crd.carrental.web.dto.ReservationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class ConcurrentReservationIntegrationTest extends AbstractIntegrationTest {

    @Test
    void neverExceedsFleetCapacityUnderConcurrentReservations() throws Exception {
        Instant start = futureStart();
        String requestBody = objectMapper.writeValueAsString(new CreateReservationRequest(
                CarType.SUV, start.atOffset(ZoneOffset.UTC), 2,
                "Concurrent Customer", "concurrent@example.com"));

        List<Integer> statuses = runConcurrently(10, () -> status(mockMvc.perform(
                post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn()));

        assertThat(statuses).hasSize(10);
        assertThat(Collections.frequency(statuses, 201)).isEqualTo(3);
        assertThat(Collections.frequency(statuses, 409)).isEqualTo(7);
        assertThat(statuses).allMatch(status -> status == 201 || status == 409);

        AvailabilityResponse availability = availability(CarType.SUV, start, 2);
        assertThat(availability.availableCars()).isZero();

        Integer confirmed = jdbc.getJdbcTemplate().queryForObject(
                "SELECT count(*) FROM reservations WHERE status = 'CONFIRMED'", Integer.class);
        assertThat(confirmed).isEqualTo(3);
    }

    @Test
    void concurrentCancellationOfSameReservationSucceedsExactlyOnce() throws Exception {
        Instant start = futureStart();
        ReservationResponse created = createReservation(
                CarType.SUV, start, 2, "Race Cancel", "race-cancel@example.com");

        List<Integer> statuses = runConcurrently(
                5, () -> status(cancelRequest(created.id())));

        assertThat(statuses).hasSize(5);
        assertThat(Collections.frequency(statuses, 200)).isEqualTo(1);
        assertThat(Collections.frequency(statuses, 409)).isEqualTo(4);
    }

    @FunctionalInterface
    private interface StatusAction {
        int call() throws Exception;
    }

    private static List<Integer> runConcurrently(int attempts, StatusAction action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch ready = new CountDownLatch(attempts);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < attempts; i++) {
                Callable<Integer> task = () -> {
                    ready.countDown();
                    if (!go.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting for the start gate");
                    }
                    return action.call();
                };
                futures.add(pool.submit(task));
            }

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(60, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            go.countDown();
            pool.shutdownNow();
        }
    }
}
