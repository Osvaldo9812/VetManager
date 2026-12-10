# Pruebas y ejecución de seguridad

## Resultado final verificado — 6 de noviembre de 2026

| Comprobación | Resultado |
|---|---|
| Backend completo | **118 pruebas: 50 unitarias/web y 68 de integración**, sin fallos, errores ni omitidas; BUILD SUCCESS en 6 min 1 s. |
| Angular | **62 pruebas**, 17 archivos, sin fallos; build productivo correcto. |
| Edge E2E | **16 recorridos**, 40,5 s de navegador, sin fallos, omitidos ni flaky; orquestador Maven BUILD SUCCESS. |
| Matriz de rutas | 222 combinaciones HTTP examinadas, incluyendo rutas de sesión protegidas por CSRF. |
| Recuperación | 21 migraciones, enlaces y bytes restaurados; respaldo alterado rechazado y fuente intacta. El primer ensayo registró 12 s internos; no equivale al RTO productivo. |
| Cobertura | Java 88,74 % de líneas / 66,80 % de ramas; Angular 43,22 % / 40,75 %. Sin regresión respecto de la línea base. Los objetivos de ramas Java y cobertura frontend siguen pendientes. |
| npm | Antes: 19 paquetes afectados, dos críticos. Después: 16 moderados, cero altos/críticos. Sin dev: cero avisos conocidos. |
| OSV Maven | Antes: siete paquetes con avisos. Después: un paquete (Spring WebMVC), dos avisos condicionados documentados. |
| Código/secretos | Heurística redactada: 340 archivos, cero coincidencias; no cubre entorno, nube o historial. |

Total: **196 pruebas/recorridos**, sin contar dos veces el orquestador Java de Playwright ni sus unitarias repetidas. Los 222 mapeos son aserciones dentro de una prueba, no 222 casos adicionales. El consolidado resultados.json y el control de línea base finalizaron con exit code 0.

Las ejecuciones intermedias fallidas se diagnosticaron y corrigieron: límite JSON global que afectaba al catálogo SAT, contexto privilegiado de DevTools en la prueba CSP y charset de la fixture HTML. Se repitieron las suites correspondientes. No se ocultaron fallos con retries, exclusiones ni cambios de permisos.

El build conserva el aviso previo de bundle inicial 647,31 kB frente a presupuesto de 600 kB. Flyway mantiene su aviso de versión MySQL 8.4; las migraciones se ejecutaron realmente. Ninguno de esos avisos se presenta como validación de infraestructura productiva.

## Preparación segura

Usar Java 21, Docker Linux/MySQL 8.4, Node 22 y Edge existente; no conectar producción. IsolatedDatabase fija DataSource y Flyway al contenedor y mantiene workers/envíos externos desactivados. Las fixtures son sintéticas y las cuentas efímeras. V21 solo se aplicó durante pruebas en contenedores, no sobre una clínica real.

Desde backend, configurar JAVA_HOME a la instalación local y ejecutar:

```powershell
$env:JAVA_HOME = Join-Path $env:USERPROFILE '.jdks/ms-21.0.10'
mvn.cmd '-Dmaven.repo.local=target/.m2' -Pcoverage verify
```

coverage ya ejecuta unitarias e IT. No combinar con e2e ni ejecutar Maven simultáneo sobre target. No usar clean si se quiere conservar la caché local target/.m2. Para prueba focal: `mvn.cmd '-Dmaven.repo.local=target/.m2' -Pmysql-it '-Dit.test=SecurityHardeningIT,BackupRecoveryIT' verify`.

Desde frontend:

```powershell
$env:TEMP = (Resolve-Path .angular/phase15-temp).Path
$env:TMP = $env:TEMP
npm.cmd ci
npm.cmd run test:coverage
npm.cmd run build
```

Si npm 10.9.3 vuelve a presentar su error de peers, puede usarse temporalmente `npm.cmd exec --yes --package=npm@11.10.1 -- npm ci`. No es instalación global; requiere red y Node compatible. El lockfile fija Vitest/coverage 4.1.12. No resolver avisos mediante audit fix --force.

Construido el frontend, desde backend:

```powershell
mvn.cmd '-Dmaven.repo.local=target/.m2' -Pe2e verify
```

