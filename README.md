# Ticket Reservation API

API REST para administrar clientes, asientos y reservas de viajes, confirmar pagos y registrar check-in. El proyecto está desarrollado con Java 21 y Spring Boot, y organiza el código en capas de dominio, aplicación e infraestructura siguiendo una separación inspirada en arquitectura hexagonal.

> **Estado del proyecto:** el código es la referencia del comportamiento actual. Los documentos en [`docs/`](docs/) incluyen diagramas y diseño objetivo; algunas secciones describen componentes como pendientes aunque ya existan controladores REST en el código.

## Contenido

- [Tecnologías y estructura](#tecnologías-y-estructura)
- [Requisitos y configuración](#requisitos-y-configuración)
- [Ejecución local](#ejecución-local)
- [Swagger y OpenAPI](#swagger-y-openapi)
- [Autenticación](#autenticación)
- [Consumo de la API](#consumo-de-la-api)
- [Errores](#errores)
- [Persistencia y servicios externos](#persistencia-y-servicios-externos)
- [Pruebas](#pruebas)
- [Documentación relacionada](#documentación-relacionada)

## Tecnologías y estructura

- Java 21, Maven y Spring Boot 4.1.1.
- Spring MVC para los controladores REST.
- OpenAPI y Swagger UI mediante springdoc.
- Spring Security con autenticación stateless por token Bearer.
- PostgreSQL y JDBC para clientes, viajes, asientos, reservas, pagos y tickets.
- MongoDB para documentos de check-in.
- Google Cloud Pub/Sub para publicar eventos de check-in.
- Spring HATEOAS para enlaces navegables en varias respuestas.
- Actuator y Micrometer Prometheus para observabilidad.

Paquetes principales:

| Ruta | Responsabilidad |
|---|---|
| `domain/` | Modelos, enums y excepciones de dominio. |
| `application/command/` | Comandos que representan solicitudes a los casos de uso. |
| `application/port/` | Puertos de entrada y salida. |
| `application/service/` | Casos de uso y reglas del flujo de aplicación. |
| `infrastructure/adapter/in/rest/` | Controladores, DTOs y ensambladores REST/HATEOAS. |
| `infrastructure/adapter/out/persistence/` | Adaptadores JDBC y MongoDB. |
| `infrastructure/adapter/out/messaging/` | Publicación de eventos en Pub/Sub. |
| `infrastructure/security/` | Filtro de token y reglas HTTP de seguridad. |
| `infrastructure/config/` | Configuración de OpenAPI, servicios y propiedades. |

El flujo general es: cliente HTTP → controlador REST → puerto de entrada/caso de uso → puertos de salida → adaptadores de persistencia o mensajería.

## Requisitos y configuración

Instala JDK 21 y Maven. El archivo `.tool-versions` fija la versión de Java esperada por el proyecto. La aplicación carga opcionalmente un archivo `.env` en formato de propiedades (`VARIABLE=valor`); también puedes exportar las variables en el entorno.

Variables que actualmente se esperan en la configuración:

| Variable | Requerida | Uso |
|---|---:|---|
| `DB_URL` | Sí | URL JDBC de PostgreSQL, por ejemplo `jdbc:postgresql://localhost:5432/ticket_reservation`. |
| `DB_USERNAME` | Sí | Usuario de PostgreSQL. |
| `DB_PASSWORD` | Sí | Contraseña de PostgreSQL. |
| `MONGODB_URI` | Sí | URI de conexión de MongoDB. |
| `PUBSUB_PROJECT_ID` | Sí | Proyecto GCP configurado para Pub/Sub. |
| `PUBSUB_TOPIC_ID` | Sí | Topic para eventos de check-in. |
| `SECURITY_SERVICE_CODE` | No | Código de servicio usado para validar tokens; por defecto `ticket-reservation`. |
| `SERVER_PORT` | No | Puerto local HTTP; por defecto `8080`. |
| `PORT` | No | Puerto HTTP para el perfil `cloud`; por defecto `8080`. |
| `RESERVATION_EXPIRATION` | No | Tiempo de expiración de una reserva; por defecto `PT30M` (30 minutos). |
| `OPENAPI_ENABLED` | No | Habilita `/v3/api-docs`; por defecto `false`, y `true` en perfiles local/cloud salvo override. |
| `SWAGGER_UI_ENABLED` | No | Habilita Swagger UI; por defecto `false`, y `true` en perfiles local/cloud salvo override. |
| `OPENAPI_SERVER_LOCAL` | No | URL local publicada en OpenAPI; por defecto `http://localhost:8080`. |
| `OPENAPI_SERVER_CLOUD` | No | URL cloud publicada en OpenAPI; vacía por defecto. |

Ejemplo orientativo para un `.env` local:

```properties
DB_URL=jdbc:postgresql://localhost:5432/ticket_reservation
DB_USERNAME=usuario_local
DB_PASSWORD=coloca_tu_secreto_local
MONGODB_URI=mongodb://localhost:27017/ticket_reservation
PUBSUB_PROJECT_ID=tu-proyecto-gcp
PUBSUB_TOPIC_ID=check-in-events
SECURITY_SERVICE_CODE=ticket-reservation
OPENAPI_ENABLED=true
SWAGGER_UI_ENABLED=true
```

No guardes credenciales reales, tokens ni secretos de GCP en Git. Configura las credenciales de Google Cloud con el mecanismo seguro de tu entorno de desarrollo/ejecución.

## Ejecución local

1. Prepara PostgreSQL, MongoDB, Pub/Sub y las variables de configuración necesarias.
2. Asegúrate de que la base de datos contiene las tablas de negocio y seguridad requeridas (ver [Persistencia y servicios externos](#persistencia-y-servicios-externos)).
3. Activa el perfil `local` y ejecuta:

```bash
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

El perfil `local` habilita OpenAPI y Swagger UI. La configuración también permite apagarlos explícitamente:

```properties
OPENAPI_ENABLED=false
SWAGGER_UI_ENABLED=false
```

Para empaquetar y ejecutar:

```bash
mvn clean package
java -jar target/ticket-reservation-Thread-1.0-SNAPSHOT.jar
```

El comando Maven de prueba puede mostrar una falla preexistente en `ReservationServiceTest.shouldExpireReservationAndReleaseSeat`; la generación OpenAPI tiene una prueba dedicada.

## Swagger y OpenAPI

Con el perfil `local` activo:

- Swagger UI: <http://localhost:8080/swagger-ui/index.html>
- Especificación JSON: <http://localhost:8080/v3/api-docs>
- Especificación YAML: <http://localhost:8080/v3/api-docs.yaml>

El puerto se puede cambiar con `SERVER_PORT`. Los recursos de documentación están permitidos por la configuración de seguridad; las operaciones de negocio que aparecen en Swagger requieren autenticación. Pulsa **Authorize** en Swagger UI e introduce el token Bearer de tu entorno.

El documento OpenAPI incluye servidor local y, si `OPENAPI_SERVER_CLOUD` no está vacío, el servidor cloud. Los paths ya tienen el prefijo `/api/v1`; no añadas ese prefijo otra vez a la URL del servidor.

## Autenticación

Todas las rutas bajo `/api/v1/**` requieren:

```http
Authorization: Bearer <TOKEN>
```

El filtro acepta tokens de **64 caracteres hexadecimales en minúsculas**. Calcula SHA-256 del token recibido y consulta `security.api_tokens` para comprobar que coincidan `token_hash`, `service_code` y `active = TRUE`. El código de servicio por defecto es `ticket-reservation`.

La aplicación no expone un endpoint para emitir tokens. Un operador debe provisionar de forma segura el token y su hash en el almacén de seguridad. El SQL incluido en el repositorio no define la tabla `security.api_tokens`; coordina su estructura y carga inicial con el responsable de la base de datos. No publiques tokens ni hashes reales en ejemplos o control de versiones.

Respuestas del filtro:

- `401 Unauthorized`: token ausente, inválido o no registrado.
- `503 Service Unavailable`: error de acceso a la base de datos al validar el token.

Swagger UI, `/v3/api-docs` y `/actuator/health` están permitidos sin token por la configuración actual. Otros endpoints de Actuator no están permitidos por la regla general de seguridad, aunque estén declarados en la exposición de Actuator.

## Consumo de la API

Base local:

```text
http://localhost:8080
```

Para las operaciones siguientes, reemplaza `<TOKEN>` por el token válido de tu ambiente. Los cuerpos JSON reflejan los DTO actuales; no hay restricciones de Bean Validation declaradas para esos campos.

### Endpoints disponibles

| Método | Path | Uso | Respuesta exitosa |
|---|---|---|---|
| `POST` | `/api/v1/customers` | Crear cliente. | `201 Created` |
| `GET` | `/api/v1/customers` | Listar clientes. | `200 OK` |
| `GET` | `/api/v1/customers/{customerId}` | Consultar cliente. | `200 OK` |
| `PUT` | `/api/v1/customers/{customerId}` | Actualizar cliente. | `200 OK` |
| `DELETE` | `/api/v1/customers/{customerId}` | Eliminar cliente. | `204 No Content` |
| `GET` | `/api/v1/trips/{tripId}/seats` | Listar asientos del viaje. | `200 OK` |
| `POST` | `/api/v1/reservations` | Crear reserva de asiento. | `201 Created` |
| `GET` | `/api/v1/reservations/{reservationCode}` | Consultar reserva por código. | `200 OK` |
| `GET` | `/api/v1/reservations?status={status}` | Buscar reservas por estado. | `200 OK` |
| `DELETE` | `/api/v1/reservations/{reservationCode}` | Cancelar reserva. | `200 OK` |
| `POST` | `/api/v1/reservations/{reservationCode}/confirmation` | Confirmar pago y generar ticket. | `200 OK` |
| `POST` | `/api/v1/check-ins` | Registrar check-in. | `200 OK` |

Estados de reserva: `PENDING_PAYMENT`, `CONFIRMED`, `CANCELLED`, `EXPIRED`.

Métodos de pago: `TRANSFERENCIA`, `MOVIL`, `OTROS`.

Estados de asiento: `AVAILABLE`, `RESERVED`, `SOLD`.

### Ejemplos con cURL

En los ejemplos se usa `Accept: application/json` como preferencia del cliente. Las respuestas HATEOAS pueden incluir enlaces `_links`; sigue los enlaces devueltos por la API para descubrir las acciones disponibles.

#### Crear un cliente

```bash
curl -i -X POST 'http://localhost:8080/api/v1/customers' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json' \
  -d '{
    "uniqueId": "CLI-001",
    "name": "Ana Pérez",
    "email": "ana@example.com"
  }'
```

La respuesta es `201 Created`, incluye una representación HATEOAS y una cabecera `Location`.

#### Consultar un cliente

```bash
curl -i 'http://localhost:8080/api/v1/customers/1' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Accept: application/json'
```

#### Consultar asientos de un viaje

```bash
curl -i 'http://localhost:8080/api/v1/trips/10/seats' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Accept: application/json'
```

#### Crear una reserva

```bash
curl -i -X POST 'http://localhost:8080/api/v1/reservations' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json' \
  -d '{
    "customerId": 1,
    "tripId": 10,
    "seatId": 20
  }'
```

La respuesta `201 Created` contiene `reservationCode`, `paymentCode`, el estado y fechas de la reserva. Conserva el `paymentCode` para la confirmación. Cuando la reserva está `PENDING_PAYMENT`, su representación HATEOAS incluye enlaces `confirm` y `cancel`.

#### Buscar reservas por estado

```bash
curl -i 'http://localhost:8080/api/v1/reservations?status=PENDING_PAYMENT' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Accept: application/json'
```

#### Confirmar una reserva

Usa el `reservationCode` de la reserva y el `paymentCode` recibido al crearla:

```bash
curl -i -X POST \
  'http://localhost:8080/api/v1/reservations/<RESERVATION_CODE>/confirmation' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json' \
  -d '{
    "paymentCode": "<PAYMENT_CODE>",
    "paymentMethod": "TRANSFERENCIA",
    "amount": 125.50
  }'
```

La respuesta `200 OK` contiene un ticket. Una reserva expirada responde `409 Conflict`; en ese caso no se genera ticket.

#### Cancelar una reserva pendiente

```bash
curl -i -X DELETE \
  'http://localhost:8080/api/v1/reservations/<RESERVATION_CODE>' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Accept: application/json'
```

El flujo actual permite cancelar reservas pendientes de pago. La respuesta `200 OK` devuelve la reserva actualizada.

#### Registrar check-in

```bash
curl -i -X POST 'http://localhost:8080/api/v1/check-ins' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json' \
  -d '{
    "reservationCode": "<RESERVATION_CODE>"
  }'
```

El check-in requiere una reserva confirmada con ticket y almacena el registro en MongoDB; luego publica un evento en Pub/Sub.

## Errores

Los errores de negocio manejados por `GlobalExceptionHandler` usan `ProblemDetail`:

| Código | Uso |
|---|---|
| `400 Bad Request` | Solicitud inválida, código de pago inválido, asiento no correspondiente al viaje o argumento de negocio inválido. |
| `404 Not Found` | Recurso requerido no encontrado. En `GET` por código/ID, algunos casos responden `404` sin cuerpo. |
| `409 Conflict` | Asiento ocupado, reserva expirada/no cancelable/no confirmada o check-in ya realizado. |
| `500 Internal Server Error` | Excepción no manejada; el detalle se mantiene genérico. |

Ejemplo orientativo de error:

```json
{
  "type": "about:blank",
  "title": "Conflicto de negocio",
  "status": 409,
  "detail": "..."
}
```

El manejador tiene soporte para errores de Bean Validation, pero los DTO actuales no declaran restricciones ni los controladores anotan los cuerpos con `@Valid`. El comportamiento HTTP de JSON malformado y parámetros no convertibles debe confirmarse en el ambiente; no se asume aquí un código específico para esos casos.

## Persistencia y servicios externos

- La configuración usa PostgreSQL mediante `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.
- El archivo `src/main/java/org/example/ticketreservation/infrastructure/database/schema.sql` describe las tablas principales de negocio. No se encontró inicialización automática de estos scripts; deben aplicarse mediante el proceso de despliegue/base de datos correspondiente.
- `data.sql` contiene datos de ejemplo y está ubicado junto a los fuentes Java. Revísalo antes de aplicarlo: incluye inserciones repetidas de transportes y no es una migración idempotente.
- El repositorio de tokens consulta `security.api_tokens`, pero esa tabla no está incluida en el `schema.sql` revisado.
- Los check-ins se guardan en la colección MongoDB `check_ins`.
- El check-in publica eventos al topic definido por `PUBSUB_PROJECT_ID` y `PUBSUB_TOPIC_ID`; configura las credenciales de Google Cloud fuera del repositorio.
- El adaptador de métricas actualmente implementado es `NoOpMetricsPublisher`. Actuator y el registry de Prometheus están declarados, pero no se debe asumir que todos los contadores de negocio estén publicados como métricas Micrometer.

## Pruebas

Ejecuta la suite con el JDK 21 fijado por el proyecto:

```bash
mvn test
```

La prueba `OpenApiDocumentationTest` verifica que la especificación contiene 7 paths efectivos y 12 operaciones HTTP. Al momento de documentar, la suite tiene una falla conocida en `ReservationServiceTest.shouldExpireReservationAndReleaseSeat`, que espera una excepción que el servicio no lanza en el escenario de esa prueba.

## Documentación relacionada

- [`docs/ARQUITECTURA_HEXAGONAL.md`](docs/ARQUITECTURA_HEXAGONAL.md): capas, observaciones de arquitectura y estado descrito.
- [`docs/design.md`](docs/design.md): estructura objetivo y entregables del diseño.
- [`docs/flujov1.md`](docs/flujov1.md): flujo conceptual de reserva.
- [`docs/PLAN_EVALUACION_OPENAPI_SWAGGER.md`](docs/PLAN_EVALUACION_OPENAPI_SWAGGER.md): análisis de impacto y criterios de integración OpenAPI.

Si un diagrama o descripción de esos archivos difiere de una ruta o comportamiento del código, consulta la implementación de `src/main/java/org/example/ticketreservation/` y la especificación generada en `/v3/api-docs`.
