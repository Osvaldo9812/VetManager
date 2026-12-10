# Hallazgos, parches y decisiones

Este registro distingue defectos comprobados, mejoras preventivas, coincidencias de dependencias y riesgos de operación. No se aplica npm audit fix --force ni se desactiva una prueba para conseguir un resultado verde.

## Cambios de aplicación

| Hallazgo | Corrección | Evidencia |
|---|---|---|
| Solo login contaba intentos en el controller | RequestRateLimiter/SecurityRequestFilter limitan auth y API antes de CSRF, JWT y deserialización. Se conserva LoginThrottle por cuenta/IP. Ventana de un minuto, estado acotado a 10.000 claves, 120 solicitudes auth y 1.800 API por IP como valores iniciales. | Unitarias de vencimiento, saturación y concurrencia; IT 429 y spoofing de IP. |
| No existía auditoría uniforme de accesos | V21 crea seguridad_evento y filtro registra acciones/status/identidad sin cuerpos ni paths libres. GET security-audit requiere AUDIT_READ y pagina por cursor. | IT de 401/403, login, logout, CSRF e identidad; matriz de endpoints. |
| Mensajes Hibernate de restricción pueden incluir un identificador | Se desactivan SqlExceptionHelper y bind; show-sql=false. Conservamos error público genérico y código trazable. | Prueba de duplicado sintético con captura de logs. |
| Entradas JSON pueden consumir recursos antes de Bean Validation | Mapper exclusivo de convertidores HTTP: documento 3 MiB, cadena 1.048.576 caracteres, profundidad 100, número 128 caracteres. | IT de JSON anidado y regresión de catálogo SAT. |
| Build sin defensa CSP estricta | Angular security.autoCsp=true genera hashes; API productiva añade CSP restrictiva. Headers de frontend reproducidos por servidor E2E. | E2E 15/16 y build productivo. |
| Logout con error conserva token local | finalize limpia sesión, sucursal y notificaciones locales, sin afirmar revocación remota si hay fallo de red. | Prueba Angular de 503. |
| Misma identidad SQL para aplicación y migración | Se admiten VET_FLYWAY_URL/USER/PASSWORD separados, con fallback de desarrollo; política exige migración privada y runtime mínimo. | Regresión MySQL usando aislamiento explícito de ambas conexiones. No se aplicaron grants reales. |

## Dependencias: método y corrección

npm audit consulta el lockfile; OSV consulta coordenadas Maven resueltas (137 iniciales, 139 finales) y guarda avisos públicos. Son coincidencias por versión, no una prueba de explotación. Los snapshots antes/después son evidencia fechada, no garantía futura. El escaneo heurístico de 340 archivos principales no encontró patrones de claves/JWT/contraseñas literales; no demuestra ausencia de secretos ni cubre historial Git, entorno o infraestructura.

| Componente | Antes | Después | Motivo |
|---|---|---|---|
| Vitest y coverage-v8 | 4.0.18 | 4.1.12 | Avisos de lectura/ejecución al exponer UI y rutas del mocker; solo tooling, no bundle productivo. |
| Tomcat embed | 10.1.55 | 10.1.61 | Mantenimiento de Servlet 6, sin saltar a Tomcat 11. |
| Jackson BOM | 2.21.4 | 2.21.8 | Corregir familia completa core/databind coherentemente, sin mezclar Jackson 2/3. |
| Log4j BOM | 2.24.3 | 2.25.5 | Corrección de API/serialización, aunque la aplicación utiliza Logback. |
| Commons Lang | 3.17.0 | 3.21.0 | Corrección de recursión/consumo de recursos. |
| Commons Compress (test) | 1.24.0 | 1.28.0 | Corregir lectura de archivos corruptos usada transitivamente por Testcontainers. |

Versiones de mantenimiento verificadas en Maven Central y regresión ejecutada. Spring Boot sigue en 3.5.16/Java 21. Overrides deben revisarse con cada actualización del BOM para evitar divergencias permanentes.

Fuentes primarias: [avisos Tomcat](https://tomcat.apache.org/security-10.html), [aviso Vitest](https://github.com/vitest-dev/vitest/security/advisories/GHSA-5xrq-8626-4rwp), [API OSV](https://google.github.io/osv.dev/api/). Los JSON maven-advisories.json y npm-before.json contienen referencias y rangos de cada aviso.

## Riesgos no ocultados

- npm pasó de 19 paquetes informados (dos críticos y 17 moderados) a 16 moderados; auditoría sin dev no informa vulnerabilidades conocidas. Los moderados restantes pertenecen a tooling transitivo; la propuesta automática de downgrade a Angular CLI 16 es incompatible. No se aplicó. Actualizar por una ruta compatible y no exponer herramientas al público.
- Spring Framework 6.2.19 conserva [CVE-2026-47884](https://spring.io/security/cve-2026-47884/) y [CVE-2026-47890](https://spring.io/security/cve-2026-47890/). El proveedor indica parche 6.2.20 con soporte empresarial, o 7.0.9 OSS. No se usan XsltView ni SSE de fragmentos en este proyecto; no se ha demostrado explotación aquí. No introducir esas funciones sin resolver el aviso. Decidir soporte o cambio de stack fuera de esta fase; no se inventa una versión OSS corregida de Spring 6.
- No hay antivirus de adjuntos, backend distribuido de rate limiting, exportación WORM ni backups/KMS productivos instalados. Ver matriz y políticas.
- Logout sin red no puede eliminar una cookie HttpOnly ni revocar una sesión en el servidor. La limpieza local reduce exposición inmediata; no se presenta como revocación confirmada. La sesión absoluta y la expiración limitan vigencia, pero hace falta comunicación operativa en equipos compartidos.

## Errores detectados mientras se verificaban los cambios

El límite JSON aplicado inicialmente al ObjectMapper general impedía cargar el catálogo SAT local de 12.394.335 bytes. Las IT lo detectaron; se corrigió separando mapper HTTP del interno y se repitió la regresión. No se elevó el límite HTTP para esconder el fallo.

npm 10.9.3 falló en Arborist al resolver peers. Se resolvió el lockfile en carpeta aislada con npm 11.10.1 temporal (compatible con Node 22), sin instalación global. Se conserva lockfile reproducible y se prueban build, suite Angular y E2E. No es un fallo de la aplicación ni una vulnerabilidad declarada de npm.

Angular genera unsafe-inline como fallback para navegadores antiguos junto con hashes y strict-dynamic. La prueba verifica el bloqueo real de un script insertado en Edge, en lugar de afirmar que el texto unsafe-inline no existe. La protección debe revisarse para la matriz de navegadores soportados.

La primera prueba de ejecución CSP insertaba un script desde DevTools (page.evaluate), contexto privilegiado que puede heredar confianza de strict-dynamic. Esa simulación no representaba una inyección desde HTML no confiable. Se sustituyó por respuestas HTML de prueba: el marcador debe ejecutarse sin política y quedar bloqueado al aplicar exactamente la CSP del build. Se repitió el conjunto E2E; no se relajó la política para que pasara.

Una ejecución posterior detectó codificación implícita en la fixture HTML de CSP: el texto de control con acento no coincidía. Se fijó UTF-8 en Content-Type y meta charset y se repitió E2E. La prueba mantuvo el control positivo y la política original.
