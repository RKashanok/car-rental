package com.crd.carrental.integration;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.domain.ReservationStatus;
import com.crd.carrental.web.dto.AvailabilityResponse;
import com.crd.carrental.web.dto.ReservationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class CancellationIntegrationTest extends AbstractIntegrationTest {

    @Test
    void cancellationFreesCapacityAndAllowsRebooking() throws Exception {
        Instant start = futureStart();
        ReservationResponse created = createReservation(
                CarType.SUV, start, 2, "Cancel Me", "cancel@example.com");

        AvailabilityResponse occupied = availability(CarType.SUV, start, 2);
        assertThat(occupied.availableCars()).isEqualTo(2);

        MvcResult cancelledResult = cancelRequest(created.id());
        assertThat(status(cancelledResult)).isEqualTo(200);
        ReservationResponse cancelled = body(cancelledResult, ReservationResponse.class);
        assertThat(cancelled.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(cancelled.cancelledAt()).isNotNull();
        assertThat(cancelled.completedAt()).isNull();

        AvailabilityResponse freed = availability(CarType.SUV, start, 2);
        assertThat(freed.availableCars()).isEqualTo(3);

        createReservation(
                CarType.SUV, start, 2, "Rebooked", "rebooked@example.com");
    }

    @Test
    void rejectsDoubleCancellationAndUnknownReservation() throws Exception {
        Instant start = futureStart();
        ReservationResponse created = createReservation(
                CarType.SUV, start, 2, "Cancel Twice", "twice@example.com");

        cancel(created.id());

        MvcResult secondCancel = cancelRequest(created.id());
        assertThat(status(secondCancel)).isEqualTo(409);
        assertThat(content(secondCancel)).contains("Cannot cancel");

        MvcResult unknown = cancelRequest(999_999L);
        assertThat(status(unknown)).isEqualTo(404);
    }
}
