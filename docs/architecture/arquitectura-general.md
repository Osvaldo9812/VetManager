# Arquitectura general

VetManager será una SPA Angular con Angular Material y una API en Java 21 con Spring Boot 3, Spring Data JPA y MySQL 8. Se propone un monolito modular para el piloto de una sede. Cada área tiene límites internos y el backend se despliega como una unidad. Esta organización permite confirmar venta, pago y existencias en una sola transacción. El costo es que los módulos comparten despliegue, capacidad y superficie de fallo.

La arquitectura deriva de [alcance MVP](../07-alcance-del-mvp.md), [reglas](../06-reglas-de-negocio.md), [requerimientos no funcionales](../03-requerimientos-no-funcionales.md) y [pantallas](../design/pantallas.md). Los contratos de este documento son ejemplos de diseño.

~~~mermaid
flowchart LR
  U["Personal de la clínica"] -->|HTTPS| P["Proxy y archivos Angular"]
  P -->|"/api/v1"| B["Spring Boot · módulos de negocio"]
  B -->|JPA e InnoDB| D[("MySQL 8")]
  M["Proceso de migración Flyway"] --> D
  D --> R["Respaldo cifrado externo"]
  B --> O["Logs, métricas y alertas"]
~~~

## Contrato REST

Usar JSON y prefijo /api/v1. Definir recursos, filtros, ejemplos y errores en OpenAPI y revisar cambios con el consumidor Angular. Swagger UI permite explorar el contrato en desarrollo y entornos autorizados. La versión explícita facilita introducir cambios incompatibles, con el costo de mantener versiones durante una transición. Los cambios aditivos deben conservar compatibilidad.

| Ejemplo | Respuesta y propósito |
| --- | --- |
| GET /api/v1/mascotas?nombre=Luna&page=0&size=20 | 200. Resultados paginados con ID, nombre y contexto autorizado para distinguir homónimos. |
| POST /api/v1/citas | 201 con Location si se crea. 409 si el profesional ya tiene una reserva incompatible. |
| POST /api/v1/consultas/31/cierre | 200 con estado resultante. El caso de uso cierra la consulta y actualiza la cita vinculada. |
| POST /api/v1/ventas/24/cobro | 201 con pago y comprobante. Exige Idempotency-Key. Repetir el intento devuelve el resultado original. |

Paginación desde cero, tamaño máximo propuesto de 100, filtros y orden permitidos por recurso y desempate por ID. La paginación por desplazamiento es fácil de integrar con tablas, aunque puede variar entre páginas si se insertan registros. Instantes ISO 8601 en UTC, fechas civiles sin hora y zona IANA de clínica para agenda y reportes. Dinero como decimal exacto en backend y cadena decimal más código de moneda en el contrato para evitar cálculos binarios en el cliente. Confirmar escala y redondeo antes de fijar el esquema.

## Errores y validación

Usar application/problem+json con type, title, status, detail y extensiones code, traceId y errors. Centralizar excepciones de controladores y adaptar los errores de filtros de seguridad al mismo contrato. Proporcionar códigos estables para que Angular decida cómo recuperar la operación. Mantener mensajes públicos sin SQL, trazas internas ni datos sensibles. [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)

| HTTP | Uso |
| --- | --- |
| 400 | JSON inválido o formato incompatible. |
| 401 / 403 | Sesión ausente o inválida / operación prohibida. |
| 404 | Recurso inexistente o fuera del alcance cuando revelar su existencia expone información. |
| 409 | Conflicto con estado actual, como cita ocupada o clave de cobro reutilizada con otros datos. |
| 422 | Datos legibles que incumplen restricciones de entrada, como fin anterior al inicio. |
| 500 / 503 | Fallo inesperado / servicio temporalmente indisponible. Incluir referencia de soporte. |

~~~json
{
  "type": "urn:vetmanager:problem:cita-solapada",
  "title": "Horario ocupado",
  "status": 409,
  "detail": "Selecciona otra franja para el profesional.",
  "code": "CITA_SOLAPADA",
  "traceId": "83b1a201"
}
~~~

El cliente comprueba formato y campos para dar respuesta inmediata. La API valida forma y límites. El caso de uso valida permisos, estado y reglas cruzadas. MySQL protege restricciones persistentes y operaciones concurrentes. La repetición de controles de forma mejora la experiencia y requiere mantener ejemplos de contrato comunes.

## Despliegue y continuidad

Construir imágenes reproducibles con versiones fijadas. En Docker Compose, el proxy sirve Angular y enruta API; Spring y MySQL quedan en red interna. Persistir MySQL en volumen y respaldar fuera del host. Separar secretos de imágenes y archivos versionados. Exponer salud operativa de forma restringida y distinguir disponibilidad para servir tráfico de salud del proceso.

Propuesta de entrega: validar en CI, construir imágenes, probar migración Flyway sobre copia representativa, respaldar, ejecutar migración con credencial específica, actualizar servicios y ejecutar pruebas de humo. Flyway controla el esquema y JPA lo valida. Un fallo de migración detiene la entrega. Volver a una imagen previa exige que el esquema siga siendo compatible. Ante cambio incompatible, usar recuperación ensayada o corrección hacia adelante. Compose simplifica el piloto y deja al host como punto único de fallo. Medir los objetivos provisionales RPO 24 h y RTO 4 h mediante restauración aislada.

## Estrategia de pruebas

| Nivel | Ejemplos y frecuencia |
| --- | --- |
| Unidad | Reglas de intervalos, estados clínicos, arqueo y redondeo. En cada cambio. |
| Integración | API, Spring Security, Flyway y MySQL real con Testcontainers. Probar rollback, bloqueos y dos cobros simultáneos con la misma clave. En CI. |
| Contrato | Validar ejemplos OpenAPI y cambios incompatibles, incluyendo Problem Details y permisos. En CI. |
| Interfaz y E2E | Buscar Luna, agendar, cerrar consulta y recuperar un cobro repetido. Probar teclado y anchos de 320, 768 y 1440 px. En CI para recorridos críticos. |
| Operación | Rendimiento con los datos sintéticos de RNF-03, restauración, migración y humo en entorno previo a producción. |

Las pruebas unitarias dan respuesta rápida. Las de integración detectan el comportamiento real de MySQL y la seguridad, con mayor costo de ejecución. Reservar E2E para recorridos que crucen varias capas.
