package org.example.ticketreservation.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;


@Configuration
public class OpenApiConfiguration {

  private static final String SECURITY_SCHEME = "bearerAuth";

  @Value("${app.openapi.servers.local:http://localhost:8080}")
  private String localServer;

  @Value("${app.openapi.servers.cloud:}")
  private String cloudServer;

  @Bean
  public OpenAPI customOpenAPI() {

    return new OpenAPI()
        .info(buildInfo())
        .servers(buildServers())
        .components(buildComponents())
        .addSecurityItem(
            new SecurityRequirement()
                .addList(SECURITY_SCHEME)
        );
  }

  private Info buildInfo() {

    return new Info()
        .title("Ticket Reservation API")
        .version("v1")
        .description(
            "API REST para la gestión de clientes, "
                + "reservas, asientos y check-ins."
        );
  }

  private List<Server> buildServers() {

    List<Server> servers = new ArrayList<>();

    servers.add(
        new Server()
            .url(localServer)
            .description("Ambiente local")
    );

    if (cloudServer != null && !cloudServer.isBlank()) {

      servers.add(
          new Server()
              .url(cloudServer)
              .description("Ambiente cloud")
      );
    }

    return servers;
  }

  private Components buildComponents() {

    return new Components()
        .addSecuritySchemes(
            SECURITY_SCHEME,
            new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .description(
                    "Introduce el token original "
                        + "de acceso a la API."
                )
        );
  }
}

