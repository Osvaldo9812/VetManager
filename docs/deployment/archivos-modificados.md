# Arquitectura y explicación de archivos — Fase 31

```mermaid
flowchart LR
    U[Personal / navegador] -->|HTTPS 8443| P[proxy Nginx UID 101]
    P -->|red web interna / estáticos| F[frontend Angular + Nginx UID 101]
    P -->|red web interna / api/v1| B[backend Java 21 UID 10001]
    B -->|red data interna / DML| D[(MySQL 8.4 + mysql_data)]
    M[migrate efímero] -->|DDL con secreto separado| D
    A[bootstrap efímero] -->|Primer ADMIN, sin DDL| D
```

Solo proxy publica un puerto de host. Los puertos EXPOSE de las imágenes son metadatos, no publicación. frontend y proxy son dos Nginx con responsabilidades separadas; no hay servidor Angular de desarrollo. El volumen contiene el estado, las imágenes contienen artefactos y los secretos se montan durante ejecución.

## Docker y configuración

| Archivo | Contenido y motivo |
|---|---|
| frontend/Dockerfile | Etapa Node 22 con npm ci y ng build production; etapa final Nginx unprivileged. Node, fuentes y node_modules no llegan al runtime. Digest fija bases verificadas. |
| frontend/docker/nginx.conf | Estáticos, fallback SPA para rutas profundas, healthz, index no-store y caché immutable solo para assets versionados. Temporales y PID bajo /tmp. |
| backend/Dockerfile | Maven/JDK 21 compila, ejecuta unitarias y empaqueta. Runtime JRE 21 no root, límites JVM, entrypoint y healthcheck sin curl. Caché Maven solo de dependencias de build. |
| backend/docker/entrypoint.sh | Lista cerrada server/migrate/bootstrap; exec hace que Java reciba señales para apagado controlado. No lee/expone contraseñas en argumentos. |
| backend/docker/Healthcheck.java | Cliente HTTP Java con timeout y heap pequeño, exige readiness 200/UP; no descarga dependencias ni muestra errores sensibles. |
| infra/nginx/Dockerfile | Imagen proxy sin secretos incorporados, UID 101 y healthcheck HTTPS local. |
| infra/nginx/nginx.conf | TLS 1.2/1.3 con secretos, proxy API/SPA, límites por IP/conexiones/cuerpo/tiempo, cuotas de salud, headers de seguridad y logs sin URI/query/cookies. Resolver Docker reconsulta DNS después de recreaciones. |
| infra/mysql/init-users.sh | Solo en volumen vacío. Valida identificadores y secretos generados, crea vet_app DML, vet_migrator para esquema y vet_backup de lectura. Usa socket y secreto root, no password en argumentos. Funciona ejecutado o sourced por entrypoint oficial. |
| docker-compose.yml | Cuatro servicios normales y dos tareas en perfil tools. Health/dependencias, redes edge/web/data, volumen por proyecto, secretos selectivos, memoria, tmpfs, capacidades, rotación de logs y reinicio. No enlaza volúmenes externos. |
| .env.example | Variables no secretas: proyecto, etiqueta, ubicación de secretos, bind/puerto/origen, base y login inicial. No contiene contraseñas ni claves. |
| .dockerignore y copias backend/frontend/infra/nginx | Reducen contexto y excluyen secretos, env locales, claves, caches, fuentes generadas, pruebas/artifacts e historial. El código de tests necesario para Maven sí se compila desde src/test. |
| .gitignore | Evita versionar .env, .secrets, backups y output/docker. Permite .env.example. |
| .gitattributes | Mantiene scripts/configuración con LF para que Linux no reciba finales CRLF incompatibles. |

## Cambios Java de operación

Rutas bajo backend/src/main/java/com/vetmanager:

| Archivo | Función y límite |
|---|---|
| config/ContainerMigration.java | Main alternativo ejecutado con PropertiesLauncher; carga solo Flyway y secreto migrador. Valida/aplica sin clean/baseline ni contexto web. No modifica migraciones existentes. |
| config/ContainerTaskLifecycle.java | Solo perfil container-task: termina bootstrap después de que sus runners finalizan; un fallo previo no se presenta como éxito. No participa en el servidor normal. |
| common/web/ReadinessController.java | Comprueba conexión MySQL con SELECT 1; 200/UP o 503/DOWN, sin filtrar razón/credenciales. Liveness HTTP existente se conserva. |
| security/SecurityConfig.java | Permite únicamente GET de disponibilidad, además del health existente. No abre endpoints clínicos ni modifica roles. |
| security/SecurityRequestFilter.java | Excluye sondeos de disponibilidad de auditoría/cuotas de negocio para no generar eventos periódicos; proxy limita sondeos externos. |

## Pruebas y utilidades

| Archivo | Uso |
|---|---|
| backend/src/test/java/com/vetmanager/common/web/ReadinessControllerTest.java | Dos pruebas: consulta exitosa y fallo sanitizado/no-store. |
| backend/src/test/java/com/vetmanager/security/SecurityHardeningIT.java | Reconoce readiness como público sin datos; conserva el barrido de rutas de negocio y pruebas de seguridad. |
| tools/docker/Initialize-Secrets.ps1 | Windows 11/PowerShell 7: genera aleatoriedad y TLS localhost opcional en memoria, aplica ACL, nunca imprime ni sobrescribe valores. No instala certificados/software. Rechaza otros SO; Linux requiere proveedor/ACL restrictiva adecuados al UID, sin permisos globales. |
| tools/docker/verify-compose.py | Solo proyecto vetmanager31-* y env bajo output/docker; REST real, roles explícitos, secretos ausentes en metadata, reinicios/recreación, copia/restauración separada y DDL denegado. Deja fuentes y volumen intactos y desactiva su operador ficticio. Requiere Python 3 y Docker CLI. |
| frontend/e2e/docker-smoke.mjs | Edge headless existente contra laboratorio HTTPS loopback: login, dashboard, Usuarios y permisos, logout. No instala navegador, no usa URL productiva ni captura valores de secretos. |
| docs/deployment/instalacion-docker.md | Instalación y explicación de comandos, decisiones y seguridad. |
| docs/deployment/actualizacion-docker.md | Actualización/migraciones, reinicio, rotación y reversión conservando datos. |
| docs/deployment/respaldos-docker.md | Política externa, exportación y recuperación; separa ensayo local de servicio productivo. |
| docs/deployment/pruebas-docker.md | Resultados, errores encontrados/corregidos y límites de la verificación. |
| docs/deployment/resultados-docker.json | Resumen portable de casos, artefactos, volumen y datos ficticios verificados. |

output/docker contiene logs de ejecución, env de laboratorio sin contraseñas y captura de navegador; está ignorado. .secrets conserva los valores privados del entorno: no compartir esa carpeta ni incorporarla a imágenes. Los archivos de esta guía son documentación, no una conexión automática a producción.
