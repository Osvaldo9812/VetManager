# Política de respaldos y recuperación

## Objetivo y límites

Evitar pérdida de expedientes, trazabilidad, inventario, ventas y documentos. Esta es una propuesta operativa que requiere alojamiento y responsables definidos; no existe un servicio productivo de backups instalado por esta fase.

Objetivos iniciales a aprobar: RPO de 15 minutos (pérdida máxima tolerada) y RTO de cuatro horas (tiempo hasta recuperar servicio). Requieren binlogs/copia continua y un ensayo con el volumen real; el ensayo pequeño no acredita esos tiempos. Documentar quién declara una contingencia y quién puede recuperar claves.

## Alcance, frecuencia y retención propuesta

| Conjunto | Tratamiento propuesto |
|---|---|
| MySQL completo | Respaldo consistente diario, binlogs archivados al menos cada 15 minutos, copia después de migraciones importantes. |
| Adjuntos, fotos, XML/PDF | Incluir BLOB de base y todo volumen/objeto externo asociado, conservando versiones y hashes. Una copia de DB sola puede ser insuficiente si cambia el almacenamiento. |
| Aplicación y esquema | Artefactos, versión de aplicación, migraciones Flyway y manifiesto de catálogo SAT; no almacenar secretos junto al dump. |
| Claves y configuración | Versionadas en gestor/KMS aparte, con recuperación probada y doble autorización; nunca en el mismo directorio o cuenta del respaldo. |
| Retención | Propuesta: 35 diarios, 12 mensuales y binlogs siete días; ajustar a capacidad y obligaciones aprobadas. No confundir retención de copias con conservación legal de registros. |

Mantener tres copias, medios/servicios separados, una fuera del sitio y otra inmutable. Separar cuenta de copia de la de restauración/borrado. Cifrado autenticado AES-256-GCM o mecanismo equivalente verificado del proveedor, claves en KMS y TLS en tránsito. Verificar autenticidad antes de usar datos; una suma SHA sin protección no sustituye cifrado autenticado. Alarmar falta de respaldo, antigüedad, tamaño anómalo y error de descifrado. No enviar dumps ni claves por correo o al repositorio.

## Procedimiento de copia

MySQL debe usar InnoDB, ventana sin DDL o snapshot coordinado. mysqldump --single-transaction no garantiza consistencia frente a cambios de esquema simultáneos. Incluir triggers/routines/events cuando existan, privilegios mínimos de copia y --hex-blob. Evitar contraseña en argumentos; obtenerla del gestor o archivo protegido temporal. Cifrar durante la transferencia a almacenamiento privado, registrar versión de clave, timestamp, GTID/binlog, hash del objeto cifrado, inventario de archivos y versión de aplicación.

Los procesos que manejen SQL temporal necesitan disco cifrado, permisos restrictivos y limpieza controlada; se prefiere un pipeline que no escriba plaintext persistente. Un backup con hashes de contraseñas y huellas de sesión sigue siendo confidencial. Ensayar que una cuenta de aplicación comprometida no pueda borrar todas las copias.

## Runbook de restauración

1. Abrir incidente, identificar punto objetivo y comprobar que la copia no contiene el estado comprometido. Autorizar recuperación con segundo responsable.
2. Preparar red y base **nuevas y aisladas**. Mantener notificaciones y workers fiscales externos apagados. Nunca importar directamente sobre una base existente sin un plan explícito.
3. Verificar manifiesto/autenticidad, recuperar clave por canal separado y descifrar. Restaurar esquema/datos/objetos y aplicar binlogs hasta el punto aprobado.
4. Comprobar historial Flyway, claves foráneas, conteos, saldos, lotes, documentos/hashes y lectura de expedientes. No aplicar migraciones nuevas para esconder inconsistencias del respaldo.
5. Revocar sesiones restauradas antes de abrir el servicio y revisar rotación de claves si hubo compromiso. Reconciliar timbrados, pagos y envíos externos: no repetirlos automáticamente desde una cola antigua.
6. Ejecutar pruebas de login/permisos y una operación sintética controlada; registrar duración, pérdida estimada y excepciones. Autorizar cambio de tráfico y conservar la fuente intacta hasta cerrar incidente.

## Prueba implementada y revisiones pendientes

BackupRecoveryIT levanta MySQL 8.4 desechable, aplica las 21 migraciones, crea identidad/enlaces reales y una fixture binaria sintética. Genera dump, lo cifra AES-GCM con clave e IV efímeros, rechaza una alteración y restaura en recovery_restored sin borrar recovery_source. Verifica enlace usuario/rol, bytes, historial y una FK que rechaza huérfanos. Las claves permanecen en memoria; esto es un ensayo, no un formato de backup utilizable después de terminar la JVM.

No copia datos productivos ni demuestra recuperación desde un proveedor/KMS, ransomware, binlogs, grandes volúmenes o caída total de infraestructura. Ensayo mensual en sandbox y ensayo trimestral de pérdida completa son propuestas; guardar evidencia y corregir desviaciones. Definir retención final, coste, ubicación, KMS, responsables, alarmas y pruebas representativas antes del despliegue.
