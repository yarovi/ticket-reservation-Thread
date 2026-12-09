package org.example.ticketreservation.infrastructure.adapter.in.rest;

import org.example.ticketreservation.application.command.CreateCustomerCommand;
import org.example.ticketreservation.application.port.in.CreateCustomerUseCase;
import org.example.ticketreservation.application.port.in.ManageCustomerUseCase;
import org.example.ticketreservation.domain.model.Customer;
import org.example.ticketreservation.infrastructure.adapter.in.rest.assembler.CustomerResponseAssembler;
import org.example.ticketreservation.infrastructure.adapter.in.rest.request.CreateCustomerRequest;
import org.example.ticketreservation.infrastructure.adapter.in.rest.request.UpdateCustomerRequest;
import org.example.ticketreservation.infrastructure.adapter.in.rest.response.CustomerResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Clientes", description = "Creación, consulta, actualización y eliminación de clientes.")
public class CustomerController {

  private final CreateCustomerUseCase createCustomerUseCase;
  private final ManageCustomerUseCase manageCustomerUseCase;
  private final CustomerResponseAssembler assembler;

  public CustomerController(
      CreateCustomerUseCase createCustomerUseCase,
      ManageCustomerUseCase manageCustomerUseCase, CustomerResponseAssembler assembler
  ) {
    this.createCustomerUseCase = createCustomerUseCase;
    this.manageCustomerUseCase = manageCustomerUseCase;
    this.assembler = assembler;
  }
/*
  @PostMapping
  public ResponseEntity<Customer> create(
      @RequestBody CreateCustomerRequest request
  ) {

    var command = new CreateCustomerCommand(
        request.uniqueId(),
        request.name(),
        request.email()
    );

    Customer customer =
        createCustomerUseCase.create(command);

    URI location = URI.create(
        "/api/v1/customers/" + customer.id()
    );

    return ResponseEntity
        .created(location)
        .body(customer);
  }

  @GetMapping
  public ResponseEntity<List<Customer>> findAll() {
    return ResponseEntity.ok(
        manageCustomerUseCase.findAll()
    );
  }

  @GetMapping("/{customerId}")
  public ResponseEntity<Customer> findById(
      @PathVariable Long customerId
  ) {

    return manageCustomerUseCase
        .findById(customerId)
        .map(ResponseEntity::ok)
        .orElseGet(
            () -> ResponseEntity.notFound().build()
        );
  }

  @PutMapping("/{customerId}")
  public ResponseEntity<Customer> update(
      @PathVariable Long customerId,
      @RequestBody UpdateCustomerRequest request
  ) {

    Customer customer = new Customer(
        customerId,
        request.uniqueId(),
        request.name(),
        request.email()
    );

    Customer updated =
        manageCustomerUseCase.update(
            customerId,
            customer
        );

    return ResponseEntity.ok(updated);
  }

  @DeleteMapping("/{customerId}")
  public ResponseEntity<Void> delete(
      @PathVariable Long customerId
  ) {

    manageCustomerUseCase.delete(customerId);

    return ResponseEntity.noContent().build();
  }
  */

  @PostMapping
  @Operation(summary = "Crear cliente", description = "Registra un cliente y devuelve su representación HATEOAS.")
  @ApiResponse(responseCode = "201", description = "Cliente creado.")
  @ApiResponse(responseCode = "400", description = "El correo ya está registrado.")
  public ResponseEntity<EntityModel<CustomerResponse>> create(
      @RequestBody CreateCustomerRequest request
  ) {

    var command = new CreateCustomerCommand(
        request.uniqueId(),
        request.name(),
        request.email()
    );

    var customer =
        createCustomerUseCase.create(command);

    var response =
        assembler.toModel(customer);

    var location = URI.create(
        "/api/v1/customers/" + customer.id()
    );

    return ResponseEntity
        .created(location)
        .body(response);
  }

  @GetMapping("/{customerId}")
  @Operation(summary = "Consultar cliente", description = "Busca un cliente por identificador. Si no existe, responde 404 sin cuerpo.")
  @ApiResponse(responseCode = "200", description = "Cliente encontrado.")
  @ApiResponse(responseCode = "404", description = "Cliente no encontrado; respuesta sin cuerpo.")
  public ResponseEntity<EntityModel<CustomerResponse>> findById(
      @PathVariable Long customerId
  ) {

    return manageCustomerUseCase
        .findById(customerId)
        .map(assembler::toModel)
        .map(ResponseEntity::ok)
        .orElseGet(
            () -> ResponseEntity.notFound().build()
        );
  }

  @GetMapping
  @Operation(summary = "Listar clientes", description = "Devuelve la colección HATEOAS de clientes, incluido su enlace self.")
  @ApiResponse(responseCode = "200", description = "Colección de clientes, posiblemente vacía.")
  public ResponseEntity<
      CollectionModel<EntityModel<CustomerResponse>>
      > findAll() {

    var customers =
        manageCustomerUseCase.findAll();

    var responses = customers.stream()
        .map(assembler::toModel)
        .toList();

    var collection =
        CollectionModel.of(responses);

    collection.add(
        linkTo(
            methodOn(CustomerController.class)
                .findAll()
        ).withSelfRel()
    );

    return ResponseEntity.ok(collection);
  }

  @PutMapping("/{customerId}")
  @Operation(summary = "Actualizar cliente", description = "Actualiza los datos del cliente indicado.")
  @ApiResponse(responseCode = "200", description = "Cliente actualizado.")
  @ApiResponse(responseCode = "400", description = "El correo o identificador ya está registrado.")
  @ApiResponse(responseCode = "404", description = "Cliente no encontrado.")
  public ResponseEntity<EntityModel<CustomerResponse>> update(
      @PathVariable Long customerId,
      @RequestBody UpdateCustomerRequest request
  ) {

    var customer = new Customer(
        customerId,
        request.uniqueId(),
        request.name(),
        request.email()
    );

    var updated =
        manageCustomerUseCase.update(
            customerId,
            customer
        );

    return ResponseEntity.ok(
        assembler.toModel(updated)
    );
  }

  @DeleteMapping("/{customerId}")
  @Operation(summary = "Eliminar cliente", description = "Elimina el cliente indicado y responde 204 si la operación termina correctamente.")
  @ApiResponse(responseCode = "204", description = "Cliente eliminado.")
  @ApiResponse(responseCode = "404", description = "Cliente no encontrado.")
  public ResponseEntity<Void> delete(
      @PathVariable Long customerId
  ) {

    manageCustomerUseCase.delete(customerId);

    return ResponseEntity.noContent().build();
  }


}
