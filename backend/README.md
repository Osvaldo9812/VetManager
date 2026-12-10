# VetManager Backend · Fase 6

Base Java 21 y Maven con Spring Boot 3.5.16 y Springdoc 2.10.0. El proyecto reserva paquetes por funcionalidad y centraliza el contrato HTTP transversal. Los records y las clases de configuración son suficientes para este alcance, por lo que se prescindió de Lombok.

## Ejecutar en Windows

Desde backend, con JAVA_HOME apuntando a un JDK 21 y Maven en Path:

~~~powershell
mvn.cmd --version
mvn.cmd verify
mvn.cmd spring-boot:run
~~~

Para explorar Swagger en local, ejecuta la aplicación con el perfil de desarrollo:

~~~powershell
mvn.cmd '-Dspring-boot.run.profiles=dev' spring-boot:run
~~~

- Salud pública en [GET /api/v1/health](http://localhost:8080/api/v1/health). Devuelve HTTP 200 y `{"status":"UP"}` si el proceso atiende HTTP. Esta señal mide vida del proceso.
- En dev, [Swagger UI](http://localhost:8080/swagger-ui/index.html) y [JSON OpenAPI](http://localhost:8080/v3/api-docs). Mantener dev para uso local.
- La seguridad de arranque permite salud y, con dev, documentación. Para autenticación JWT y cuenta inicial, consulta la [guía de autenticación](../docs/security/autenticacion-jwt.md).
- El perfil predeterminado permite arrancar sin conexión. Activa el perfil mysql para conectar a MySQL 8, aplicar Flyway y validar los mapeos JPA. Consulta la [guía de persistencia](docs/persistencia-mysql.md).

## Contrato HTTP inicial

La respuesta exitosa usa un DTO JSON y el código HTTP correspondiente. Los errores usan `application/problem+json` con `type`, `title`, `status`, `detail`, `code` y `traceId`. La cabecera `X-Trace-Id` permite localizar la operación en los logs. El servicio genera el identificador para mantener el contexto de registro bajo su control.

Al añadir DTOs, usar Bean Validation, por ejemplo `@NotBlank` en un nombre y `@Valid` en la entrada del controlador. Una entrada legible que incumple restricciones de MVC devuelve 422 con los campos. Un JSON mal formado devuelve 400. Un fallo interno devuelve un mensaje genérico y el log registra el tipo de excepción, sin datos del cuerpo de la petición. Las reglas de negocio vivirán en sus módulos.

## Archivos

Las rutas Java principales son relativas a `src/main/java/com/vetmanager`. Las pruebas se ubican en `src/test/java/com/vetmanager`.

| Archivo | Propósito |
| --- | --- |
| `pom.xml` | Define Java, dependencias Spring Web, JPA, Validation, Security y Springdoc, y el ciclo Maven. |
| `.gitignore` | Excluye binarios de Maven y configuración local del IDE. |
| `README.md` | Guía de arranque, alcance, contrato HTTP e inventario de archivos. |
| `VetManagerApplication.java` | Punto de entrada de la aplicación. |
| `src/main/resources/application.yml` | Configuración general, arranque sin datasource, Swagger apagado y logs JSON en consola. |
| `src/main/resources/application-dev.yml` | Habilita Swagger UI y OpenAPI para el perfil dev. |
| `config/OpenApiConfig.java` | Define título, versión y descripción del contrato publicado. |
| `common/web/HealthController.java` | Atiende la consulta de salud y define su DTO. |
| `common/web/TraceFilter.java` | Genera y propaga correlación por petición a la respuesta y al contexto de logging. |
| `common/web/ApiProblems.java` | Construye la estructura de error compartida por MVC y seguridad. |
| `common/web/GlobalExceptionHandler.java` | Convierte errores MVC, de validación e inesperados en respuestas HTTP uniformes. |
| `security/SecurityConfig.java` | Define acceso inicial, política sin sesión HTTP y errores de seguridad. |
| `users/package-info.java` | Reserva cuentas y roles. |
| `owners/package-info.java` | Reserva propietarios y responsabilidades. |
| `pets/package-info.java` | Reserva identidad de mascotas. |
| `appointments/package-info.java` | Reserva agenda y citas. |
| `medical/package-info.java` | Reserva expediente y atención clínica. |
| `inventory/package-info.java` | Reserva productos, lotes y existencias. |
| `sales/package-info.java` | Reserva venta y dispensación. |
| Prueba `BackendSmokeTest.java` | Cubre arranque, salud, correlación y rutas cerradas por defecto. |
| Prueba `OpenApiTest.java` | Comprueba el documento OpenAPI de desarrollo y el endpoint de salud. |
| Prueba `common/web/GlobalExceptionHandlerTest.java` | Cubre validación 422 y JSON inválido 400 con un controlador exclusivo de prueba. |

## Conceptos básicos

- **Spring Boot** prepara la aplicación a partir de sus dependencias y configuración. En este proyecto inicia el servidor web y descubre los componentes por paquete.
- **Controller** recibe HTTP y devuelve una respuesta. HealthController traduce un GET en un estado JSON. Un futuro controlador de citas delegaría la reserva a su caso de uso.
- **Service** coordina un caso de uso y sus reglas o transacciones. Por ejemplo, al reservar una cita comprobaría horario y disponibilidad antes de guardar.
- **Repository** define operaciones de lectura y escritura de datos. Spring Data JPA puede implementar una interfaz de repositorio a partir de sus métodos.
- **Entity** es una clase con identidad persistente administrada por JPA, como una futura cita mapeada a una tabla. Un DTO transporta solo los campos acordados para HTTP.
- **API REST** expone recursos mediante rutas y métodos HTTP. Por ejemplo, GET consulta un recurso y POST puede crearlo. La respuesta combina estado HTTP, cabeceras y una representación, como JSON. Cada petición lleva el contexto necesario para procesarse.

Referencias: [Arquitectura VetManager](../docs/architecture/arquitectura-general.md) · [Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html) · [Compatibilidad de Springdoc](https://springdoc.org/v2/faq.html)


## Fase 26 · Reportes y varias sucursales

Implementados reportes administrativos con filtros autorizados por sucursal, tablas, gráficas, Excel/PDF e impresión. V18 conserva datos anteriores en Clínica original y separa stock, ventas, caja y compras por sede. Revisar [funcionamiento y archivos](../docs/modules/reportes-y-estadisticas.md), [arquitectura de sucursales](../docs/architecture/sucursales-y-reportes.md) y [verificación](../docs/setup/verificacion-fase-26.md). Iniciar sesión de nuevo para obtener los nuevos permisos. No se ha iniciado la Fase 27.


## Fase 27 · Notificaciones y recordatorios

Bandeja interna real, reglas/plantillas por sucursal, generación asíncrona en MySQL, correo SMTP con controles explícitos y contrato de WhatsApp desactivado. Worker automático y envíos externos comienzan en false; no se enviaron mensajes reales. [Funcionamiento y archivos](../docs/modules/notificaciones-y-recordatorios.md) · [Configuración y pruebas](../docs/setup/notificaciones.md). La Fase 28 requiere autorización.


## Fase 28 · Validaciones y reglas de negocio

Validaciones decimales compartidas en servicios/Bean Validation y formularios Angular; versiones/duplicados comunes, errores seguros, bloqueo de sucursal en apertura y restricciones aditivas V20. [Matriz](../docs/quality/matriz-reglas-negocio.md) · [Hallazgos y correcciones](../docs/quality/errores-y-correcciones.md) · [Detalle de archivos](../docs/quality/documentacion-tecnica.md) · [Casos y resultados](../docs/quality/casos-de-prueba.md). Ejecutar auditoría de solo lectura y respaldar antes de desplegar sobre datos existentes. No se inicia Fase 29.
