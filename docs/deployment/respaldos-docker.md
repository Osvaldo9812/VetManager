# Respaldos externos y recuperación de MySQL Docker

## Alcance y decisiones

Un volumen persistente protege frente a recrear el contenedor; **no es un respaldo** frente a corrupción, pérdida del host o ransomware. La política completa, retenciones/RPO/RTO propuestos, cifrado y responsables están en docs/security/phase30/politica-respaldos.md. No se instala un servicio externo ni se afirma cumplir RPO/RTO productivos en esta fase.

MySQL dispone de vet_backup con SELECT/SHOW VIEW/TRIGGER/EVENT del esquema, sin escritura. Su secreto solo se monta en mysql. Las credenciales de root y migración nunca entran en las imágenes frontend/backend ni en .env. Un respaldo de datos contiene información sensible y hashes de credenciales: debe salir cifrado a un repositorio privado externo, con clave separada y retención/recuperación verificadas.

## Exportación lógica

Comando que produce el flujo SQL; **no ejecutarlo en una consola compartida ni guardarlo en Git**:

```powershell
docker compose exec -T mysql sh -c 'export MYSQL_PWD="$(cat /run/secrets/mysql_backup_password)"; exec mysqldump --user=vet_backup --single-transaction --no-tablespaces --hex-blob --set-gtid-purged=OFF "$MYSQL_DATABASE"'
```

exec -T evita TTY y permite canalizar bytes. La contraseña se lee dentro del contenedor y no se incluye en argumentos/imagen. single-transaction mantiene consistencia de InnoDB sin detener lecturas; evitar DDL simultáneo. no-tablespaces evita conceder PROCESS global. hex-blob conserva bytes; set-gtid-purged=OFF evita importar GTIDs a ciegas. Añadir rutinas/eventos si se incorporan al esquema, revisando privilegios de backup y restauración.

Canalizar ese flujo directamente a una herramienta externa de cifrado/respaldo aprobada. Ejemplo conceptual con restic ya instalado/configurado: `restic backup --stdin --stdin-filename vetmanager.sql`; RESTIC_REPOSITORY y credencial deben venir del gestor protegido del host. **No** se instala, configura ni prueba restic aquí. En PowerShell antiguo las tuberías de programas pueden recodificar texto/binarios: usar un wrapper que conecte streams binarios o PowerShell 7.4+ verificado. El verificador Python usa subprocess.PIPE binario para su copia sintética.

Mantener copias fuera del host, una inmutable, clave en KMS/gestor separado, manifiesto con fecha UTC, versión de aplicación, Flyway, ubicación/versión de clave e integridad. Incluir todo volumen/objeto documental si en el futuro se añade almacenamiento externo. Actualmente los adjuntos persistidos por la aplicación están en BLOB de MySQL; no inventar un volumen de archivos que el código no utiliza. Entregar alertas por copia ausente/fallida y hacer ensayos periódicos.

## Restauración

No importar sobre una base existente sin autorización y plan. Preparar un proyecto/volumen/base **nuevos**, sin puertos DB publicados; crear cuentas mediante inicialización controlada y recuperar el esquema de copia. Desactivar workers externos. Comprobar manifiesto, autenticidad/descifrado y luego importar por cliente mysql con el archivo/stream verificado.

Comparar historial Flyway, conteos de propietarios/mascotas/consultas/ventas, relaciones, saldos, documentos/hashes y caracteres UTF-8. Revocar sesiones restauradas y revisar claves; reconciliar CFDI/pagos/envíos antes de reabrir. No usar clean/repair ni regenerar credenciales para ocultar diferencias. Cambiar tráfico solo después de revisión; conservar fuente original.

## Evidencia implementada

verify-compose.py solo acepta proyectos de laboratorio vetmanager31-* con env bajo output/docker. Crea datos ficticios vía API, reinicia los cuatro servicios, recrea MySQL con el mismo volumen y extrae dump en memoria. Crea otra base vetmanager_restore_<id>, importa allí y comprueba 21 migraciones, propietario con caracteres acentuados y relación mascota/propietario. Verifica además que el usuario runtime no tiene DDL. No borra ninguna base ni volumen, ni guarda SQL de pacientes reales.

Este ensayo valida recuperación lógica en Docker, no una pérdida total del host ni almacenamiento externo/KMS. El ensayo cifrado AES-GCM y rechazo de corrupción está en BackupRecoveryIT de fase 30. Los dos ensayos se complementan; ninguno reemplaza la validación del proveedor real de respaldos.
