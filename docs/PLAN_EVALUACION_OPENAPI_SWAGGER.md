# Plan de evaluación: documentación OpenAPI/Swagger

## 1. Objetivo

Evaluar cómo incorporar documentación navegable de la API REST con OpenAPI/Swagger, manteniendo el comportamiento actual. La iniciativa debe limitarse a infraestructura y documentación: no cambiar rutas, códigos HTTP, payloads, reglas de negocio, persistencia, transacciones ni manejo de errores. Las dependencias y anotaciones OpenAPI deben permanecer en infraestructura; no se modifican Domain, Application, puertos ni casos de uso.

El documento contrasta los archivos `../pom.xml`, `design.md`, `flujov1.md` y `docs/ARQUITECTURA_HEXAGONAL.md` con el código actual. En caso de diferencia, la implementación de código se toma como fuente del comportamiento vigente.

## 2. Contexto verificado

### Dependencias y ejecución

`../pom.xml` declara Spring Boot `4.1.1` y Java `21`. Para la API ya están presentes:

- `spring-boot-starter-web`: controladores Spring MVC.
- `spring-boot-starter-validation`: infraestructura de validación.
- `spring-boot-starter-hateoas`: modelos y enlaces HATEOAS.
- `spring-boot-starter-actuator` y `micrometer-registry-prometheus`: observabilidad.
- `spring-boot-starter-test`: soporte de pruebas.

También se declaran JDBC, PostgreSQL en runtime, MongoDB, Pub/Sub y Jackson. No hay dependencia de springdoc/Swagger ni configuración de seguridad visible en lo revisado.

**Evidencia preliminar de compatibilidad (sin modificar el proyecto):**

- La guía oficial de springdoc consultada declara la rama `3.x` compatible con Spring Boot `4.x` y Java `17+`; por esa matriz, Java 21 cumple el requisito general.
- El POM publicado de `springdoc-openapi` `3.1.1` hereda de Spring Boot `4.1.0`, mientras que el POM de `3.2.1` hereda de Spring Boot `4.2.0`. El starter WebMVC UI 3.1.1 incluye el starter API de la misma versión, Swagger UI/WebJars, locator y API de servlet; la integración WebMVC usa módulos `spring-boot-webmvc` y `spring-boot-web-server`.
- Por alineación de línea, `3.1.1` es el candidato inicial a validar con el Boot `4.1.1` del proyecto; esto **no equivale a compatibilidad efectiva probada**. No se resolvió el árbol combinado de dependencias del proyecto ni se compiló/arrancó con springdoc. La posible mediación de versiones Spring/Jackson/HATEOAS y la interacción con las dependencias actuales quedan pendientes de la prueba de integración autorizada.
- No se actualizará ni degradará Spring Boot ni ninguna otra dependencia existente para acomodar springdoc. Antes de fijar la versión se debe resolver el grafo transitivo efectivo y ejecutar compilación, pruebas y arranque contra este proyecto.

