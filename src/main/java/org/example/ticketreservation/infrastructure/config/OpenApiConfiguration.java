package org.example.ticketreservation.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

  @Bean
  public OpenAPI ticketReservationOpenApi() {
    return new OpenAPI()
        .info(new Info()
            .title("Ticket Reservation API")
            .version("v1")
            .description("""
                API para gestionar clientes, consultar asientos, crear y administrar
                reservas, confirmar pagos y realizar check-in.

                Las excepciones de negocio mapeadas por la API usan ProblemDetail:
                400 para reglas de solicitud inválidas, 404 para recursos no
                encontrados y 409 para conflictos de estado. Las excepciones no
                mapeadas responden 500. Los errores de conversión y deserialización
                requieren verificación manual antes de considerarse contrato.

                Las operaciones de colección y algunas respuestas individuales usan
                enlaces HATEOAS; siga los enlaces disponibles para descubrir acciones.
                """));
  }
}
