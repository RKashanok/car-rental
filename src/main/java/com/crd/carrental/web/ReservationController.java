package com.crd.carrental.web;

import com.crd.carrental.domain.Reservation;
import com.crd.carrental.service.ReservationService;
import com.crd.carrental.web.dto.CreateReservationRequest;
import com.crd.carrental.web.dto.ReservationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/reservations")
@Tag(name = "Reservations", description = "Create, retrieve, cancel and complete reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @Operation(summary = "Reserve a car",
            description = "Reserves the first available car of the requested type for the "
                    + "requested half-open period [start, start + numberOfDays).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Reservation created"),
            @ApiResponse(responseCode = "400", description = "Invalid request"),
            @ApiResponse(responseCode = "409", description = "No car available for the period")
    })
    public ResponseEntity<ReservationResponse> reserve(
            @Valid @RequestBody CreateReservationRequest request) {
        Reservation reservation = reservationService.reserve(request.toCommand());
        return ResponseEntity
                .created(URI.create("/api/v1/reservations/" + reservation.id()))
                .body(ReservationResponse.from(reservation));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a reservation by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reservation found"),
            @ApiResponse(responseCode = "404", description = "Reservation not found")
    })
    public ReservationResponse get(@PathVariable long id) {
        return ReservationResponse.from(reservationService.get(id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a confirmed reservation")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reservation cancelled"),
            @ApiResponse(responseCode = "404", description = "Reservation not found"),
            @ApiResponse(responseCode = "409", description = "Reservation is not in CONFIRMED state")
    })
    public ReservationResponse cancel(@PathVariable long id) {
        return ReservationResponse.from(reservationService.cancel(id));
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Complete a confirmed reservation",
            description = "Marks a started reservation as COMPLETED. Early return is allowed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reservation completed"),
            @ApiResponse(responseCode = "404", description = "Reservation not found"),
            @ApiResponse(responseCode = "409", description = "Reservation is not CONFIRMED or has not started")
    })
    public ReservationResponse complete(@PathVariable long id) {
        return ReservationResponse.from(reservationService.complete(id));
    }
}
