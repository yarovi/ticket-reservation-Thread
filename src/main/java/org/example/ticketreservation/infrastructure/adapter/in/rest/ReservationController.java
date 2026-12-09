package org.example.ticketreservation.infrastructure.adapter.in.rest;

import org.example.ticketreservation.application.command.ConfirmReservationCommand;
import org.example.ticketreservation.application.command.CreateReservationCommand;
import org.example.ticketreservation.application.port.in.CancelReservationUseCase;
import org.example.ticketreservation.application.port.in.ConfirmReservationUseCase;
import org.example.ticketreservation.application.port.in.ReserveTicketUseCase;
import org.example.ticketreservation.application.port.in.SearchReservationUseCase;
import org.example.ticketreservation.domain.enums.ReservationStatus;
import org.example.ticketreservation.domain.model.Reservation;
import org.example.ticketreservation.domain.model.Ticket;
import org.example.ticketreservation.infrastructure.adapter.in.rest.assembler.ReservationResponseAssembler;
import org.example.ticketreservation.infrastructure.adapter.in.rest.request.ConfirmReservationRequest;
import org.example.ticketreservation.infrastructure.adapter.in.rest.request.CreateReservationRequest;
import org.example.ticketreservation.infrastructure.adapter.in.rest.response.ReservationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;


@RestController
@RequestMapping("/api/v1/reservations")
@Tag(name = "Reservas", description = "Creación, consulta, cancelación y confirmación de reservas.")
public class ReservationController {

  private final ReserveTicketUseCase reserveTicketUseCase;
  private final SearchReservationUseCase searchReservationUseCase;
  private final CancelReservationUseCase cancelReservationUseCase;

  private final ConfirmReservationUseCase confirmReservationUseCase;

  private final ReservationResponseAssembler assembler;

  public ReservationController(
      ReserveTicketUseCase reserveTicketUseCase,
      SearchReservationUseCase searchReservationUseCase,
      CancelReservationUseCase cancelReservationUseCase,
      ConfirmReservationUseCase confirmReservationUseCase,
      ReservationResponseAssembler assembler
  ) {
    this.reserveTicketUseCase = reserveTicketUseCase;
    this.searchReservationUseCase = searchReservationUseCase;
    this.cancelReservationUseCase = cancelReservationUseCase;
    this.confirmReservationUseCase = confirmReservationUseCase;
    this.assembler = assembler;
  }

  /*
  @PostMapping
  public ResponseEntity<Reservation> create(
      @RequestBody CreateReservationRequest request
  ) {

    var command = new CreateReservationCommand(
        request.customerId(),
        request.tripId(),
        request.seatId()
    );

    Reservation reservation =
        reserveTicketUseCase.reserve(command);

    URI location = URI.create(
        "/api/v1/reservations/"
            + reservation.reservationCode()
    );

    return ResponseEntity
        .created(location)
        .body(reservation);
  }

  @GetMapping("/{reservationCode}")
  public ResponseEntity<Reservation> findByCode(
      @PathVariable String reservationCode
  ) {

    return searchReservationUseCase
        .findByCode(reservationCode)
        .map(ResponseEntity::ok)
        .orElseGet(
            () -> ResponseEntity.notFound().build()
        );
  }

  @GetMapping
  public ResponseEntity<List<Reservation>> findByStatus(
      @RequestParam ReservationStatus status
  ) {

    return ResponseEntity.ok(
        searchReservationUseCase.findByStatus(status)
    );
  }

  @DeleteMapping("/{reservationCode}")
  public ResponseEntity<Reservation> cancel(
      @PathVariable String reservationCode
  ) {

    Reservation reservation =
        cancelReservationUseCase.cancel(
            reservationCode
        );

    return ResponseEntity.ok(reservation);
  }

  @PostMapping("/{reservationCode}/confirmation")
  public ResponseEntity<Ticket> confirm(
      @PathVariable String reservationCode,
      @RequestBody ConfirmReservationRequest request
  ) {

    var command = new ConfirmReservationCommand(
        reservationCode,
        request.paymentCode(),
        request.paymentMethod(),
        request.amount()
    );

    Ticket ticket =
        confirmReservationUseCase.confirm(command);

    return ResponseEntity.ok(ticket);
  }
  */


  //New response with HATEOAS links

