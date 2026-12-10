# Guía de ejecución — Windows 11

## Requisitos y comandos

Usar Java 21, Maven, Node 22 compatible con Angular instalado, Docker Desktop funcionando con contenedores Linux y Microsoft Edge existente. No se instala software del sistema ni navegadores automáticamente. `npm ci` instala únicamente dependencias locales del proyecto. Primera ejecución requiere acceso a Maven/npm y a la imagen MySQL; las siguientes reutilizan sus cachés.

Desde la raíz del repositorio, PowerShell:

```powershell
$env:JAVA_HOME = Join-Path $env:USERPROFILE '.jdks/ms-21.0.10'
& "$env:JAVA_HOME/bin/java.exe" -version
mvn.cmd -version
node --version
npm.cmd --version
docker version
Test-Path 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
```

Ajustar JAVA_HOME a la instalación local real; no modifica variables permanentes. Si Edge está en otra ubicación, comprobar instalación/canal antes de ejecutar. No se usa `playwright install`.

### Angular: instalación, pruebas y build

```powershell
Set-Location frontend
npm.cmd ci
New-Item -ItemType Directory -Force .angular/phase15-temp | Out-Null
$env:TEMP = (Resolve-Path .angular/phase15-temp).Path
$env:TMP = $env:TEMP
npm.cmd run test:coverage
# Comprobar $LASTEXITCODE inmediatamente: debe ser 0.
npm.cmd run build
Set-Location ..
```

TEMP/TMP quedan limitadas a esta sesión PowerShell; se usa una carpeta local para evitar restricciones de escritura del entorno. `npm test` ejecuta la suite sin cobertura. Los servicios HTTP de Vitest usan respuestas simuladas; las E2E sí se conectan al backend real temporal.

### Backend y cobertura

```powershell
Set-Location backend
mvn.cmd '-Dmaven.repo.local=target/.m2' -Pcoverage verify
# Debe terminar BUILD SUCCESS y exit code 0.
Set-Location ..
```

El perfil coverage ya incluye integración MySQL: no necesita mysql-it. `mvn test` ejecuta las unitarias; `mvn -Pmysql-it verify` ejecuta unitarias e integración sin cobertura. No usar `clean` con esta caché local dentro de target salvo que se quiera descargar dependencias otra vez. No combinar con e2e ni ejecutar procesos Maven simultáneos sobre target.

### E2E real y aislado

Construir primero el frontend. Después:

```powershell
Set-Location backend
mvn.cmd '-Dmaven.repo.local=target/.m2' -Pe2e verify
Set-Location ..
```

BrowserE2EIT levanta MySQL temporal, aplica Flyway, inicia Spring en un puerto aleatorio, crea 14 cuentas sintéticas y genera HTTPS local. Lanza Playwright y cierra sus recursos. `npm run test:e2e` aislado falla deliberadamente si no recibe el bootstrap creado por el arnés Java. No se acepta una URL arbitraria de producción. No usar credenciales reales.

### Resumen y control de regresión

Después de ejecutar todas las suites:

```powershell
node tools/testing/report.mjs --check-coverage
Set-Location frontend
npm.cmd run test:e2e:report
```

El script genera docs/testing/resultados.json y sale con error si detecta fallos, E2E omitidas/inestables cobertura inferior a la línea base o reducción del número mínimo de pruebas. Lee los últimos artefactos existentes: no ejecuta pruebas ni garantiza que correspondan al mismo commit. Por ello ejecutar las suites consecutivamente en un workspace limpio o archivar sus artefactos juntos en CI; no reutilizar resultados históricos como validación de cambios nuevos.

## Dónde ver la evidencia

| Artefacto | Ubicación |
|---|---|
| Backend unitarias | backend/target/surefire-reports/TEST-*.xml |
| Backend integración/E2E orquestador | backend/target/failsafe-reports/TEST-*.xml |
| Cobertura Java HTML/XML | backend/target/site/jacoco/index.html y jacoco.xml |
| Angular JUnit | frontend/test-results/unit/junit.xml |
| Cobertura Angular HTML/LCOV/JSON | frontend/coverage/vetmanager-frontend/ |
| E2E HTML/JUnit/JSON | frontend/test-results/e2e/html/index.html, junit.xml, results.json |
| Fallos E2E: screenshot y trace | frontend/test-results/e2e/artifacts/ |
| Salida del navegador | backend/target/e2e-playwright.log |
| Resumen versionable | docs/testing/resultados.json |

Los reportes detallados quedan fuera de Git mediante target, coverage y test-results; son artefactos de ejecución, no código fuente. Las trazas de fallos requieren revisión antes de compartir. Para inspeccionar una traza: `npx playwright show-trace <ruta-al-trace.zip>` desde frontend.

## Errores frecuentes y solución

