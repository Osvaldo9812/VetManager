# Fase 29 — Estrategia de pruebas

## Qué contiene y por qué

Esta fase comprueba el comportamiento implementado hasta la fase 28; no añade módulos ni autoriza la fase 30. Combinamos pruebas pequeñas y rápidas con pruebas reales de MySQL y recorridos en navegador. Una prueba unitaria aísla una regla; una prueba de integración conecta varias capas; una E2E atraviesa navegador, HTTP y persistencia.

| Nivel | Herramientas | Propósito y límite |
|---|---|---|
| Backend unitario/servicios | JUnit 5, AssertJ, Mockito | Reglas, cálculos, validaciones, errores y rechazo antes de consultar repositorios. Los mocks no verifican SQL. |
| Backend HTTP/seguridad/integración | Spring Boot, MockMvc, Testcontainers MySQL 8.4, Flyway | JWT, CSRF, RBAC, controladores, Bean Validation, repositorios JPA/JDBC, restricciones y persistencia. MockMvc evita la red; la base es real. |
| Transacciones y concurrencia | Suites `*IT` | Carreras de agenda, jaulas, existencias, idempotencia y rollback; verificar resultados persistidos, no solo códigos HTTP. |
| Frontend | Angular TestBed, Vitest, HttpTestingController | Componentes, formularios, validadores, servicios, interceptores, guardias y rutas. HTTP simulado permite reproducir errores sin servidor. |
| E2E | Playwright con Edge, HTTPS local, Spring Boot y MySQL temporal | Catorce recorridos reales, con preparación por API y cuentas independientes. No sustituye todos los casos negativos ni todos los navegadores. |

Ejemplo: un cobro con dos productos debe revertir la salida del primero si no hay unidades del segundo. `SalesIT` verifica existencias, pagos, estado, movimientos y caja después del fallo. Un HTTP 409 por sí solo no demostraría atomicidad.

## Datos y protección del entorno

Cada clase de integración dispone de su contenedor MySQL, sin reutilización. Los identificadores y cuentas son sintéticos y únicos. `IsolatedDatabase` fija tanto DataSource como Flyway al contenedor activo, incluso si hay variables de conexión externas. Se prohíbe limpiar esquemas mediante Flyway y se usa Hibernate validate. No se conecta producción ni se carga información real de pacientes.

Los procesos automáticos de notificaciones y facturación quedan deshabilitados. El proveedor fiscal es LOCAL_TEST; no genera un UUID fiscal real. Correo externo está desactivado salvo la suite que inyecta un adaptador falso; SMTP queda sin configurar. Los archivos clínicos usan las ubicaciones temporales de cada IT.

El E2E genera cuentas y certificado HTTPS efímeros, mantiene las cookies Secure y utiliza puertos loopback aleatorios. Se elimina el archivo de credenciales al finalizar normalmente o al fallar el navegador. Si se interrumpe abruptamente la JVM, revisar `backend/target/e2e` y retirar exclusivamente esos artefactos temporales. Las trazas de fallo pueden contener datos y credenciales sintéticos: no publicarlas sin revisión.

## Objetivos de cobertura

Objetivo global por capa: **80 % de líneas y 70 % de ramas**. En reglas críticas (permisos, dinero, idempotencia, estados y concurrencia), objetivo de revisión: **90 % de ramas**, además de pruebas de límites, rechazo y rollback. Es un objetivo de calidad pendiente de alcanzar, no una afirmación de cumplimiento ni un bloqueo nuevo para ejecutar la aplicación.

JaCoCo combina unitarias e integración; V8 mide pruebas Angular e incluye todo `src/app`, excluyendo únicamente specs. E2E no instrumenta el bundle ni aumenta esos porcentajes. La línea base versionada impide retrocesos medidos por `report.mjs --check-coverage`; no reemplaza el objetivo superior. Una reducción de línea base requiere justificación explícita y revisión, no actualización automática en CI.

Un porcentaje indica código ejecutado, no que las aserciones sean correctas. No demuestra integridad de una transacción, ausencia de carreras, seguridad, accesibilidad o calidad clínica. Por eso se cruzan cobertura estructural, matriz funcional y aserciones sobre el estado final. No se añaden pruebas espejo para inflar métricas.

## Ejecución y diagnóstico

En cada cambio: pruebas de la regla afectada y Angular si cambia el contrato. Antes de entrega: build, suite Angular con cobertura, Maven coverage y E2E. Las pruebas fallidas son errores de salida y producen JUnit; no hay reintentos automáticos E2E que oculten inestabilidad. Corregir la causa y ejecutar otra vez. No ejecutar dos Maven sobre el mismo target.

Pendientes para revisar: navegadores adicionales, automatización CI en runner Docker/Edge, pruebas de carga y recuperación de backups, accesibilidad con lector de pantalla, mutación de reglas críticas y mayor cobertura de formularios de módulos extensos. No se afirma haber realizado esas comprobaciones.

## Referencias de herramientas

[Angular: cobertura](https://angular.dev/guide/testing/code-coverage), [Playwright: navegadores](https://playwright.dev/docs/browsers), [JaCoCo](https://www.jacoco.org/jacoco/). Se fijaron Playwright 1.65.0, V8 4.0.18 compatible con el Vitest existente y JaCoCo 0.8.16 compatible con Java 21.
