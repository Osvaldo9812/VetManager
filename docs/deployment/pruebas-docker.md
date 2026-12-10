# Resultados verificados — Fase 31

## Resultado

Verificación del 6 de noviembre de 2026 en Windows 11/Docker Desktop, proyecto aislado **vetmanager31-c98b416f**, sin datos reales ni cambios a producción. Los cuatro servicios permanecen saludables. Aplicación de laboratorio: **https://localhost:38443**, certificado autofirmado local; no es un certificado productivo ni está instalado en el almacén de confianza.

El env de prueba está en output/docker/phase31.env; SECRETS_DIR identifica el directorio privado. El usuario inicial es VET_BOOTSTRAP_LOGIN y su contraseña está en bootstrap_password de ese directorio. No se publican valores. La instalación normal documentada utiliza otro proyecto/volumen y puerto 8443.

| Comprobación | Resultado |
|---|---|
| Construcción multi-stage | Backend, frontend y proxy construidos; MySQL 8.4.13 descargado/fijado. |
| Pruebas Java durante build | **52 unitarias**, 0 fallos, errores u omitidas. |
| Regresión de seguridad seleccionada | **8 IT**, además de las 52 unitarias repetidas en host; BUILD SUCCESS. Conserva el barrido de 222 combinaciones protegidas y reconoce readiness público. No se ejecutó de nuevo toda la suite funcional de fase 30. |
| Salud | MySQL, backend, frontend y proxy saludables; nginx -t correcto en ambos Nginx. |
| Conectividad/API | HTTPS, rutas profundas SPA, readiness DB, JWT y operación REST con cuenta de recepción explícita. |
| Persistencia | Propietario/mascota ficticios sobreviven al reinicio de los cuatro servicios. |
| Recreación | Contenedor MySQL reemplazado, mismo volumen conservado y datos disponibles. |
| Recuperación | Dump restaurado en otra base, con 21 migraciones, caracteres UTF-8 y relación mascota/propietario; fuente conservada. |
| Privilegios | Backend UID 10001, Nginx UID 101; mysqld PID 1 UID 999. Runtime SQL deniega CREATE con error **1142**. |
| Secretos | Ningún valor generado en env/historial de imágenes; contextos excluyen secretos/keys/env locales. Generador rechaza sobrescribir secretos existentes. |
| Puertos | Únicamente proxy publicado en 127.0.0.1:38443; EXPOSE 8080/3306/33060 no equivale a publicación de host. |
| Proxy de salud | 200 en sondeo normal y 429 en ráfaga concurrente de laboratorio; sondeos DB externos tienen cuota propia. |
| Repetición Flyway | Validó 21 migraciones; esquema al día, ninguna reaplicada. |
| Navegador real | Edge: build Angular productivo, login, dashboard, Usuarios y permisos y logout correctos. Captura local en output/docker/dashboard.png. |
| Recursos existentes | Los diez volúmenes previos y los servicios ajenos observados siguen presentes. No se ejecutaron borrados de bases/volúmenes. |

Diez casos del verificador Python pasaron; la prueba de navegador y las comprobaciones complementarias constan en resultados-docker.json. No contar los 222 mapeos como pruebas adicionales ni las unitarias repetidas dos veces.

Imágenes finales aproximadas (bytes de Docker): backend **164 MB**, frontend **26 MB**, proxy **26 MB**. JDK/Maven/Node/dependencias de compilación quedan en etapas de build, no en las imágenes de servicio.

## Cómo repetir en un laboratorio nuevo

Desde la raíz, elegir nombre nuevo vetmanager31-<identificador>, nuevo SECRETS_DIR y puerto libre; crear env **sin contraseñas** bajo output/docker y generar secretos protegidos. Ejecutar la instalación con --env-file apuntando a ese archivo. Después:

```powershell
python tools/docker/verify-compose.py --env-file output/docker/phase31.env
node frontend/e2e/docker-smoke.mjs output/docker/phase31.env
```

El primer comando solo admite proyecto prefijado y archivo bajo output/docker; crea fixtures, reinicia/recrea contenedores de ese proyecto, importa una copia a una base nueva y desactiva el operador sintético. No usarlo sobre el proyecto de trabajo de una clínica. El segundo solo admite HTTPS loopback, usa Edge existente y verifica frontend/API. No instala navegador ni muestra contraseñas. Requieren Python/Node locales únicamente para estas pruebas, no para servir la aplicación.

Para repetir seguridad fuera del build:

```powershell
Set-Location backend
$env:JAVA_HOME = Join-Path $env:USERPROFILE '.jdks/ms-21.0.10'
mvn.cmd '-Dmaven.repo.local=target/.m2' -Pmysql-it '-Dit.test=SecurityHardeningIT' verify
```

La ruta de JDK es la de este entorno; ajustarla a la instalación real. Maven ejecuta unitarias e IT seleccionada en Testcontainers independiente, no utiliza el volumen Compose. Artefactos Java en target/surefire-reports y target/failsafe-reports; logs Docker/laboratorio en output/docker, ignorado.

## Errores encontrados y correcciones

1. tmpfs en YAML flow sin comillas se interpretaba como varias rutas: Docker rechazaba noexec como ruta relativa. Se entrecomillaron las entradas y se reutilizó el volumen nuevo; no se borró.
2. Variables Hikari CONNECTION_TIMEOUT/VALIDATION_TIMEOUT formaban propiedades anidadas y arrancaban el pool durante binding. Se corrigieron a CONNECTIONTIMEOUT/VALIDATIONTIMEOUT; se confirmó bootstrap y servidor.
3. La fixture intentaba registrar propietarios con ADMIN técnico, que no hereda permisos de recepción. Se creó usuario ficticio RECEPTIONIST mediante RBAC, sin cambiar permisos de producción. Se desactivó después de probar.
4. Una propuesta de permisos Unix amplios fue rechazada y descartada. El generador mantiene ACL de Windows, rechaza otros SO y no hace secretos legibles globalmente. Linux requiere proveedor o ACL restrictiva compatibles con UID.
5. El primer ensayo de cuota de salud era secuencial y no excedía 2 peticiones/s: no era prueba de ráfaga. Se corrigió a doce peticiones concurrentes locales y se observó 429 junto a respuestas saludables. No se bajó la protección para aprobar la prueba.

## Límites y pendientes

El certificado es local. Backup externo/KMS, cifrado de disco/TLS DB verificado, revisión de CVEs de imágenes y controles operativos de fase 30 requieren configuración antes de producción. No se instaló proveedor externo, scheduler de copias ni monitor. La CA automática de MySQL y el aviso de Flyway sobre MySQL 8.4 no se ocultan: se probó migración real pero queda revisar compatibilidad de mantenimiento. El build Angular conserva el aviso de presupuesto de bundle inicial conocido.

Esta entrega prueba contenedores y recuperación lógica, no alta disponibilidad, pérdida total de host, todos los navegadores ni RPO/RTO productivos. No se eliminaron ni limpiaron volúmenes/bases existentes. La fase 32 no se inicia.