Fuentes consultadas: [guía oficial de springdoc](https://github.com/springdoc/springdoc-openapi#readme), [POM del starter WebMVC UI 3.1.1](https://repo1.maven.org/maven2/org/springdoc/springdoc-openapi-starter-webmvc-ui/3.1.1/springdoc-openapi-starter-webmvc-ui-3.1.1.pom), [POM padre 3.1.1](https://repo1.maven.org/maven2/org/springdoc/springdoc-openapi/3.1.1/springdoc-openapi-3.1.1.pom) y [POM padre 3.2.1](https://repo1.maven.org/maven2/org/springdoc/springdoc-openapi/3.2.1/springdoc-openapi-3.2.1.pom).

`application.yml` establece el puerto configurable (`SERVER_PORT`, por defecto `8080`) y expone Actuator para `health`, `info`, `metrics` y `prometheus`. No se debe cambiar esa exposición como parte de la documentación OpenAPI.

### Estado de la arquitectura según documentos y código

- `ARQUITECTURA_HEXAGONAL.md` describe puertos de aplicación, servicios y adaptadores, pero también presenta REST como pendiente y a `App` como placeholder.
- `design.md` dibuja un adaptador REST “todavía no implementado”, una estructura objetivo que incluye componentes futuros como Mongo y Pub/Sub, y H2 embebido.
- `flujov1.md` presenta el flujo conceptual de reserva desde una solicitud hacia el caso de uso y telemetría.
- En el código actual sí existen `TicketReservationApplication` y cuatro controladores REST bajo `infrastructure/adapter/in/rest`. Los controladores traducen solicitudes HTTP a comandos/casos de uso y parte de las respuestas usa assemblers HATEOAS.
- El `../pom.xml` actual declara PostgreSQL/JDBC y MongoDB, no H2. La presencia de dependencias no demuestra por sí sola que todos los adaptadores estén habilitados o usados en cada entorno.

Los `.md` se deben actualizar como parte de la documentación definitiva para distinguir arquitectura objetivo de funcionalidad implementada y no presentar REST como pendiente.

## 3. Inventario de rutas activas

Las rutas siguientes se obtienen de los métodos actualmente activos; hay versiones antiguas comentadas dentro de algunos controladores, que no se cuentan como endpoints. Los cuatro controladores declaran prefijos de clase; la tabla de operaciones agrupa rutas efectivas como lo hace OpenAPI.

**Conteo verificado:** hay **12 operaciones HTTP de negocio**. El código define **7 claves OpenAPI `paths` efectivas**. Si se cuentan por separado las expresiones raíz de los controladores, hay 8 expresiones contando `/api/v1/trips`, que es solo un prefijo `@RequestMapping` y no tiene método HTTP asociado. No se debe fabricar una octava clave OpenAPI para ese prefijo sin una operación real. Esta distinción debe confirmarse antes de usar “8 paths” como criterio de aceptación.

| Método | Ruta | Entrada | Respuesta actual | Observaciones |
|---|---|---|---|---|
| `POST` | `/api/v1/customers` | `CreateCustomerRequest`: `uniqueId`, `name`, `email` | `201 Created`, `EntityModel<CustomerResponse>` | Respuesta ensamblada con enlaces HATEOAS; `Location` apunta al cliente. |
| `GET` | `/api/v1/customers` | — | `200 OK`, colección HATEOAS de `CustomerResponse` | Incluye enlace `self`. |
| `GET` | `/api/v1/customers/{customerId}` | `customerId` (`Long`) | `200 OK`, `EntityModel<CustomerResponse>` o `404` vacío | El `404` por búsqueda opcional no usa `ProblemDetail`. |
| `PUT` | `/api/v1/customers/{customerId}` | `customerId` y `UpdateCustomerRequest`: `uniqueId`, `name`, `email` | `200 OK`, `EntityModel<CustomerResponse>` | — |
| `DELETE` | `/api/v1/customers/{customerId}` | `customerId` (`Long`) | `204 No Content` | — |
| `POST` | `/api/v1/reservations` | `CreateReservationRequest`: `customerId`, `tripId`, `seatId` | `201 Created`, `EntityModel<ReservationResponse>` | `Location` apunta al código de reserva. |
| `GET` | `/api/v1/reservations/{reservationCode}` | `reservationCode` | `200 OK`, `EntityModel<ReservationResponse>` o `404` vacío | — |
| `GET` | `/api/v1/reservations?status={status}` | `status` (`ReservationStatus`) | `200 OK`, colección HATEOAS de `ReservationResponse` | El parámetro es requerido actualmente. |
| `DELETE` | `/api/v1/reservations/{reservationCode}` | `reservationCode` | `200 OK`, `EntityModel<ReservationResponse>` | Cancelación, no eliminación física según la semántica del caso de uso. |
| `POST` | `/api/v1/reservations/{reservationCode}/confirmation` | `ConfirmReservationRequest`: `paymentCode`, `paymentMethod`, `amount` | `200 OK`, `Ticket` | `paymentMethod` es `PaymentMethod`; `amount` es `BigDecimal`. |
| `GET` | `/api/v1/trips/{tripId}/seats` | `tripId` (`Long`) | `200 OK`, colección HATEOAS de `SeatResponse` | — |
| `POST` | `/api/v1/check-ins` | `CheckInRequest`: `reservationCode` | `200 OK`, `CheckIn` | Devuelve el objeto de dominio directamente; verificar si debe documentarse así como contrato vigente. |

Las 7 claves efectivas son: `/api/v1/customers`, `/api/v1/customers/{customerId}`, `/api/v1/reservations`, `/api/v1/reservations/{reservationCode}`, `/api/v1/reservations/{reservationCode}/confirmation`, `/api/v1/trips/{tripId}/seats` y `/api/v1/check-ins`. `/api/v1/trips` por sí sola no tiene mapping de método.

Modelos de respuesta REST identificados:

- `CustomerResponse`: `id`, `uniqueId`, `name`, `email`.
- `ReservationResponse`: `id`, `reservationCode`, `paymentCode`, `customerId`, `tripId`, `seatId`, `status`, `createdAt`, `expiresAt`.
- `SeatResponse`: `id`, `tripId`, `seatNumber`, `status`.
- Confirmación y check-in devuelven `Ticket` y `CheckIn` directamente, respectivamente. Sus esquemas exactos deben generarse y revisarse desde el código, evitando inventar campos en la especificación.

## 4. Manejo de errores que debe reflejar OpenAPI

`GlobalExceptionHandler` está bajo `infrastructure/adapter/exection/GlobalExceptionHandler.java` (el paquete tiene el nombre `exection`). Devuelve `ProblemDetail` y actualmente agrupa excepciones así:

| HTTP | Título actual | Excepciones |
|---|---|---|
| `400 Bad Request` | `Solicitud inválida` | `InvalidPaymentCodeException`, `InvalidSeatForTripException`, `IllegalArgumentException`. |
| `400 Bad Request` | `Error de validación` | `MethodArgumentNotValidException`; agrega una propiedad `errors` con errores por campo. |
| `404 Not Found` | `Recurso no encontrado` | `CustomerNotFoundException`, `TripNotFoundException`, `SeatNotFoundException`, `ReservationNotFoundException`, `TicketNotFoundException`. |
| `409 Conflict` | `Conflicto de negocio` | `SeatNotAvailableException`, `ReservationExpiredException`, `ReservationCannotBeCancelledException`, `ReservationNotConfirmedException`, `PassengerAlreadyCheckedInException`. |
| `500 Internal Server Error` | `Error interno` | Cualquier otra `Exception`; el detalle se mantiene genérico: `Ocurrió un error inesperado`. |

Puntos para documentar con precisión:

- Las búsquedas de cliente y reserva pueden retornar `404` vacío al no encontrar resultado, en vez del `ProblemDetail` del manejador global.
- El manejador de validación está implementado, pero los request DTO revisados no tienen restricciones como `@NotNull`, `@Email` o `@Positive`, y los parámetros `@RequestBody` no están anotados con `@Valid`. Por lo tanto, no se debe prometer validación de campos que no está actualmente aplicada.
- No todas las excepciones de dominio tienen por ahora un mapeo explícito propio; evitar atribuirles un código que el manejador no declare.
- La documentación de cada operación debe incluir solo respuestas posibles y respaldadas por el controlador y el manejador global.
- No se ha ejecutado una petición HTTP real para confirmar cómo se serializan `HttpMessageNotReadableException` (JSON malformado), conversiones inválidas de `Long`/enum, ni excepciones de aplicación desde el adaptador. El `@ExceptionHandler(Exception.class)` podría convertir excepciones de conversión/deserialización en `500`; tratarlo como riesgo inferido hasta verificarlo mediante pruebas HTTP. No cambiar el comportamiento dentro de esta iniciativa.

### Representación HTTP HATEOAS y cabeceras

Lo verificable estáticamente en el código:

- `CustomerResponseAssembler`: cada entidad tiene `self` y `customers`.
- `ReservationResponseAssembler`: cada entidad tiene `self`; con estado `PENDING_PAYMENT` agrega `confirm` y `cancel`; para otros estados esos enlaces no se agregan.
- `SeatResponseAssembler`: cada asiento incluye `trip-seats`.
- Las colecciones de clientes, reservas y asientos se crean con `CollectionModel.of(...)` y agregan `self`, incluyendo cuando la lista de origen está vacía según el flujo del controlador.
- `POST /customers` y `POST /reservations` devuelven `201 Created` y construyen `Location` como URI relativa (`/api/v1/customers/{id}` y `/api/v1/reservations/{reservationCode}`).

No hay pruebas de controlador/MockMvc ni evidencia de ejecución HTTP en la línea base actual. Por tanto, `Content-Type` negociado, cuerpo JSON HAL exacto para colecciones vacías, enlaces serializados y cabecera `Location` real quedan **pendientes de verificación empírica**. No fijar ni cambiar `produces`, conversores, representación HAL o semántica de `Location` antes de capturar esos resultados.

## 5. Evaluación de enfoques

### Enfoque recomendado inicialmente: code-first con springdoc

Agregar el starter de springdoc para Spring MVC, confirmar su compatibilidad con Spring Boot `4.1.1` y documentar el contrato desde los controladores y DTO existentes. Este enfoque requiere pocos cambios y reduce el riesgo de describir rutas diferentes a las que realmente ejecuta Spring.

La dependencia normalmente publica `/v3/api-docs` y Swagger UI, pero se debe validar las rutas reales con la versión seleccionada y una ejecución local. No requiere un bean para arrancar. Se puede añadir opcionalmente un bean `OpenAPI` para metadatos globales (`Info`, título, descripción, versión, contacto/licencia y `Servers`).

### Paths globales, servidores y grupos

- Las rutas actuales ya incluyen `/api/v1`; mantenerlas tal como están. No agregar el mismo prefijo en un `server.url`, porque produciría rutas duplicadas en la documentación.
- `servers` define el host/base URL de la API, no reemplaza ni debe duplicar los paths de cada controlador. Preferir detección del origen actual o configuración por entorno antes que fijar `localhost` para todos los ambientes.
- `GroupedOpenApi` puede dividir la documentación por conjuntos de rutas/controladores; no es necesario para la primera versión con cuatro controladores. Evaluarlo cuando existan versiones o audiencias distintas.
- La descripción global debe explicar propósito, alcance y convenciones de la API, pero no sustituir la documentación de cada endpoint.

### Especificación YAML/JSON y contrato previo

OpenAPI YAML o JSON es adecuado como contrato previo (contract-first) si los consumidores deben aprobar la API antes de implementar o si varios equipos mantienen el contrato. En ese caso debe definirse claramente que el archivo es la fuente de verdad y establecer validación de conformidad en CI.

Para el estado actual se recomienda generar la especificación desde el código y exportar `/v3/api-docs` como artefacto revisable. No mantener en paralelo un YAML manual autoritativo y anotaciones que describan la misma API: ambas fuentes pueden divergir. Si más adelante se adopta contract-first, planear una migración explícita y automatizar la comparación.

## 6. Plan por etapas de impacto mínimo

### Etapa 1: baseline del contrato actual (ejecutada parcialmente)

1. Registrar rutas activas, verbos, parámetros, cuerpos, tipos de respuesta y códigos HTTP antes de incorporar dependencias.
2. Confirmar el inventario contra los mappings de los cuatro controladores y el `GlobalExceptionHandler`.
3. Registrar el resultado de las pruebas previas a la dependencia y cualquier falla preexistente.
4. Establecer qué pruebas HTTP de regresión faltan para fijar status, headers, Content-Type, HATEOAS y errores de conversión/deserialización.
5. Proponer flags configurables por ambiente para OpenAPI y Swagger UI, ambos deshabilitados por defecto y habilitados explícitamente en local. Mantener sin cambios la política actual de Actuator.

**Salida:** evidencia del contrato observable/estático y bloqueos registrados, sin cambios funcionales ni de dependencias. La Etapa 1 no se considera cerrada para pasar a implementación hasta contar con una línea base de regresión HTTP.

### Etapa 2: integración mínima (implementada y verificada con Java 21)

1. Resolver y revisar el árbol efectivo completo de springdoc con la versión de Spring Boot fijada, incluidas posibles colisiones transitivas; no actualizar/degradar ninguna dependencia existente.
2. Solo después de validar el grafo, añadir una sola dependencia de UI apropiada para Spring MVC.
3. Agregar propiedades configurables por ambiente: Swagger UI y OpenAPI deshabilitados por defecto y habilitados explícitamente en el perfil local. No tocar Domain, Application, puertos ni casos de uso.
4. No agregar bean global, grupos, security scheme ni configuración de servidor salvo que exista una necesidad confirmada.
5. Ejecutar compilación, pruebas HTTP de regresión y arranque; verificar `/v3/api-docs`, Swagger UI y rutas/operaciones. El conteo debe distinguir 7 claves OpenAPI efectivas (o aclarar documentalmente la octava expresión prefijo sin método) y 12 operaciones.

**Salida:** interfaz navegable y especificación JSON generada, sin alteración de endpoints.

### Etapa 3: descripción del contrato (implementada en infraestructura)

1. Añadir metadatos globales (`Info`) y una introducción breve a reservas, clientes, asientos y check-in.
2. Añadir etiquetas por recurso y descripciones concisas de cada operación, parámetros y cuerpos.
3. Describir respuestas exitosas y errores existentes, incluyendo diferencias entre `404` vacío y `ProblemDetail`.
4. Revisar esquemas para los records, enums, `Ticket`, `CheckIn` y representaciones HATEOAS. Documentar los enlaces como hipermedia si la representación generada no resulta clara.
5. Si se agregan restricciones de validación en DTO, tratarlo como un cambio de comportamiento aparte, con pruebas específicas y actualización simultánea de OpenAPI.

**Salida:** documentación que representa las respuestas y errores que el servicio produce realmente.

### Etapa 4: verificación y mantenimiento (parcial)

1. El usuario realizará manualmente la regresión funcional HTTP; mantener además la prueba automatizada de generación OpenAPI para verificar paths, operaciones y respuestas documentadas.
2. Revisar que no se hayan alterado códigos HTTP, payloads, rutas o configuración de persistencia.
3. Exportar el JSON/YAML generado para revisión en cambios de API y, si el equipo lo requiere, publicar el artefacto desde CI.
4. Actualizar `ARQUITECTURA_HEXAGONAL.md`, `design.md` y `flujov1.md` para separar el estado actual del diseño futuro y mantener el diagrama/flujo alineado con los controladores existentes.

## 7. Criterios de aceptación

- La integración compila y arranca con Java 21 y Spring Boot `4.1.1`, sin cambiar versiones existentes, una vez superado el bloqueo de compilación preexistente.
- Swagger UI/OpenAPI presenta 12 operaciones activas una sola vez; los mappings comentados no aparecen. El número de claves `paths` se verifica como 7 en el código actual. La expresión raíz `/api/v1/trips` no se cuenta como path OpenAPI mientras no haya un mapping de método.
- Los paths mantienen `/api/v1` exactamente una vez.
- Los cuerpos y esquemas documentados corresponden a los DTO y respuestas actuales; HATEOAS (incluidas colecciones vacías), Content-Type y `Location` se contrastan con respuestas HTTP reales.
- Se documentan los códigos de error que realmente devuelve el servicio, sin inventar validaciones.
- La regresión funcional manual cubre rutas, status, payloads, Content-Type, enlaces HATEOAS, Location y errores para solicitudes representativas, incluyendo JSON inválido y parámetros no convertibles.
- Swagger UI y OpenAPI quedan deshabilitados por defecto y solo se habilitan explícitamente en local.
- Ninguna clase de Domain/Application, puerto o caso de uso se modifica.
- Los documentos de arquitectura distinguen componentes implementados de componentes planeados.

## 8. Archivos que previsiblemente cambiarían al implementar

- `../pom.xml`: dependencia springdoc con versión compatible verificada.
- `src/main/java/org/example/ticketreservation/infrastructure/adapter/in/rest/*.java`: anotaciones de operaciones y respuestas; solo si hacen falta.
- Configuración de infraestructura (`application.yml` y configuración específica del perfil local): flags de OpenAPI/Swagger UI; ambos apagados por defecto.
- Un archivo de configuración OpenAPI bajo `infrastructure/config` o junto al adaptador REST: únicamente si se define `OpenAPI` bean, grupos o ajustes adicionales.
- `src/main/java/org/example/ticketreservation/infrastructure/adapter/in/rest/request/*.java` y posiblemente DTO de respuesta: anotaciones de esquema solo cuando aporten claridad; restricciones de validación quedan fuera del cambio mínimo.
- `ARQUITECTURA_HEXAGONAL.md`, `design.md` y `flujov1.md`: alineación documental con el código actual.

## 9. Resultado de ejecución de Etapa 1

**Alcance efectivamente ejecutado:** lectura de `../pom.xml`, los tres `.md`, controladores, assemblers, DTO de entrada/salida, configuración y manejador global; consulta de metadata/POMs publicados de springdoc; ejecución de `mvn -q test` antes de la dependencia. No se modificaron dependencias ni código de producción durante esta etapa.

| Verificación | Resultado |
|---|---|
| Inventario de API | 12 mappings de método activos en cuatro controladores; 7 claves de ruta efectivas. La octava expresión es el prefijo `/api/v1/trips` sin operación HTTP. |
| Línea base de pruebas | Maven ejecutó 6 pruebas: 5 pasaron y 1 falló. Falla preexistente reportada: `ReservationServiceTest.shouldExpireReservationAndReleaseSeat`, que esperaba `ReservationExpiredException` y no la recibió (`ReservationServiceTest.java:286`). |
| Cobertura HTTP de regresión | No hay `@WebMvcTest`, MockMvc ni pruebas de integración/controller en `../src/test`; solo tests de servicios. Content-Type, cabeceras, HAL y errores HTTP no tienen una línea base automatizada. |
| Compatibilidad springdoc | La documentación oficial confirma springdoc 3.x para Boot 4.x y Java 17+. Los POM publicados alinean 3.1.1 con Boot 4.1.0 y 3.2.1 con Boot 4.2.0; 3.1.1 es candidato para validación con Boot 4.1.1, pero la compatibilidad transitiva efectiva no queda demostrada sin resolver el árbol combinado y arrancar/compilar una integración. |
| Configuración por ambiente | `application.yml` actual no contiene propiedades springdoc ni perfiles que las activen. Requisito acordado para implementación: defaults apagados y activación local explícita, sin tocar exposición de Actuator. |
| Restricción arquitectónica | No se requiere modificar Domain, Application, puertos ni casos de uso; cualquier dependencia/configuración/anotación va en infraestructura. |

### Riesgos y bloqueos identificados al cierre de Etapa 1

1. **Falla preexistente de prueba:** el baseline completo no está verde por la falla de expiración indicada. No atribuirla a Swagger ni corregirla dentro de esta iniciativa.
2. **Evidencia HTTP pendiente:** status, Content-Type, Location, HAL/enlaces, colección vacía, JSON inválido y conversión de parámetros quedan para la regresión manual indicada por el usuario.
3. **Compatibilidad pendiente:** la alineación documental de versiones no bastaba para cerrar el análisis; revisar el grafo real al agregar springdoc y probar generación con Boot 4.1.1.
4. **Conteo de paths:** resolver la convención documental de “8 paths”. La inspección del código confirma 7 claves OpenAPI y 12 operaciones; contar el prefijo `/api/v1/trips` como octava clave sería inexacto, pues no existe mapping de método para él.
5. **Errores HTTP no confirmados:** la excepción global captura `Exception`; el resultado de errores de deserialización y conversión debe capturarse en pruebas y registrarse como deuda técnica si el código actual devuelve un status inesperado. No corregirlo en esta iniciativa.

**Decisión de etapa:** Etapa 1 quedó ejecutada en su inventario y revisión documental. El usuario autorizó que la regresión funcional se haga manualmente, por lo que se continuó con la integración manteniendo la falla preexistente separada.

## 10. Avance tras autorización para iniciar

Se continuó con la integración manteniendo el alcance en infraestructura:

- Se agregó `springdoc-openapi-starter-webmvc-ui` `3.1.1`, sin cambiar versiones existentes.
- `application.yml` deja OpenAPI y Swagger UI apagados por defecto mediante `OPENAPI_ENABLED` y `SWAGGER_UI_ENABLED`.
- `application-local.yml` los habilita al activar explícitamente el perfil `local`; cada flag puede deshabilitarse por variable de entorno.
- Se agregó `OpenApiConfiguration` con contexto introductorio y etiquetas/descripciones/respuestas para los cuatro controladores. No se añadió un prefijo `server` global: los paths conservan `/api/v1` exactamente como están.
- Se documentaron respuestas de éxito y errores de negocio respaldados por los servicios y el manejador global. La deserialización y conversión de parámetros no se presenta como comportamiento confirmado.
- Se agregó `OpenApiDocumentationTest`, que solicita `/v3/api-docs` y verifica 7 paths, 12 operaciones, metadatos de API y presencia de respuestas documentadas.
- No se modificaron Domain, Application, puertos, casos de uso ni reglas de negocio.

### Verificación y límites

| Comprobación | Resultado |
|---|---|
| Árbol de dependencias con springdoc | Resuelve springdoc 3.1.1 / Swagger Core Jakarta 2.2.55 y conserva Spring Boot 4.1.1, Spring Framework 7.0.9 y HATEOAS 3.1.2. |
| Medición transitiva Jackson | Swagger Core declara dependencias gestionadas originalmente contra Jackson 2.22.1, pero la gestión de dependencias existente del proyecto selecciona Jackson Databind 2.21.5 y annotations 2.21. No se cambió ninguna versión. Es una diferencia de versiones que requiere confirmación funcional con la ejecución completa antes de cerrar compatibilidad. |
| Compilación limpia | `mvn clean test` con el JDK 21 fijado por `.tool-versions` compiló correctamente las 95 clases de producción y las 5 pruebas. La falla Lombok observada previamente ocurrió cuando Maven se ejecutó accidentalmente bajo Java 27; con Java 21 el procesamiento de anotaciones funcionó sin cambiar la configuración ni la dependencia Lombok. |
| Compilación aislada | Los controladores/configuración OpenAPI modificados y la prueba se compilaron con `javac -proc:none` contra el classpath Maven resuelto. |
| Prueba OpenAPI | `OpenApiDocumentationTest` pasó bajo Java 21: genera `/v3/api-docs` y valida 7 paths, 12 operaciones, metadatos y una respuesta `409`. |
| Suite completa | `mvn test` ejecutó 7 pruebas: 6 pasaron y continúa fallando únicamente `ReservationServiceTest.shouldExpireReservationAndReleaseSeat` (línea 286), igual que en el baseline previo a springdoc. |
| Regresión HTTP funcional | Queda para ejecución manual del usuario. Debe revisar la UI, status, payload, Content-Type, HATEOAS/enlaces, colecciones vacías, `Location`, deserialización inválida, parámetros no convertibles y errores de negocio en el servicio desplegado. |
| Perfil local | Activación prevista: `SPRING_PROFILES_ACTIVE=local`; UI en `/swagger-ui/index.html`, documento JSON en `/v3/api-docs`. Requiere que la aplicación pueda iniciar con su configuración normal de base de datos y servicios externos. |

### Riesgos y pendientes

1. **Maven debe usar Java 21:** la ejecución con Java 27 no es la configuración fijada por el proyecto y causó fallas de annotation processing Lombok. Usar el Java indicado en `.tool-versions`.
2. **Mediación Jackson observada:** Boot gestiona Jackson 2.21.5 en este proyecto frente a 2.22.1 solicitada transitivamente por Swagger Core. La compilación limpia y generación OpenAPI pasaron con esa mediación; se mantiene visible para el mantenimiento de versiones.
3. **Pruebas manuales pendientes:** serialización, `Location`, UI y excepciones de conversión/deserialización deben verificarse manualmente; cualquier diferencia se registra como deuda técnica, sin corregirla dentro de esta iniciativa.
4. **Prueba de servicio preexistente:** el baseline sigue reportando la falla `ReservationServiceTest.shouldExpireReservationAndReleaseSeat`.

La integración documental y el endpoint OpenAPI están implementados y la generación quedó validada con Java 21. Para cerrar la iniciativa queda la regresión manual acordada; la suite automatizada continúa mostrando una falla preexistente independiente de Swagger. No se actualizaron dependencias existentes ni se modificaron capas de dominio/aplicación.
