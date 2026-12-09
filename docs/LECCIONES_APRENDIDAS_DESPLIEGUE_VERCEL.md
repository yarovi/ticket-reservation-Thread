# Ticket Reservation API --- Lecciones aprendidas del despliegue

**Fecha:** 9 de diciembre de 2026 · **Estado:** despliegue en Vercel confirmado por el usuario.

Stack: Java 21, Spring Boot 4.1.1, Maven, Podman, Vercel Docker Runtime, Supabase/PostgreSQL, MongoDB Atlas, Google Cloud Pub/Sub, Spring Security, Swagger/OpenAPI y Bruno.

## 1. Empaquetado ejecutable de Spring Boot

**Incidente:** `no main manifest attribute, in app.jar`. Maven generaba un JAR convencional, no un JAR ejecutable de Spring Boot.

**Solución:** añadir al bloque `build/plugins` del POM existente, sin eliminar el compilador ni cambiar el nombre del artefacto:

``` xml
<plugin>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-maven-plugin</artifactId>
</plugin>
```

El parent de Spring Boot gestiona la versión y la ejecución de `repackage`. Comprobar:

``` bash
mvn clean package
unzip -p target/ticket-reservation-Thread-1.0-SNAPSHOT.jar META-INF/MANIFEST.MF
```

Resultado esperado: `Main-Class: org.springframework.boot.loader.launch.JarLauncher`, `Start-Class: org.example.ticketreservation.TicketReservationApplication` y `BOOT-INF/lib/`. El comando `mvn clean package spring-boot:repackage` sirvió para diagnosticar el problema, pero no debe ser un requisito manual permanente.

Referencia: https://docs.spring.io/spring-boot/maven-plugin/packaging.html

## 2. Configuración centralizada y puerto del runtime

**Incidente:** Vercel esperaba `$PORT=80`, mientras Tomcat escuchaba en 8080. La aplicación arrancaba correctamente en unos 13--14 segundos, pero el proxy no podía conectarse.

**Solución efectiva confirmada:** registrar `PORT=8080` en Vercel (Production) y redesplegar. No confundir el puerto HTTPS público (443) con el puerto interno del contenedor.

Configuración recomendada, centralizada en `application.yml`:

``` yaml
spring:
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:local}
server:
  port: ${PORT:8080}
```

Integrar en los bloques existentes; no duplicar claves YAML. Eliminar la definición redundante de `server.port` en los perfiles hijos. `SERVER_PORT` es una variable que Spring Boot puede asociar directamente con `server.port` y prevalecer sobre YAML; evitar mantenerla junto con `PORT`. En local, `.env` puede contener `PORT=8080`.

`EXPOSE 8080` es metadata: no publica, redirige ni obliga a escuchar en ese puerto. `-p 8080:80` en Podman sí establece un mapeo host:contenedor. Vercel enruta al puerto configurado en su runtime. No imponer `ENV PORT=8080` en la imagen si se busca portabilidad.

**Diagnóstico antes de redesplegar:**

``` bash
rg -n 'SERVER_PORT|server\.port|PORT|port:' src/main/resources Dockerfile.vercel
rg -o '^[A-Za-z_][A-Za-z0-9_]*=' .env | sed 's/=$//'
git status --short
git log -1 --oneline
```

Verificar el commit del deployment y las variables de Production. No asumir que un cambio local ya está desplegado. El valor efectivo del puerto se comprueba en `Tomcat started on port 8080` y mediante una petición HTTP real.

Referencias: https://vercel.com/kb/guide/docker · https://vercel.com/docs/environment-variables · https://docs.spring.io/spring-boot/reference/features/external-config.html · https://docs.docker.com/reference/dockerfile/#expose

## 3. Construcción y prueba local con Podman

Ejemplo de `Dockerfile.vercel` (mantener el archivo real si ya funciona):

``` dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/ticket-reservation-Thread-1.0-SNAPSHOT.jar app.jar
RUN groupadd --system spring && useradd --system --gid spring spring
USER spring:spring
ENV SPRING_PROFILES_ACTIVE=cloud
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60.0", "-jar", "app.jar"]
```

