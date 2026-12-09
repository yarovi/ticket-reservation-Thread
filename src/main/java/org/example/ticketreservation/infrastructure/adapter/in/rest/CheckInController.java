package org.example.ticketreservation.infrastructure.adapter.in.rest;

import org.example.ticketreservation.application.command.CheckInCommand;
import org.example.ticketreservation.application.port.in.CheckInUseCase;
import org.example.ticketreservation.domain.model.CheckIn;
import org.example.ticketreservation.infrastructure.adapter.in.rest.request.CheckInRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/check-ins")
@Tag(name = "Check-in", description = "Registro de pasajeros para reservas confirmadas.")
public class CheckInController {

  private final CheckInUseCase checkInUseCase;

  public CheckInController(
      CheckInUseCase checkInUseCase
  ) {
    this.checkInUseCase = checkInUseCase;
  }

  @PostMapping
  @Operation(summary = "Realizar check-in", description = "Registra el check-in asociado al código de reserva. Puede responder 404 si faltan la reserva, el ticket o el asiento, y 409 si ya se procesó el check-in.")
  @ApiResponse(responseCode = "200", description = "Check-in registrado.")
  @ApiResponse(responseCode = "404", description = "Reserva, ticket o asiento no encontrado.")
  @ApiResponse(responseCode = "409", description = "El pasajero ya realizó check-in.")
  public ResponseEntity<CheckIn> checkIn(
      @RequestBody CheckInRequest request
  ) {

    var command = new CheckInCommand(
        request.reservationCode()
    );

    CheckIn checkIn =
        checkInUseCase.checkIn(command);

    return ResponseEntity.ok(checkIn);
  }
}