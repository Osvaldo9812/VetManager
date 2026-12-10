# Actualización, reinicio y reversión

## Qué se actualiza

Separar artefacto (imagen), configuración (.env/Nginx), secretos (archivos privados) y estado (mysql_data). Reconstruir una imagen no modifica el volumen. Cambiar el nombre del proyecto o montar otro volumen conecta otra base: no es un procedimiento de actualización de datos.

Antes de comenzar, confirmar proyecto/ruta, versión actual, salud y respaldo externo con prueba de restauración. Reservar ventana sin operaciones; no ejecutar DDL mientras se atienden ventas/caja. Conservar imagen anterior y manifiesto de copia.

## Secuencia propuesta

```powershell
docker compose ps
docker compose images
# Ejecutar y verificar el respaldo externo descrito en respaldos-docker.md.
# Revisar cambios, CVEs y digests; establecer una etiqueta VET_IMAGE_TAG nueva en .env.
docker compose build --pull backend frontend proxy
docker compose stop proxy backend
docker compose --profile tools run --rm migrate
docker compose up -d --wait --wait-timeout 240 backend frontend proxy
docker compose ps
docker compose logs --tail 80 backend proxy
```

Cada comando debe terminar correctamente antes del siguiente. images registra qué artefactos están ejecutándose. build --pull obtiene las bases fijadas; cambiar a un parche nuevo exige editar/revisar digest y repetir pruebas. stop cierra ingreso/proceso backend conservando MySQL y sus datos. run migrate valida checksum y aplica nuevas migraciones, con usuario separado; no borrar ni editar migraciones ya aplicadas. up recrea solo lo necesario y espera salud. No ejecutar bootstrap otra vez si existe ADMIN.

Tras el cambio comprobar login/logout, página profunda Angular, permisos, lectura de datos y una operación sintética autorizada. Healthchecks no sustituyen aceptación funcional. No se promete cero downtime: esta topología tiene una réplica por servicio.

## Reinicio y recreación controlados

```powershell
docker compose restart mysql
docker compose up -d --wait --wait-timeout 180 mysql
docker compose restart backend frontend proxy
docker compose up -d --wait --wait-timeout 240 backend frontend proxy
```

restart conserva el contenedor/volumen, pero provoca indisponibilidad temporal. Se espera MySQL antes de reiniciar consumidores. Hikari recupera conexiones; un fallo de arranque debe diagnosticarse. No usar este procedimiento como actualización automática de MySQL mayor. Con 8.4 fijado se debe revisar compatibilidad antes de cualquier cambio, respaldar y ensayar en copia.

La verificación de laboratorio utiliza además up --force-recreate --no-deps --wait mysql: reemplaza el contenedor del proyecto, conserva su volumen y no reinicia dependencias automáticamente. No ejecutarlo a ciegas contra otra base. Se documenta como prueba, no como requisito para cada despliegue.

## Secretos y TLS

El generador no rota ni sobrescribe secretos existentes. Cambiar db_app_password en disco no ejecuta ALTER USER y puede dejar la aplicación sin conexión. Planificar rotación con cuenta administrativa, canal seguro, archivo nuevo y recreación coordinada de consumidores; no poner el valor en comandos, Git o historial. Aplicar el mismo criterio a root/migrador/backup.

Para TLS montar certificado/cadena y clave reales compatibles, ejecutar nginx -t y recrear proxy para renovar el bind del archivo. No compilar certificados dentro de imágenes ni confiar certificados de laboratorio globalmente. La rotación JWT requiere IDs de clave nuevos y ventana de clave anterior soportada por backend; preparar secretos/configuración explícitos y verificar revocación, sin regenerar todos los secretos por accidente.

## Reversión

Una imagen anterior solo es segura si sigue siendo compatible con el esquema nuevo. Flyway no deshace automáticamente datos ni esta fase crea migraciones inversas destructivas. Si no hay compatibilidad: cerrar tráfico, restaurar copia a una base/volumen nuevos, verificarla y apuntar una versión compatible mediante un procedimiento aprobado. Conservar fuente y volumen fallidos para análisis; no sobrescribirlos.

Tras recuperación, mantener trabajadores externos apagados y reconciliar pagos/CFDI/notificaciones antes de reactivarlos, para no duplicar efectos. No se ejecutan down -v ni borrados como mecanismo de rollback.