El nombre explícito del JAR evita ambigüedad si existen varios artefactos. Ejecutar las pruebas Maven antes de construir una imagen que omite tests.

``` bash
mvn clean verify
podman build -f Dockerfile.vercel -t localhost/ticket-reservation:cloud .
podman images
podman run --rm --name ticket-reservation --pull=never \
  --env-file .env -e SPRING_PROFILES_ACTIVE=cloud -e PORT=8080 \
  -p 8080:8080 localhost/ticket-reservation:cloud
```

**Lecciones:** la etiqueta `:cloud` no activa un perfil Spring; el perfil se configura independientemente. Un tag inexistente puede provocar un intento de descarga del registro remoto. `--pull=never` permite detectar ese error. Reconstruir la imagen después de cambiar código o configuración. La advertencia SVE observada en el Mac no fue la causa del fallo del JAR. No usar `--no-cache` sistemáticamente.

Referencia: https://docs.podman.io/en/latest/markdown/podman-run.1.html

## 4. Google Cloud Pub/Sub: identidad y permisos

**Incidentes:** `Your default credentials were not found` dentro del contenedor; posteriormente `type authorized_user not recognized. Expecting service_account`.

ADC (Application Default Credentials) del equipo anfitrión no se transmite automáticamente al contenedor. Un JSON `authorized_user` corresponde a credenciales de usuario; no es intercambiable con `service_account`. `UserCredentials` permitió una prueba temporal, pero la solución cloud utiliza una cuenta de servicio dedicada.

### Procedimiento aplicado