BrowserE2EIT prepara HTTPS/cuentas/base aislados y ejecuta Edge con 16 recorridos. No iniciar Playwright apuntando a una URL productiva. El script requiere bootstrap del arnés; certificados y credenciales locales se borran al finalizar. Revisar trazas antes de compartirlas.

## Casos de seguridad añadidos

| Suite | Comprobación |
|---|---|
| AccessTokensTest | Firma/issuer/audience/caducidad/kid, algoritmo HS512 rechazado al exigir HS256, claves débiles y rotación anterior explícita. |
| RequestRateLimiterTest | Cuotas, ventana con reloj controlado, saturación acotada, 100 intentos concurrentes y equivalencia de login acentuado/case. |
| SecurityRequestFilterTest | No persistir queries/headers; no filtrar SQL ante avería de auditoría; status de error inesperado y módulo sanitizado. |
| ClinicalDocumentsTest | Traversal, CRLF, SVG y firmas/extensiones inconsistentes; límites de bytes. |
| SecurityHardeningIT | Persistencia de eventos, actor validado, IP no falsificable por XFF, 401/403/CSRF/logout, permisos/cursor, 429, SQLi, JSON profundo y logs sin identificadores duplicados. |
| Matriz HTTP dentro de SecurityHardeningIT | 222 combinaciones método/ruta: se rechazan peticiones sin autenticación o, para login/refresh/logout, sin CSRF. No equivale a probar cada combinación de rol y registro; esas pruebas siguen en AuthenticationIT y suites por módulo. |
| BackupRecoveryIT | Dump completo de esquema de prueba, AES-GCM, corrupción rechazada, restauración a otra base, enlaces, BLOB sintético y FK. |
| AuthService Angular | Logout 503 limpia memoria sin afirmar revocación remota. |
| E2E 15 | Nombre de propietario con markup malicioso queda como texto; no crea img con onerror ni ejecuta marcador. |
| E2E 16 | Build productivo conserva meta CSP, header DENY y bloquea script inline en HTML no confiable, con control positivo sin CSP. |

Se conserva la regresión previa de credenciales erróneas/inactivo, JWT vencido, replay de refresh, revocación y RBAC vivo, acceso a otro expediente/adjunto, stock/caja/facturación y sucursales. No se usan ni envían comunicaciones reales.

## Escaneos reproducibles

Desde backend generar las dependencias (no ejecutar simultáneamente con otro Maven):

```powershell
mvn.cmd '-Dmaven.repo.local=target/.m2' dependency:list '-DoutputFile=target/phase30-dependencies.txt'
```

Desde la raíz:

```powershell
python tools/security/scan-dependencies.py
python tools/security/scan-workspace.py
node tools/testing/report.mjs --phase30 --check-coverage
```

OSV envía solo nombres/versiones públicos a api.osv.dev. El resumen requiere que primero se ejecuten las suites: lee artefactos existentes, no los actualiza por sí mismo. `--phase30` preserva los resultados históricos de fase 29. La línea base evita retrocesos; no certifica los objetivos superiores ni seguridad total.

Desde frontend usar `npm.cmd audit --json` y `npm.cmd audit --omit=dev --json`. Exit code 1 de audit significa que hay avisos, no necesariamente fallo del comando; conservar JSON y clasificarlos. No sumar paquetes transitivos afectados como si fueran CVEs independientes.

## Artefactos

JUnit Java: backend/target/surefire-reports y failsafe-reports. JaCoCo: backend/target/site/jacoco/index.html. Angular: frontend/test-results/unit/junit.xml y frontend/coverage/vetmanager-frontend/index.html. Navegador: frontend/test-results/e2e/html/index.html y artifacts para fallos. Resumen: resultados.json. Escaneos antes/después y alcance están en los JSON de este directorio.

## Límites

No se hizo pentest de infraestructura, escaneo de puertos externos, prueba de carga/ransomware, validación completa ARCO, recuperación KMS o ensayo con base productiva. Edge no es toda la matriz de navegadores. Cobertura de líneas no demuestra seguridad: importan los rechazos, efectos persistidos, fronteras de confianza y condiciones de explotación. Consultar matriz-riesgos.md antes de decidir exposición pública.
