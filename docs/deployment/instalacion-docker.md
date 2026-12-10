# Fase 31 — Instalación con Docker Compose en Windows 11

## Qué se entrega y por qué

Cuatro servicios permanentes: frontend Angular compilado, backend Spring Boot, MySQL 8.4 LTS y proxy Nginx HTTPS. frontend también usa Nginx, exclusivamente para estáticos; proxy decide si una petición va a Angular o /api/v1 al backend. Las tareas migrate y bootstrap son efímeras, del perfil tools, y no forman parte del arranque normal.

Solo proxy publica un puerto, por defecto 127.0.0.1:8443. MySQL y backend no publican puertos. Redes web/data son internas; proxy además tiene edge. Cambiar el bind a 0.0.0.0 supone exposición de red y requiere certificados, firewall y revisión de riesgos de fase 30. No se certifica preparación productiva.

Bases fijadas por digest: Node 22, Maven 3.9/JDK 21, JRE Temurin 21, Nginx unprivileged y MySQL **8.4.13**. Un digest identifica contenido inmutable; --pull no actualiza por sí solo a otro parche. Ver archivos-modificados.md y actualización.

## Requisitos

Docker Desktop con contenedores Linux y Compose v2; PowerShell 7 para el generador de secretos. No se instala software del sistema automáticamente. Docker construye Angular/Java dentro de imágenes; no exige Node/Maven instalados en el host para construir. Python 3 solo se utiliza en la verificación opcional de laboratorio. Reservar memoria suficiente: backend/MySQL tienen límite de 1 GiB cada uno, frontend/proxy 128 MiB cada uno, además del coste de compilación.

Desde la raíz del proyecto:

```powershell
docker version
docker compose version
$PSVersionTable.PSVersion
Copy-Item -LiteralPath .env.example -Destination .env
./tools/docker/Initialize-Secrets.ps1 -Directory .secrets/local -LocalTls
docker compose config --quiet
docker compose build backend frontend proxy
docker compose up -d --wait --wait-timeout 180 mysql
docker compose --profile tools run --rm migrate
docker compose --profile tools run --rm bootstrap
docker compose up -d --wait --wait-timeout 240 backend frontend proxy
docker compose ps
```

Ejecutar cada paso solo si el anterior terminó con exit code 0. No copiar .env encima de uno existente sin revisarlo. Editar COMPOSE_PROJECT_NAME antes de iniciar para aislar recursos. El procedimiento inicial supone un volumen nuevo de este proyecto; no importar un directorio de otra aplicación.

| Comando/elemento | Explicación |
|---|---|
| version | Comprueba cliente, servidor y Compose; no modifica datos. |
| Copy-Item | Crea configuración local sin contraseñas a partir de la plantilla. |
| Initialize-Secrets | Crea seis secretos aleatorios y, con -LocalTls, certificado localhost de 30 días y clave. No imprime valores, no sobrescribe archivos ni instala certificados. ACL limita el directorio al usuario/SYSTEM en Windows. |
| config --quiet | Valida YAML/interpolación sin volcar configuración; no arranca servicios. |
| build | Ejecuta etapas de compilación y pruebas unitarias Java; las imágenes finales solo conservan artefactos runtime. Cachés BuildKit de dependencias no contienen secretos de ejecución. |
| up -d --wait | Crea/arranca en segundo plano y espera healthchecks; wait-timeout acota la espera. No elimina volúmenes. |
| run --rm migrate | Usa imagen backend y credencial migradora solo en esa tarea. Valida/aplica Flyway, sin clean/baseline ni servidor web. --rm elimina únicamente el contenedor efímero, no MySQL ni su volumen. |
| run --rm bootstrap | Usa el mecanismo existente auth-bootstrap, crea el primer ADMIN y termina después de ApplicationReadyEvent. Falla si ya hay ADMIN activo; no se repite al actualizar. |
| ps | Muestra estado/salud y puertos sin mostrar contraseñas. |

No ejecutar up con --profile tools como arranque habitual: activaría tareas administrativas. El orden explícito evita que runtime reciba credenciales DDL; si se omite migración, Hibernate validate falla en vez de fabricar tablas.

## Acceso y perfiles

