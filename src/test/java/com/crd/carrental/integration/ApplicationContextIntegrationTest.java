package com.crd.carrental.integration;

import com.crd.carrental.domain.CarType;
import com.crd.carrental.web.dto.AvailabilityResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class ApplicationContextIntegrationTest extends AbstractIntegrationTest {

    @Test
    void startsWithThreeCarsPerType() throws Exception {
        Instant start = futureStart();

        assertFleet(CarType.SEDAN, start, 3);
        assertFleet(CarType.SUV, start, 3);
        assertFleet(CarType.VAN, start, 3);
    }

    @Test
    void exposesOpenApiDocumentationAndSwaggerUi() throws Exception {
        MvcResult docs = mockMvc.perform(get("/v3/api-docs")).andReturn();

        assertThat(status(docs)).isEqualTo(200);
        assertThat(content(docs))
                .contains("\"openapi\"")
                .contains("/api/v1/reservations");

        MvcResult swaggerUi = mockMvc.perform(get("/swagger-ui.html")).andReturn();
        assertThat(status(swaggerUi)).isIn(200, 302, 307);
    }

    private void assertFleet(CarType carType, Instant start, int expectedCars) throws Exception {
        AvailabilityResponse availability = availability(carType, start, 1);
        assertThat(availability.totalCars()).isEqualTo(expectedCars);
        assertThat(availability.availableCars()).isEqualTo(expectedCars);
    }
}