  @PostMapping
  @Operation(summary = "Crear reserva", description = "Reserva un asiento disponible. Puede responder 404 si cliente, viaje o asiento no existen, 400 si el asiento no pertenece al viaje y 409 si ya no está disponible.")
  @ApiResponse(responseCode = "201", description = "Reserva creada; consulta su estado y enlaces HATEOAS para continuar.")
  @ApiResponse(responseCode = "400", description = "El asiento no pertenece al viaje solicitado.")
  @ApiResponse(responseCode = "404", description = "Cliente, viaje o asiento no encontrado.")
  @ApiResponse(responseCode = "409", description = "El asiento ya no está disponible.")
  public ResponseEntity<EntityModel<ReservationResponse>> create(
      @RequestBody CreateReservationRequest request
  ) {

    var command = new CreateReservationCommand(
        request.customerId(),
        request.tripId(),
        request.seatId()
    );

    Reservation reservation =
        reserveTicketUseCase.reserve(command);

    EntityModel<ReservationResponse> response =
        assembler.toModel(reservation);

    URI location = URI.create(
        "/api/v1/reservations/"
            + reservation.reservationCode()
    );

    return ResponseEntity
        .created(location)
        .body(response);
  }

  @GetMapping("/{reservationCode}")
  @Operation(summary = "Consultar reserva", description = "Busca una reserva por código. Si no existe, responde 404 sin cuerpo.")
  @ApiResponse(responseCode = "200", description = "Reserva encontrada.")
  @ApiResponse(responseCode = "404", description = "Reserva no encontrada; respuesta sin cuerpo.")
  public ResponseEntity<EntityModel<ReservationResponse>> findByCode(
      @PathVariable String reservationCode
  ) {

    return searchReservationUseCase
        .findByCode(reservationCode)
        .map(assembler::toModel)
        .map(ResponseEntity::ok)
        .orElseGet(
            () -> ResponseEntity.notFound().build()
        );
  }

  @DeleteMapping("/{reservationCode}")
  @Operation(summary = "Cancelar reserva", description = "Cancela una reserva cancelable y libera su asiento. Puede responder 404 si no existe o 409 si no puede cancelarse.")
  @ApiResponse(responseCode = "200", description = "Reserva cancelada.")
  @ApiResponse(responseCode = "404", description = "Reserva no encontrada.")
  @ApiResponse(responseCode = "409", description = "La reserva no puede cancelarse en su estado actual.")
  public ResponseEntity<EntityModel<ReservationResponse>> cancel(
      @PathVariable String reservationCode
  ) {

    Reservation reservation =
        cancelReservationUseCase.cancel(reservationCode);

    return ResponseEntity.ok(
        assembler.toModel(reservation)
    );
  }

  @GetMapping
  @Operation(summary = "Buscar reservas por estado", description = "Devuelve una colección HATEOAS para el estado indicado. El parámetro status es obligatorio.")
  @ApiResponse(responseCode = "200", description = "Colección de reservas para el estado indicado, posiblemente vacía.")
  public ResponseEntity<
      CollectionModel<EntityModel<ReservationResponse>>
      > findByStatus(
      @RequestParam ReservationStatus status
  ) {

    var reservations =
        searchReservationUseCase.findByStatus(status);

    var responses = reservations.stream()
        .map(assembler::toModel)
        .toList();

    var collection =
        CollectionModel.of(responses);

    collection.add(
        linkTo(
            methodOn(ReservationController.class)
                .findByStatus(status)
        ).withSelfRel()
    );

    return ResponseEntity.ok(collection);
  }


  @PostMapping("/{reservationCode}/confirmation")
  @Operation(summary = "Confirmar reserva", description = "Confirma el pago y genera el ticket. Puede responder 404 si no existe la reserva, 400 si el código o monto son inválidos y 409 si la reserva expiró.")
  @ApiResponse(responseCode = "200", description = "Pago confirmado y ticket generado.")
  @ApiResponse(responseCode = "400", description = "Código de pago o monto inválido.")
  @ApiResponse(responseCode = "404", description = "Reserva no encontrada.")
  @ApiResponse(responseCode = "409", description = "La reserva expiró.")
  public ResponseEntity<Ticket> confirm(
      @PathVariable String reservationCode,
      @RequestBody ConfirmReservationRequest request
  ) {

    var command = new ConfirmReservationCommand(
        reservationCode,
        request.paymentCode(),
        request.paymentMethod(),
        request.amount()
    );

    Ticket ticket =
        confirmReservationUseCase.confirm(command);

    return ResponseEntity.ok(ticket);
  }





}
