package com.crd.carrental.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Car Rental Reservation API",
                version = "1.0.0",
                description = "Simulated car rental service with per-type pessimistic locking, "
                        + "database-enforced non-overlap, and startup fleet configuration."))
public class OpenApiConfig {
}