1.  Abrir [Cuentas de servicio](https://console.cloud.google.com/iam-admin/serviceaccounts?project=fy26-507021). Crear una cuenta dedicada; no asignar roles amplios al proyecto.
2.  Abrir [Temas Pub/Sub](https://console.cloud.google.com/cloudpubsub/topic/list?project=fy26-507021). Seleccionar `reservation-events` → Permisos → Agregar entidades. Introducir el correo exacto de la cuenta de servicio y seleccionar **Publicador de Pub/Sub** (`roles/pubsub.publisher`), no Pub/Sub Lite.
3.  En Cuentas de servicio → cuenta creada → Claves → Agregar clave → Crear clave nueva → JSON. Si una política de organización lo impide, consultar al administrador o evaluar federación de identidades; no desactivar controles sin autorización.
4.  Comprobar el tipo sin imprimir secretos:

``` bash
jq -r '.type' ~/Downloads/NOMBRE_ARCHIVO.json
# service_account
```

5.  Sustituir el valor anterior en `.env` (macOS):

``` bash
sed -i '' '/^GCP_CREDENTIALS_JSON=/d' .env
printf '\nGCP_CREDENTIALS_JSON=%s\n' \
  "$(jq -ce . ~/Downloads/NOMBRE_ARCHIVO.json)" >> .env
chmod 600 .env
```

6.  Copiar el valor a Vercel como variable sensible de Production, sin imprimirlo:

``` bash
sed -n 's/^GCP_CREDENTIALS_JSON=//p' .env | pbcopy
```

Limpiar el portapapeles tras pegarlo (`printf '' | pbcopy`). No subir JSON ni `.env` al repositorio o al contexto Docker. Rotar/revocar claves si se exponen; considerar Workload Identity Federation como mejora futura.

### Integración Java

Mantener `PubSubProperties` con `projectId`, `topicId`, `credentialsJson` y evitar que `toString()` revele credenciales. En el YAML común, incorporar a las propiedades existentes:

``` yaml
pubsub:
  project-id: ${PUBSUB_PROJECT_ID}
  topic-id: ${PUBSUB_TOPIC_ID}
  credentials-json: ${GCP_CREDENTIALS_JSON:}
```

Ejemplo del bean en `PubSubConfiguration` (conservar paquetes e imports existentes):

``` java
@Bean(destroyMethod = "shutdown")
public Publisher checkInPublisher(PubSubProperties properties) throws IOException {
    var builder = Publisher.newBuilder(
        TopicName.of(properties.projectId(), properties.topicId()));
    if (properties.credentialsJson() != null && !properties.credentialsJson().isBlank()) {
        try (var input = new ByteArrayInputStream(
                properties.credentialsJson().getBytes(StandardCharsets.UTF_8))) {
            var credentials = ServiceAccountCredentials.fromStream(input)
                .createScoped("https://www.googleapis.com/auth/pubsub");
            builder.setCredentialsProvider(FixedCredentialsProvider.create(credentials));
        }
    }
    return builder.build(); // ADC si no se proporciona JSON
}
```

Imports relevantes: `com.google.auth.oauth2.ServiceAccountCredentials`, `com.google.api.gax.core.FixedCredentialsProvider`, `com.google.cloud.pubsub.v1.Publisher`, `com.google.pubsub.v1.TopicName`, `java.io.ByteArrayInputStream`, `java.io.IOException`, `java.nio.charset.StandardCharsets`.

El rol Publisher permite publicar, no consumir mensajes. Si en el futuro se implementa un consumidor, evaluar permisos de suscriptor sobre la suscripción correspondiente. Arrancar el bean no demuestra que una publicación real haya tenido éxito.

Referencias: https://cloud.google.com/docs/authentication/application-default-credentials · https://cloud.google.com/pubsub/docs/access-control · https://cloud.google.com/iam/docs/keys-create-delete · https://cloud.google.com/iam/docs/workload-identity-federation

## 5. Seguridad de la API: token opaco persistente

### 5.1. Decisiones de arquitectura

Se protege `/api/v1/**` mediante Spring Security y un token Bearer opaco, aleatorio y persistente. No se utiliza JWT, OAuth, login ni caché. Cada petición consulta PostgreSQL (Supabase). El esquema `security` es genérico y permite compartir el mecanismo entre servicios mediante `service_code`.

El cliente conserva el token original; PostgreSQL conserva únicamente su hash SHA-256. Las credenciales GCP son independientes de esta autenticación.

### 5.2. Dependencia Maven

Añadir al POM existente, sin especificar versión porque la gestiona el parent de Spring Boot:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

### 5.3. Crear el esquema y la tabla en Supabase

Acceder a https://supabase.com/dashboard → proyecto → SQL Editor → New query. Ejecutar el DDL acordado:

```sql
CREATE SCHEMA IF NOT EXISTS security;
CREATE TABLE IF NOT EXISTS security.api_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    service_code VARCHAR(100) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    description VARCHAR(150) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ
);
ALTER TABLE security.api_tokens ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON SCHEMA security FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE security.api_tokens FROM PUBLIC, anon, authenticated;
```

Verificar el esquema en Table Editor o mediante SQL. El usuario JDBC debe disponer de acceso efectivo de lectura (incluida la política RLS si corresponde); no conceder acceso a roles públicos para resolver un error de permisos. No se necesita exponer el esquema por la Data API. `expires_at` y `revoked_at` se reservaron para futuras reglas; actualmente el filtro comprueba `active`.

### 5.4. Generar y registrar un token

En macOS, con las trazas de shell desactivadas:

```bash
TOKEN_ORIGINAL=$(openssl rand -hex 32)
TOKEN_HASH=$(printf '%s' "$TOKEN_ORIGINAL" | shasum -a 256 | awk '{print $1}')
printf '%s' "$TOKEN_HASH" | pbcopy
```

`openssl rand -hex 32` genera 32 bytes aleatorios (256 bits), representados por 64 caracteres hexadecimales. SHA-256 también produce 64 caracteres hexadecimales: la longitud no permite distinguir el original del hash. `printf` evita incorporar un salto de línea al cálculo.

En SQL Editor, sustituir `HASH_GENERADO` por el hash del portapapeles:

```sql
INSERT INTO security.api_tokens (service_code, token_hash, description)
VALUES ('ticket-reservation', 'HASH_GENERADO', 'Acceso API de pruebas');
```

Verificar sin revelar el hash:

```sql
SELECT id, service_code, description, active, created_at
FROM security.api_tokens
WHERE service_code = 'ticket-reservation';
```

Copiar ahora el token **original** para configurar Bruno o Swagger y guardarlo en un gestor de secretos:

```bash
printf '%s' "$TOKEN_ORIGINAL" | pbcopy
```

Limpiar el portapapeles después de usarlo (`printf '' | pbcopy`). No subir tokens a Git ni almacenarlos en el `.env` del backend: el servidor no necesita conocer el original de antemano.

### 5.5. Integración con Spring Security

Configuración común en `application.yml`, dentro del bloque `app` existente:

```yaml
app:
  security:
    service-code: ${SECURITY_SERVICE_CODE:ticket-reservation}
```

`SECURITY_SERVICE_CODE` es interno del servidor; no se envía como header. No es obligatorio registrarlo en Vercel si coincide con el valor por defecto.

Responsabilidades de los componentes acordados (referencia de diseño, no copia auditada del código final):

- `ApiTokenRepository`: utiliza el `JdbcTemplate` existente y una consulta parametrizada.
- `ApiTokenFilter`: `OncePerRequestFilter`; extrae el Bearer, valida formato hexadecimal de 64 caracteres, calcula SHA-256 con UTF-8, consulta el repositorio y establece el `SecurityContext` si es válido. No registrarlo simultáneamente como filtro servlet y filtro de Spring Security.
- `SecurityConfiguration`: inyecta `app.security.service-code`; cadena stateless para `/api/v1/**`, sin login, HTTP Basic ni CSRF para esta API Bearer. Registra el filtro antes de `UsernamePasswordAuthenticationFilter`. Una segunda cadena permite Swagger, OpenAPI y `/actuator/health`, denegando otras rutas según el diseño acordado.

Consulta del repositorio:

```sql
SELECT EXISTS (
    SELECT 1 FROM security.api_tokens
    WHERE token_hash = ? AND service_code = ? AND active = TRUE
);
```

Ejemplo Java del cálculo, equivalente al comando de terminal:

```java
String hash = HexFormat.of().formatHex(
    MessageDigest.getInstance("SHA-256")
        .digest(token.getBytes(StandardCharsets.UTF_8))
);
```

Imports: `java.util.HexFormat`, `java.security.MessageDigest`, `java.nio.charset.StandardCharsets`. Gestionar `NoSuchAlgorithmException` según el filtro existente.

Flujo: cliente → Authorization Bearer original → filtro → SHA-256 → consulta por hash + servicio + active → SecurityContext → controller. Token ausente o inválido: 401; error de acceso a la BD: 503 según el filtro diseñado. El aviso de contraseña generada de Spring Boot no implica por sí solo que el filtro Bearer falle; revisar la autoconfiguración del usuario en memoria por separado.

### 5.6. Validación con curl, Bruno y Swagger

```bash
BASE_URL=http://localhost:8080
curl -i "$BASE_URL/api/v1/customers"
curl -i -H 'Authorization: Bearer invalido' "$BASE_URL/api/v1/customers"
curl -i -H "Authorization: Bearer $TOKEN_ORIGINAL" "$BASE_URL/api/v1/customers"
```

Los dos primeros deben devolver 401; el tercero debe permitir la operación (normalmente 200 para este GET). Repetir cambiando `BASE_URL` por la URL HTTPS de Vercel.

**Bruno:** abrir la colección → Auth → Bearer Token → introducir el original, sin prefijo `Bearer`; las peticiones deben heredar la autenticación de la colección. Alternativamente, en Headers, añadir `Authorization` con valor `Bearer TOKEN_ORIGINAL`. Utilizar una sola modalidad para evitar headers duplicados. Mantener el secreto fuera de los archivos versionados. Ambas modalidades funcionaron en las pruebas locales.

**Swagger:** abrir `/swagger-ui/index.html`, seleccionar el servidor correcto, pulsar Authorize e introducir el original sin prefijo. El esquema OpenAPI es HTTP Bearer (`bearerAuth`), no JWT. Comprobar que `/v3/api-docs` incluye `components.securitySchemes` y `security`.

### 5.7. Incidente real: HTTP 401 con un token aparentemente válido

Inicialmente curl y Bruno devolvían 401 porque se había guardado el token original en `token_hash`. El filtro calculaba SHA-256 del original recibido y no encontraba coincidencia. La corrección fue almacenar el hash y seguir enviando el original. Después curl funcionó; se corrigió también la configuración de Authorization de Bruno y se confirmaron ambas modalidades.

Orden de diagnóstico para futuros 401:

1. Confirmar que el cliente envía exactamente un header Authorization con esquema Bearer y el original, sin comillas ni prefijo duplicado.
2. Recalcular el hash del original con `printf` y comprobar que coincide con el registrado, sin publicar valores secretos.
3. Confirmar `service_code`, `active=true` y que la aplicación apunta a la base de datos correcta.
4. Verificar acceso JDBC al esquema y tabla. Diferenciar un 401 de un 503 por fallo de persistencia.
5. Probar primero curl; solo después revisar Bruno o Swagger. No cambiar el filtro ni regenerar tokens sin identificar la causa.

### 5.8. Revocación y rotación manual

Para invalidar un token específico, utilizar su UUID obtenido en la consulta administrativa:

```sql
UPDATE security.api_tokens
SET active = FALSE, revoked_at = NOW(), updated_at = NOW()
WHERE id = 'UUID_DEL_TOKEN' AND service_code = 'ticket-reservation';
```

La siguiente petición debe recibir 401 porque no hay caché. Para rotar, crear un nuevo token, actualizar el cliente y revocar el anterior. No reutilizar tokens de otros servicios. Las pruebas de revocación/rotación son recomendaciones pendientes de confirmación, no resultados observados.

Referencias y accesos:

- Supabase Dashboard: https://supabase.com/dashboard
- RLS: https://supabase.com/docs/guides/database/postgres/row-level-security
- Spring Security: https://docs.spring.io/spring-security/reference/servlet/architecture.html
- Bruno: https://docs.usebruno.com/
- OpenAPI Bearer: https://swagger.io/docs/specification/v3_0/authentication/bearer-authentication/

## 6. Swagger y servidores

`OPENAPI_SERVER_CLOUD` identifica la URL pública de la API para el selector de servidores de Swagger. No controla el puerto de Tomcat ni la autenticación GCP.

``` dotenv
OPENAPI_ENABLED=true
SWAGGER_UI_ENABLED=true
OPENAPI_SERVER_CLOUD=https://DOMINIO-REAL.vercel.app
```

`OPENAPI_SERVER_LOCAL` tiene como valor por defecto `http://localhost:8080`. Mantener la configuración común en el padre cuando no haya diferencias reales por perfil. OpenAPI utiliza un esquema HTTP Bearer global (`bearerAuth`), sin declarar JWT. Introducir el token original en Authorize, sin prefijo Bearer adicional. No habilitar persistencia del token en el navegador.

Rutas de comprobación: `/swagger-ui/index.html`, `/v3/api-docs`, `/actuator/health`, `/api/v1/customers`. En Bruno usar autenticación Bearer a nivel de colección y cambiar únicamente la URL base entre local y cloud. No enviar el token a servidores no confiables.

Referencia: https://springdoc.org/ · https://swagger.io/docs/specification/v3_0/authentication/bearer-authentication/

## 7. Inventario de variables de Vercel

Acceso: https://vercel.com/dashboard → proyecto → Settings → Environment Variables. Seleccionar Production y redesplegar después de modificar variables.

  -------------------------------------------------------------------------------------------
  Variable                            Acción / valor
  ----------------------------------- -------------------------------------------------------
  `PORT`                              **8080**, solución confirmada

  `SERVER_PORT`                       Retirar configuración antigua para evitar conflictos

  `DB_URL`                            Valor JDBC de Supabase

  `DB_USERNAME`                       Usuario JDBC

  `DB_PASSWORD`                       Secreto

  `RESERVATION_EXPIRATION`            Conservar valor existente

  `PUBSUB_PROJECT_ID`                 Proyecto GCP existente

  `PUBSUB_TOPIC_ID`                   `reservation-events`

  `PUBSUB_SUBSCRIPTION_ID`            Conservar valor existente si lo consume la aplicación

  `MONGODB_URI`                       Secreto, conexión Atlas

  `GCP_CREDENTIALS_JSON`              JSON compacto de cuenta de servicio; secreto

  `OPENAPI_ENABLED`                   `true` para la demo

  `SWAGGER_UI_ENABLED`                `true` para la demo

  `SPRING_PROFILES_ACTIVE`            `cloud`

  `OPENAPI_SERVER_CLOUD`              URL HTTPS real del proyecto

  `SECURITY_SERVICE_CODE`             Opcional; default `ticket-reservation`
  -------------------------------------------------------------------------------------------

Los avisos «Needs Attention» de `DB_PASSWORD` y `MONGODB_URI` deben inspeccionarse en Vercel; no se confirmó su causa. No inventar variables: contrastar los placeholders del código con los nombres reales. Consolas: https://supabase.com/dashboard · https://cloud.mongodb.com/ · https://console.cloud.google.com/ · https://vercel.com/dashboard

## 8. Runbook para futuros despliegues

-   [ ] Consultar documentación del runtime antes de decidir puertos o credenciales.
-   [ ] Revisar cambios y ejecutar `mvn clean verify`; no ocultar fallos con `-DskipTests`.
-   [ ] Verificar manifiesto JAR y construir imagen con tag correcto.
-   [ ] Probar localmente con el perfil cloud y el mismo puerto del destino.
-   [ ] Comprobar autenticación, operaciones PostgreSQL/MongoDB y publicación real Pub/Sub.
-   [ ] Revisar `.gitignore` y `.dockerignore`: excluir `.env`, variantes privadas y JSON de claves; no excluir indiscriminadamente JSON legítimos.
-   [ ] Confirmar variables, entorno Production, commit y deployment correctos.
-   [ ] Validar logs y HTTP después del despliegue.

``` bash
BASE_URL=https://DOMINIO-REAL.vercel.app
curl -i "$BASE_URL/actuator/health"
curl -i "$BASE_URL/api/v1/customers" # esperado: 401
curl -i -H "Authorization: Bearer $TOKEN_ORIGINAL" "$BASE_URL/api/v1/customers"
curl -fsS "$BASE_URL/v3/api-docs" | jq '{servers, security}'
```

Para evitar registrar secretos, cargar el token desde almacenamiento seguro y no activar trazas de shell (`set -x`). Las pruebas funcionales de check-in deben utilizar datos de prueba válidos y comprobar el evento en Pub/Sub.

## 9. Lecciones de metodología y pendientes

-   Diferenciar síntomas de causas: error de manifiesto, ADC ausente, tipo de credencial incorrecto y puerto del proxy fueron cuatro incidentes distintos.
-   Una hipótesis no es una causa confirmada. Comparar configuración efectiva, código desplegado y documentación antes de modificar archivos.
-   Aplicar un cambio mínimo por incidente, verificarlo y conservar el estado funcional. No introducir nuevas variables o paquetes sin necesidad.
-   Centralizar propiedades comunes en `application.yml`; usar perfiles hijos solo para diferencias reales.
-   El arranque correcto no equivale a una prueba integral. Los logs de descubrimiento de MongoDB tampoco prueban una operación de lectura/escritura exitosa.
-   El test de expiración de reservas tuvo un problema previo de Mockito (se invocaba un `ConfirmationService` simulado en lugar del real); comprobar suite completa y persistencia de expiración/liberación ante excepciones. No se confirmó el resultado final de esa suite.
-   Evaluar comportamiento de tareas programadas y consumidores persistentes bajo escalado a cero, límites del runtime, conexiones de base de datos y arranques en frío antes de considerar producción real.

**Alcance de este documento:** recoge los incidentes y decisiones de la sesión. El usuario confirmó que el despliegue finalmente funciona tras configurar `PORT=8080`. No se dispone de una auditoría del commit final ni de evidencia individual de todas las pruebas funcionales. Los fragmentos son referencias reproducibles, no una copia certificada del repositorio. Los enlaces son puntos de acceso y documentación de referencia; no se han revalidado en esta elaboración.
