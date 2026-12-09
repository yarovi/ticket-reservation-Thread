package org.example.ticketreservation.infrastructure.adapter.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.ticketreservation.application.port.in.CancelReservationUseCase;
import org.example.ticketreservation.application.port.in.CheckInUseCase;
import org.example.ticketreservation.application.port.in.ConfirmReservationUseCase;
import org.example.ticketreservation.application.port.in.CreateCustomerUseCase;
import org.example.ticketreservation.application.port.in.ListSeatsUseCase;
import org.example.ticketreservation.application.port.in.ManageCustomerUseCase;
import org.example.ticketreservation.application.port.in.ReserveTicketUseCase;
import org.example.ticketreservation.application.port.in.SearchReservationUseCase;
import org.example.ticketreservation.infrastructure.adapter.in.rest.assembler.CustomerResponseAssembler;
import org.example.ticketreservation.infrastructure.adapter.in.rest.assembler.ReservationResponseAssembler;
import org.example.ticketreservation.infrastructure.adapter.in.rest.assembler.SeatResponseAssembler;
import org.example.ticketreservation.infrastructure.config.OpenApiConfiguration;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.TestPropertySource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
    CustomerController.class,
    ReservationController.class,
    SeatController.class,
    CheckInController.class
})
@Import({
    OpenApiConfiguration.class,
    CustomerResponseAssembler.class,
    ReservationResponseAssembler.class,
    SeatResponseAssembler.class
})
@ImportAutoConfiguration({
    SpringDocConfiguration.class,
    SpringDocWebMvcConfiguration.class
})
@EnableConfigurationProperties(SpringDocConfigProperties.class)
@TestPropertySource(properties = "springdoc.api-docs.enabled=true")
class OpenApiDocumentationTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private CreateCustomerUseCase createCustomerUseCase;

  @MockitoBean
  private ManageCustomerUseCase manageCustomerUseCase;

  @MockitoBean
  private ReserveTicketUseCase reserveTicketUseCase;

  @MockitoBean
  private SearchReservationUseCase searchReservationUseCase;

  @MockitoBean
  private CancelReservationUseCase cancelReservationUseCase;

  @MockitoBean
  private ConfirmReservationUseCase confirmReservationUseCase;

  @MockitoBean
  private ListSeatsUseCase listSeatsUseCase;

  @MockitoBean
  private CheckInUseCase checkInUseCase;

  @Test
  void openApiDocumentContainsAllBusinessOperations() throws Exception {
    var response = mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("application/json"))
        .andReturn()
        .getResponse();

    JsonNode document =
        new ObjectMapper().readTree(response.getContentAsString());
    JsonNode paths = document.path("paths");

    assertEquals(7, paths.size());
    assertEquals(12, countOperations(paths));
    assertEquals(
        "Ticket Reservation API",
        document.path("info").path("title").asText()
    );
    assertFalse(paths.has("/api/v1/trips"));
    assertTrue(paths.path("/api/v1/reservations")
        .path("post").has("summary"));
    assertTrue(paths.path("/api/v1/reservations/{reservationCode}/confirmation")
        .path("post").path("responses").has("409"));
    assertTrue(paths.path("/api/v1/check-ins")
        .path("post").has("summary"));
  }

  private int countOperations(JsonNode paths) {
    var httpMethods = Set.of(
        "get",
        "post",
        "put",
        "patch",
        "delete",
        "options",
        "head",
        "trace"
    );

    int count = 0;
    for (JsonNode path : paths) {
      for (var fields = path.fieldNames(); fields.hasNext(); ) {
        String method = fields.next();
        if (httpMethods.contains(method)) {
          count++;
        }
      }
    }
    return count;
  }
}
