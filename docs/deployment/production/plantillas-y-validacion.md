# Plantillas y verificación local

## Archivos preparados

Estas plantillas son revisables, no instaladas ni activadas. No modifican el Compose de laboratorio de fase 31 ni sus contenedores/volúmenes. Configuración local de validación va a output/production, ignorado por Git; no contiene credenciales reales.

| Archivo | Función y decisión |
|---|---|
| infra/production/compose.production.yml | Capa sobre Compose raíz: reemplaza imágenes por referencias obligatorias, elimina build, publica solo 80/443 y monta Nginx/ACME desde rutas host. !override evita conservar 8443 publicado de desarrollo. Reutiliza redes internas, usuario no root, límites y secretos selectivos. |
| infra/production/compose.acme-bootstrap.yml | Última capa temporal: HTTP-01 solo, elimina dependencias/secretos TLS/443. No inicia backend/MySQL para obtener certificado. No usar como configuración permanente de aplicación. |
| infra/production/production.env.example | Variables no secretas y referencias de imágenes vacías; config falla hasta completar release real. Los nombres/IP de ejemplo no representan infraestructura existente. |
| infra/production/nginx.production.conf.example | HTTP challenge/redirección y HTTPS con proxy/headers/cuotas de fase 31. Requiere dominio y certificados reales antes de activarse. |
| infra/production/nginx.acme-bootstrap.conf.example | HTTP inicial sin certificado ni datos; rutas temporales bajo /tmp compatibles con rootfs read-only. |
| infra/production/site.conf.example | Rutas y dominio que usarán wrappers root-owned. No poner aquí contraseñas. |
| infra/production/backup.env.example | Ubicación de repositorio externo/cache/clave protegida y umbral de espacio; no configura ni autentica proveedor por sí solo. |
| infra/production/scripts/initialize-secrets.example.sh | Generación futura solo Linux/rootful sin userns, directorio vacío, noclobber, RNG y ACL por UID. No rota contraseñas existentes ni se ejecutó durante validación. |
| infra/production/scripts/install-certificate.example.sh | Hook futuro Certbot: valida dominio/cadena/clave/vigencia, ACL 101, activa par de archivos y recrea solo proxy; intenta restaurar par previo si falla. Opción install-only para primera copia. No migra ni borra datos. Tiene downtime breve y requiere ensayo real autorizado. |
| infra/production/scripts/backup.example.sh | Bloqueo, espacio, dump completo sin DROP y manifiesto antes de restic. Solo copia exitosa avanza frescura; limpia únicamente sus archivos temporales. Requiere staging cifrado externo al disco DB y repositorio previamente aprobado. |
| infra/production/systemd/vetmanager-backup.service | Job host, credenciales desde archivo privado, límite temporal y sandbox. Su acceso Docker sigue siendo privilegiado; archivos deben ser root-owned. No se instaló/activó. |
| infra/production/systemd/vetmanager-backup.timer | Candidato cada diez minutos con jitter/persistencia; no garantiza RPO ni reemplaza binlogs si la carga exige copia continua. Requiere prueba de capacidad y aprobación. |
| tools/docker/validate-production-templates.py | Modelo Compose y sintaxis Bash/Nginx local; rechaza contextos Docker remotos, no hace up/start/migrate, no emite SSL ni modifica DNS. Requiere imágenes/fixtures locales de fase 31. |
| .gitignore | Añade output/production a salidas locales no versionables. Los secretos reales deben permanecer fuera del repositorio, no solo depender de ignore. |
| docs/deployment/production/*.md | Guías inicial, actualización/rollback, secretos/TLS, backups/restauración, monitoreo, aceptación y este inventario. |
| docs/deployment/production/validacion-local.json | Evidencia fechada de ocho comprobaciones y límites; no marca producción como desplegada. |

## Comando ejecutado localmente

```powershell
python tools/docker/validate-production-templates.py
```

Su implementación usa `docker compose config --format json` y verifica puertos, ausencia de build, jobs con misma imagen backend y flags de migración. Activa perfil tools **solo para inspeccionar el modelo**, no para ejecutar tareas. El caso de referencias faltantes debe fallar en config.

Para Bash se usa -n; para Nginx -t, dentro de contenedores efímeros cacheados, sin red, sin puertos publicados, rootfs read-only y capacidades eliminadas. Ningún servidor Nginx queda escuchando. Los PEM autofirmados existentes de fase 31 se montan únicamente como fixtures de sintaxis: no se emiten certificados ni se valida un dominio productivo. Referencias de registry con ceros se usan solo como datos de modelo y jamás se descargan/ejecutan.

## Resultado

**Ocho comprobaciones aprobadas:**

1. Fusión de producción: solo 80/443, DB/backend privados, sin build y jobs con mismo artefacto.
2. Fusión ACME inicial: solo 80, sin secretos TLS ni dependencias de aplicación.
3. Ausencia de referencias aprobadas produce error, sin fallback a imagen de desarrollo.
4–6. Sintaxis LF/Bash de los tres scripts, sin ejecutar su lógica.
7–8. Sintaxis de las dos configuraciones Nginx, compatibles con solo lectura/no root.

Durante validación se corrigió el verificador para incluir perfiles al inspeccionar jobs; también se normalizaron finales LF y rutas temporales del Nginx inicial. No se relajaron permisos ni se inició un despliegue para resolver esos errores.

No se ejecutaron instalación de paquetes, SSH, UFW, DNS, Certbot, migraciones, backups externos, restauraciones Ubuntu ni unidades systemd. `systemd-analyze verify`, prueba de ACL real, renovación y recuperación remota son verificaciones obligatorias en staging **tras autorización**. No se vuelve a presentar la restauración de Docker de fase 31 como si ya acreditara Ubuntu/almacenamiento externo.

Antes de utilizar las plantillas, revisar también [instalación](instalacion-inicial-ubuntu.md), [actualización](actualizaciones-y-rollback.md) y [aceptación](aceptacion-y-decisiones.md). Sin esos gates no hay go-live aprobado.