- Docker no disponible: iniciar Docker Desktop y comprobar `docker version`; no reemplazar MySQL por producción ni omitir IT.
- Edge no encontrado: comprobar el canal instalado; no descargar un navegador sin autorización.
- Certificado local: el arnés confía únicamente en su HTTPS de loopback durante E2E. No desactivar Secure en la aplicación ni cambiar TLS de producción.
- 403 inesperado: revisar permisos sembrados; RECEPTIONIST tiene SALE_READ, ASSISTANT no. No debilitar el endpoint para hacer pasar la prueba.
- Selector ambiguo: acotar el formulario por grupo accesible; evitar `.first()` para acciones sobre dos formularios distintos.
- Flyway avisa que MySQL 8.4 es más reciente que su versión probada: las migraciones se verifican realmente; queda pendiente revisar actualización compatible de Flyway/Spring Boot. No ocultar el aviso ni atribuirle éxito de compatibilidad futura.
- ERROR SQL en un caso negativo: un duplicado o una FK inválida puede producir un log esperado; comprobar las aserciones y el resultado JUnit, no contar líneas ERROR como pruebas fallidas.
- JUnit viejo en target: revisar fecha y comando ejecutado. El resumen no sustituye un BUILD SUCCESS actual.

## Archivos de esta fase, explicados

| Archivo | Funcionamiento y motivo |
|---|---|
| backend/pom.xml | Perfiles separados coverage/e2e, instrumentación JaCoCo y reportes combinados; mysql-it excluye el orquestador de navegador. Evita arrancar E2E accidentalmente. |
| backend/src/test/java/com/vetmanager/testing/IsolatedDatabase.java | Centraliza el aislamiento de DataSource/Flyway y bloquea workers/envíos externos. |
| backend/src/test/java/com/vetmanager/testing/BrowserE2EIT.java | Orquesta contenedor, cuentas, certificado, servidor y Playwright; propaga fallo del proceso al build. |
| backend/src/test/java/com/vetmanager/owners/OwnerServiceTest.java | Mockito verifica que filtros de fechas inválidos se rechazan sin tocar repositorio ni JDBC. |
| backend/src/test/java/com/vetmanager/sales/SalesIT.java | Añade rollback tras retirar el primer producto; conserva todos los casos previos. También usa el aislamiento común. |
| backend/src/test/java/com/vetmanager/security/AuthenticationIT.java | Aplica aislamiento común y cierre del contexto al terminar; mantiene escenarios JWT, RBAC y clínicos existentes. |
| backend/src/test/java/com/vetmanager/users/persistence/IdentityPersistenceIT.java | Misma protección para JPA, roles, permisos y claves foráneas. |
| backend/src/test/java/com/vetmanager/billing/BillingIT.java | Misma protección; proveedor fiscal de pruebas y sin worker automático. |
| backend/src/test/java/com/vetmanager/hospitalization/HospitalizationIT.java | Misma protección para ocupación y seguimiento. |
| backend/src/test/java/com/vetmanager/inventory/InventoryIT.java | Misma protección para stock, lotes, ledger y concurrencia. |
| backend/src/test/java/com/vetmanager/laboratory/LaboratoryIT.java | Misma protección para resultados y adjuntos. |
| backend/src/test/java/com/vetmanager/notifications/NotificationIT.java | Aislamiento con adaptador email falso permitido explícitamente, SMTP vacío. |
| backend/src/test/java/com/vetmanager/purchases/PurchaseIT.java | Misma protección para recepción y devoluciones. |
| backend/src/test/java/com/vetmanager/surgery/SurgeryIT.java | Misma protección para cirugía y consentimiento. |
| frontend/package.json y package-lock.json | Dependencias Playwright/V8 fijadas y scripts coverage/E2E/reporte reproducibles. |
| frontend/angular.json | Reportes JUnit y cobertura de todo app; no excluye módulos sin pruebas. |
| frontend/playwright.config.ts | Edge headless, un worker, sin retries, HTTPS local, reportes y evidencia de fallo. |
| frontend/e2e/server.mjs | Sirve el build Angular con fallback SPA y proxy loopback al Spring aislado. No se usa como servidor productivo. |
| frontend/e2e/fixtures.ts | Cuentas separadas, datos únicos, preparación por API real y clientes independientes del navegador. |
| frontend/e2e/journeys.spec.ts | Catorce recorridos numerados trazables a la matriz. Esperas por respuesta/estado; sin sleeps fijos. |
| frontend/src/app/services/clinical-api.spec.ts | Cinco casos HTTP de filtros, foto multipart, precisión/idempotencia de recepción y rechazo sin reintentar DELETE. |
| frontend/.gitignore y backend/.gitignore | Identifican artefactos y credenciales efímeras como salidas locales no versionables. |
| tools/testing/report.mjs | Consolida JUnit, Playwright y cobertura; no cuenta dos veces BrowserE2EIT. |
| docs/testing/coverage-baseline.json | Suelo medido contra regresiones, distinto del objetivo de cobertura. |
| docs/testing/estrategia-testing.md | Niveles, decisiones, ventajas, límites y objetivos. |
| docs/testing/matriz-cobertura-funcional.md | Mapea cada riesgo solicitado a sus pruebas. |
| docs/testing/resultados-fase-29.md y resultados.json | Resultado verificado, fallos y correcciones, métricas y brechas. |
| docs/testing/guia-ejecucion.md | Este procedimiento y explicación archivo por archivo. |

No se modifican módulos funcionales de producción ni migraciones en esta fase. Ventaja: regresión comprobable con aislamiento; coste: Docker/Edge y varios minutos de ejecución frente a mocks rápidos. Revisar CI y compatibilidad Flyway en un cambio controlado posterior.
