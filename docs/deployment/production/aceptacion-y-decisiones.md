# Aceptación y decisiones pendientes

## Estado de autorización

No existe autorización para conectarse/provisionar un host real. No se recibió dominio/IP/proveedor ni claves. Esta fase entrega un plan y plantillas estáticas: no instala paquetes en Windows/Ubuntu, no abre puertos, no publica imágenes, no cambia DNS, no solicita SSL ni ejecuta tareas de producción. No se inicia fase 33.

## Datos por confirmar

| ID | Decisión | Por qué condiciona ejecución |
|---|---|---|
| P32-01 | Host/proveedor/región/IP, Ubuntu y arquitectura | Compatibilidad, consola, cifrado y jurisdicción. |
| P32-02 | Dominio/DNS/CAA y contacto ACME | Emisión válida y origen CORS exacto. |
| P32-03 | Acceso staff/VPN/monitores y CIDR de administración | No dejar SSH/443 más amplios de lo aprobado; UFW no cubre por sí solo publicación Docker. |
| P32-04 | Registry/digests/firma/SBOM y release | Prohibir tags flotantes y builds públicos no aprobados. |
| P32-05 | Secret manager/ACL/UID y rotación | Linux no hereda las ACL de Windows; rootless/userns requiere otro mapeo. |
| P32-06 | Repositorio externo/KMS/retención/alertas y RPO/RTO | No basta con copiar un volumen. RPO 15 minutos/RTO cuatro horas siguen sin acreditarse. |
| P32-07 | Capacidad, ventana, responsables y rollback | Un host no proporciona alta disponibilidad ni cero downtime. |
| P32-08 | TLS DB verificado o aceptación explícita de bridge local | La plantilla no configura PKI/truststore de MySQL; jamás aplicar a DB remota sin TLS verificado. |
| P32-09 | Riesgos de fase 30 y proceso de privacidad | MFA, soporte Spring, adjuntos, auditoría externa y revisión jurídica no desaparecen por usar Docker. |

## Lista de aceptación antes de abrir servicio

- Inventario/backup de configuración y consola de recuperación, sin eliminar recursos previos.
- Llave personal, sudo y configuración SSH efectivos probados desde segunda sesión.
- Firewall del proveedor y host: MySQL/backend/frontend/daemon inaccesibles desde Internet; 443 según lista aprobada. Probar también IPv6 si se publica AAAA.
- Imágenes por digest reales verificados, arquitectura correcta, vulnerabilidades revisadas y manifiesto de release registrado.
- Secretos fuera de Git/imágenes, ACL por consumidor comprobadas desde contenedor y respaldo/custodia de claves separados.
- Dominio y cadena pública válidos; HTTP solo challenge/redirección, HTTPS obligatorio sin -k. Cookie Secure y CORS exacto; no certificados staging/autofirmados en producción.
- Flyway válido y revisión explícita de SQL no destructivo; runtime sin DDL y sin contraseña migradora. No clean/repair ni sobrescritura de tablas existentes.
- Health/readiness, rutas Angular, login/logout, RBAC y cuentas sintéticas de aceptación; nada de pacientes reales de prueba o envíos externos.
- Backup remoto cifrado y alarma de fallos/antigüedad; recuperar la clave desde custodia y restaurar una copia sintética en **otro** proyecto/volumen. Comparar integridad/tiempo y dejar evidencia.
- Renovación ACME y despliegue de certificado probados; alertas TLS verificadas externamente. Dry-run por sí solo no prueba actualización del proxy.
- Monitoreo/logs con acceso/retención aprobados y prueba de entrega al canal de guardia autorizado.
- Ensayo de rollback de imagen compatible y recuperación a volumen nuevo; fuente original conservada.

**No marcar casillas como realizadas por leer esta guía o validar YAML.** Registrar responsable, fecha, evidencia y decisión de dirección/operación. Pendientes altos bloquean el go-live salvo tratamiento/aceptación formal aplicable; no aceptar riesgos en nombre de la clínica.

## Alcance de verificación de esta fase

Validación local prevista de fusión Compose y sintaxis Nginx/Bash, sin servidores/puertos de aplicación iniciados. Los resultados concretos están en plantillas-y-validacion.md y validacion-local.json. La restauración de fase 31 y cifrado de fase 30 son evidencia de laboratorio previa, no de Ubuntu ni del proveedor externo elegido.