Abrir https://localhost:8443. El certificado -LocalTls es autofirmado y solo para laboratorio; el navegador advertirá falta de confianza. En producción montar certificado/cadena y clave reales en los archivos previstos, sin introducirlos en imágenes. No se desactiva Secure ni CSRF.

Usuario inicial: VET_BOOTSTRAP_LOGIN de .env; contraseña inicial en .secrets/local/bootstrap_password. Consultarla localmente con las medidas de la clínica; nunca pegarla en logs/Git. ADMIN administra identidades y no hereda todos los permisos de recepción. Crear cuentas personales y asignar roles de negocio explícitos desde Usuarios y permisos. No conceder permisos extra para evitar un 403 esperado.

## Salud, persistencia y seguridad

- /api/v1/health comprueba proceso HTTP; /api/v1/health/readiness exige SELECT 1 con el usuario runtime y devuelve UP o 503/DOWN sin detalles. La segunda alimenta healthcheck Java, sin instalar curl en el JRE.
- MySQL comprueba SELECT 1 con usuario no root. Inicialización de cuentas solo ocurre con directorio vacío. mysql_data es volumen nombrado por proyecto; cambiar COMPOSE_PROJECT_NAME crea otro conjunto, no migra datos.
- restart: unless-stopped reinicia procesos que salen o cuando vuelve Docker, salvo parada explícita. Un contenedor unhealthy no se reinicia automáticamente por esa política. depends_on/service_healthy ordena el inicio, no garantiza recuperación continua de dependencias.
- Backend UID 10001 y Nginx UID 101, rootfs de solo lectura, tmpfs restringido, sin capabilities y no-new-privileges. MySQL necesita privilegios de inicialización/propiedad del volumen; su mysqld acaba ejecutándose como usuario mysql. No se afirma que el daemon Docker sea rootless.
- Compose entrega secretos como archivos montados por servicio. No equivalen a un almacén cifrado empresarial; administradores del host/daemon pueden acceder. El generador está validado para Windows 11/Docker Desktop. En Linux usar un proveedor o ACL de UID restrictivas compatibles con procesos no root; no hacer secretos legibles globalmente.
- TLS externo termina en proxy. MySQL está aislado en red privada; su CA automática y JDBC por defecto no constituyen verificación de identidad end-to-end. Para producción configurar TLS DB verificado y gestión de certificados, cifrado de disco y backups externos.
- Los canales fiscales/SMTP y workers externos quedan desactivados. La red data no tiene salida a Internet; habilitar una integración requiere un diseño de egreso explícito.

## Diagnóstico y parada sin pérdida

```powershell
docker compose logs --tail 80 backend proxy
docker compose exec -T proxy nginx -t
docker compose exec -T frontend nginx -t
docker compose restart backend frontend proxy
docker compose stop proxy frontend backend mysql
```

logs consulta salidas (revisarlas antes de compartir). nginx -t valida sintaxis y acceso a certificados. restart reinicia procesos del proyecto; stop los detiene conservando contenedores/volumen. up -d --wait los recupera. No ejecutar down -v, volume rm/prune ni system prune con volúmenes; esta fase no los utiliza.

Si falta un secreto o TLS, proporcionar el archivo correcto antes del arranque; no hay contraseña de fallback. Si se cambia un archivo de contraseña, MySQL existente no cambia su usuario automáticamente: ver actualización. Si hay error de migración no ejecutar repair/clean automáticamente. Un error Hikari "pool sealed" puede indicar un nombre de variable mal formado: connection-timeout se expresa aquí como CONNECTIONTIMEOUT, no CONNECTION_TIMEOUT.

Fuentes: [secretos Compose](https://docs.docker.com/compose/how-tos/use-secrets/), [orden de inicio](https://docs.docker.com/compose/how-tos/startup-order/), [MySQL oficial](https://hub.docker.com/_/mysql), [Nginx unprivileged](https://github.com/nginx/docker-nginx-unprivileged). Las decisiones operativas pendientes siguen en docs/security/phase30.

El origen debe coincidir exactamente en esquema/host/puerto y sin slash final. Un 403 puede indicar CORS/CSRF incorrecto o un rol sin permiso: revisar el código de respuesta y no abrir endpoints para evitarlo.
