# Backups cifrados y restauración verificable

## Política y alcance

El volumen Docker no es un respaldo. Elegir repositorio externo con cifrado/transporte, ubicación autorizada, retención e inmutabilidad; separar credencial de copia de la de borrado/retención. Nunca poner claves de repositorio en Git, URLs, imágenes o argumentos. Restic es la herramienta de referencia propuesta; proveedor/KMS y contrato siguen pendientes.

Se conserva el objetivo propuesto en fase 30: RPO 15 minutos y RTO cuatro horas, **por aprobar y verificar**. La política diaria + binlogs/copia continua sigue siendo la ruta para volúmenes grandes. El timer de ejemplo hace dump cada diez minutos como candidato para piloto pequeño: duración, fallos y retrasos pueden hacerle incumplir RPO. No activarlo ni declarar la meta lograda sin prueba de carga/restauración; si no cabe en el presupuesto, implementar archivado de binlogs/solución continua antes de abrir producción.

La copia incluye base completa y BLOB actuales, esquema/Flyway y manifiesto de integridad. Archivar aparte bundle/versiones de configuración aprobadas. Claves, credenciales y recuperación KMS requieren otro canal; no guardar la única clave junto al backup. Si aparece almacenamiento externo de adjuntos en otra fase, incorporarlo con consistencia/versiones verificadas.

## Configuración futura

Después de autorización y elección de proveedor:

- Instalar restic desde una distribución revisada; comprobar versión/avisos. Crear repositorio remoto y secreto de cifrado en /etc/vetmanager/backup/restic-password root:root 0600, custodiado fuera del servidor.
- Instalar backup.env root:root 0600; las credenciales del backend remoto vienen del gestor/identidad limitada. Verificar acceso, política append-only/inmutable y restauración con otra identidad antes de confiar en el sistema.
- Aprovisionar **filesystem temporal cifrado separado del de MySQL**, en /var/lib/vetmanager-backup, root 0700. Registrar cifrado, cuota/capacidad y espacio libre; no asumirlo por crear una carpeta. Reservar margen para dump (BLOB hex puede ampliarlo), cache y crecimiento. Elegir VET_BACKUP_MIN_FREE_MIB según medición.
- Crear /var/cache/vetmanager-restic y /var/lib/vetmanager root 0700. Instalar scripts/unidades revisados root-owned. El servicio accede a Docker como root: el sandbox no elimina ese privilegio; no permitir que usuarios no autorizados modifiquen scripts/configuración.

```bash
sudo install -m 0700 infra/production/scripts/backup.example.sh /usr/local/sbin/vetmanager-backup
sudo install -m 0644 infra/production/systemd/vetmanager-backup.service /etc/systemd/system/
sudo install -m 0644 infra/production/systemd/vetmanager-backup.timer /etc/systemd/system/
sudo systemd-analyze verify /etc/systemd/system/vetmanager-backup.service /etc/systemd/system/vetmanager-backup.timer
sudo systemctl daemon-reload
sudo systemctl start vetmanager-backup.service
sudo systemctl status vetmanager-backup.service
```

Estos comandos son planificados, **no ejecutados**. start realiza una copia real: solo después de configurar almacenamiento/credenciales y, para aceptación, una fuente sintética en staging. Revisar resultado y restaurarlo antes de enable --now vetmanager-backup.timer. list-timers/status/journalctl permiten comprobar programación; Persistent recupera un disparo perdido, no todos los backups omitidos ni el RPO.

## Cómo trabaja el script

Bloqueo flock evita solapamiento. El dump usa usuario vet_backup, transacción consistente InnoDB, UTF-8, BLOB hex y sin DROP TABLE. Se exige que mysqldump termine bien **antes** de entregar el directorio a restic; así no se considera completo un pipe truncado. El directorio contiene SQL y manifest.json con tamaño, SHA-256 y release, y se cifra en el repositorio externo. Solo exit 0 avanza backup-last-success.json.

Se utiliza SQL temporal en un filesystem cifrado/root-only para validar el dump antes de copiar; esto aumenta necesidades de disco y exige controlar restos tras SIGKILL/caída. El script limpia únicamente sus dos archivos conocidos y su directorio temporal, nunca bases/volúmenes. Un hash no reemplaza cifrado autenticado ni demuestra integridad referencial. [Restic documenta snapshots y comportamiento de backup](https://restic.readthedocs.io/en/stable/040_backup.html).

Timeout y lock fallidos deben alertar; no aceptar silencio como copia correcta. No ejecutar DDL mientras se obtiene un dump consistente. Si se añaden routines/events/triggers especiales, revisar alcance y permisos de exportación/importación. El job no copia secretos ni credenciales SQL del esquema mysql.

## Ensayo obligatorio de restauración con datos ficticios

1. Poblar staging con propietarios/mascotas/consultas/ventas sintéticos identificados y documentos conocidos; registrar conteos, relaciones, hashes y punto de referencia. No traer registros reales de la clínica.
2. Generar copia, registrar snapshot ID/manifest y resultado del job. Probar repositorio con restic check y periódicamente --read-data según capacidad; no confundir ese check con restaurar MySQL.
3. Preparar proyecto/volumen/base **nuevos y vacíos**, sin ingreso público ni workers externos. Recuperar SQL y manifiesto a filesystem cifrado/restringido o canal seguro; verificar tamaño/hash y autenticidad antes de importar. Jamás usar el nombre/volumen original como destino.
4. Restaurar esquema completo en la base nueva sin ejecutar Flyway previamente. Verificar checksums/migraciones, conteos, FKs, BLOB/PDF/XML y UTF-8, saldos/lotes/caja y acceso por permisos.
5. Revocar sesiones restauradas; mantener PAC/correo/WhatsApp apagados y reconciliar operaciones antes de habilitarlas. Probar una versión de aplicación compatible sin aplicar cambios de esquema nuevos para ocultar errores.
6. Medir tiempo y pérdida temporal efectiva, documentar resultado/errores y recuperación de clave desde custodia separada. Repetir ante cambios importantes y, como propuesta, mensualmente. No borrar origen ni volúmenes como parte del ensayo.

La evidencia de Docker de fase 31 y el AES-GCM de fase 30 son antecedentes locales; **no prueban un repositorio remoto ni una restauración Ubuntu/KMS**. Hasta completar este ensayo, el gate de producción sigue abierto.

## Retención

Propuesta previa: 35 diarios/12 mensuales y conservación de binlogs siete días cuando se implemente. Retención fina de snapshots periódicos e inmutabilidad debe aprobarse con capacidad/finalidad/legal. Evaluar forget en dry-run y confirmar qué snapshots se conservarán; no hay pruning automático habilitado en esta plantilla. La cuenta de operación de retención/borrado debe estar separada de la de copia; preservar backups sujetos a incidente/legal hold.
