# Archivos creados o modificados

## Backend

Rutas relativas a backend/src/main salvo indicación distinta.

| Archivo | Responsabilidad y decisión |
|---|---|
| backend/pom.xml | Overrides de seguridad compatibles: Tomcat/Jackson/Log4j/Lang/Compress. Mantiene Boot 3 y Java 21; coste de revisar overrides al actualizar BOM. |
| java/com/vetmanager/security/RequestRateLimiter.java | Ventana monotónica sincronizada y mapa acotado, cuotas separadas API/auth por conexión. Resiste carreras; no comparte estado entre réplicas. |
| java/com/vetmanager/security/SecurityRequestFilter.java | Filtro anterior a CORS/CSRF/JWT: cuota, no-store y auditoría técnica final. Lista cerrada de módulos, ID numérico, IP directa; evita capturar datos libres. |
| java/com/vetmanager/security/SecurityAuditStore.java | INSERT parametrizado en REQUIRES_NEW; conserva denegaciones fuera del rollback de negocio. |
| java/com/vetmanager/security/SecurityAuditController.java | Consulta de solo lectura con cursor y máximo 100 registros, protegida por AUDIT_READ en SecurityConfig. |
| java/com/vetmanager/security/SecurityConfig.java | Inserta filtro, protege endpoint nuevo y CSP API fuera de dev; conserva reglas de permisos/CSRF/CORS y Swagger dev. |
| java/com/vetmanager/security/AuthController.java | Atribuye login/refresh/logout a la identidad validada por servidor para auditoría. No cambia contratos JSON. |
| java/com/vetmanager/security/AuthService.java | Logout devuelve internamente el ID de la sesión identificada; mantiene revocación transaccional y no expone ese ID al cliente. |
| java/com/vetmanager/config/JsonSecurityConfig.java | Copia mapper para convertidores HTTP y establece límites de lectura; no restringe el catálogo fiscal interno. |
| resources/application.yml | Cuotas configurables, no confianza en forwarded headers, SQL sensible desactivado. |
| resources/application-mysql.yml | Variables opcionales Flyway separadas de runtime, con fallback para desarrollo. |
| resources/db/migration/V21__security_access_audit.sql | Nueva tabla con campos mínimos, índices y checks. No modifica migraciones históricas ni elimina información. |

## Pruebas backend

Rutas relativas a backend/src/test/java/com/vetmanager.

| Archivo | Qué comprueba |
|---|---|
| security/AccessTokensTest.java | Issuer/audience/exp/kid/firma, algoritmo no permitido, clave débil y clave anterior explícita. |
| security/RequestRateLimiterTest.java | Cuotas independientes, expiración sin sleeps, capacidad, concurrencia y normalización de LoginThrottle. |
| security/SecurityRequestFilterTest.java | Minimización, fallo de auditoría sin filtrar excepción y error inesperado sanitizado. |
| security/SecurityHardeningIT.java | Eventos persistidos 401/403/CSRF/login/logout, permisos AUDIT_READ, cursor, rate/IP, SQLi, privacidad de logs, JSON anidado y barrido de mapeos protegidos. |
| common/files/ClinicalDocumentsTest.java | Rechazo de traversal, controles, SVG, extensión inconsistente y tamaños. Las firmas no equivalen a antivirus. |
| testing/BackupRecoveryIT.java | Dump cifrado, alteración rechazada, restauración de esquema/enlaces/BLOB sintético y fuente conservada. |
| testing/BrowserE2EIT.java | Amplía de 14 a 16 cuentas aisladas para pruebas de XSS y CSP, sin cambiar privilegios del caso ASSISTANT. |

## Frontend y herramientas

| Archivo | Uso |
|---|---|
| frontend/package.json y package-lock.json | Fija Vitest/coverage-v8 4.1.12 y sus dependencias resueltas. |
| frontend/angular.json | CSP automática por hashes solo para build de producción. |
| frontend/src/app/services/auth-service.ts | Limpieza local al finalizar logout, tanto éxito como error. |
| frontend/src/app/services/auth-service.spec.ts | Caso nuevo de logout fallido 503. |
| frontend/e2e/fixtures.ts | Admite las dos cuentas adicionales de pruebas. |
| frontend/e2e/journeys.spec.ts | Casos 15/16: HTML inerte en propietario y script inline rechazado por CSP. |
| frontend/e2e/server.mjs | Headers de aislamiento para el origen de la SPA durante pruebas. No sustituye proxy productivo. |
| tools/security/scan-dependencies.py | Consulta OSV con coordenadas Maven resueltas, sin código ni secretos; guarda evidencia. |
| tools/security/scan-workspace.py | Heurística redactada de secretos en código principal, con alcance explícito y sin imprimir valores. |
| tools/testing/report.mjs | Opción --phase30 escribe el resumen en este directorio y preserva el reporte histórico de fase 29. |

## Documentos y evidencia

informe-seguridad.md explica alcance y controles; matriz-riesgos.md prioriza; vulnerabilidades-y-correcciones.md muestra tratamientos; pruebas-seguridad.md contiene ejecución/resultados; politica-auditoria.md y politica-respaldos.md son propuestas operativas; privacidad-mexico.md identifica la revisión jurídica pendiente. Este archivo explica cada cambio.

resultados.json consolida pruebas y cobertura. npm-before/after/production.json, maven-osv-before.json, maven-osv.json, maven-advisories.json y workspace-scan.json conservan consultas fechadas de seguridad. No contienen credenciales ni datos de pacientes. Los reportes HTML/JUnit completos permanecen en target/test-results/coverage y no se versionan como código.

resumen-seguridad.json agrupa los resultados, avisos residuales y límites de la entrega para lectura automatizada; no declara certificación ni modificación de producción.
