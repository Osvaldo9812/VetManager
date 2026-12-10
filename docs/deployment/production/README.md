# Fase 32 — Estrategia de producción Ubuntu

**Estado: diseño y plantillas para revisión. No se conectó ningún servidor, no se modificó DNS/firewall ni se emitieron certificados o ejecutaron migraciones reales.** Las pruebas locales de sintaxis no equivalen a desplegar ni a certificar producción. La fase 33 no se inicia.

## Documentos

1. [Instalación inicial](instalacion-inicial-ubuntu.md): servidor, usuarios, SSH, Docker, DNS, TLS, aplicación y migraciones.
2. [Actualizaciones y rollback](actualizaciones-y-rollback.md): release inmutable, ventana, cambios compatibles y recuperación sin sobrescribir origen.
3. [Secretos, DNS y HTTPS](secretos-dns-https.md): permisos Linux, ACME inicial y renovación.
4. [Backups y restauración](backups-y-restauracion.md): copia cifrada externa, retención y ensayo obligatorio con datos ficticios.
5. [Monitoreo y logs](monitoreo-y-logs.md): señales, alertas y runbooks.
6. [Aceptación y decisiones](aceptacion-y-decisiones.md): autorización de despliegue y tareas pendientes.
7. [Plantillas y validación](plantillas-y-validacion.md): explicación de archivos y alcance de pruebas.

## Arquitectura propuesta

Ubuntu Server 24.04 LTS amd64 como base documentada, con Docker Engine rootful del repositorio oficial y Compose >=2.24.4. 26.04 u otra variante requiere validar paquetes, UID, firewall y las mismas pruebas; no se elige por asumir que la versión más reciente ya está validada.

```mermaid
flowchart LR
  U[Navegador] -->|443 HTTPS| P[Proxy Nginx contenedor]
  ACME[Autoridad ACME] -->|80 solo challenge| P
  P -->|red web interna| F[Angular estático + Nginx]
  P -->|api/v1| B[Spring Boot Java 21]
  B -->|red data interna| D[(MySQL 8.4 + volumen)]
  M[Tarea de migración privada] --> D
  BK[Job backup host] -->|dump privado| D
  BK -->|cifrado + TLS| R[Repositorio externo]
```

Cuatro servicios permanentes y tareas efímeras de fase 31. No se compila en el servidor público: se descargan imágenes de una release aprobada por digest. Solo se publican 80/443; MySQL, backend y frontend no publican puertos. El HTTP normal redirige a HTTPS; durante la obtención inicial se sirve únicamente el challenge y un 503 para el resto, sin aplicación ni datos.

Un solo host tiene ventanas de indisponibilidad y punto único de fallo. Como estimación de laboratorio de carga, comenzar evaluación con 4 vCPU/8 GiB RAM y almacenamiento cifrado dimensionado por datos, logs y backups; no es garantía ni recomendación de compra. Medir antes de asignar capacidad/SLA. El almacenamiento temporal de backup debe estar cifrado y separado del disco MySQL para no llenarlo.

Los riesgos de fases 30/31 siguen abiertos hasta verificarse: soporte/parches de dependencias, MFA, protección externa de auditoría, malware en adjuntos, backup externo y política de privacidad. El TLS de la plantilla protege entrada pública; no implementa TLS DB con verificación de identidad. La BD se limita al bridge privado del mismo host: aprobar explícitamente ese riesgo o extender y probar el truststore/PKI antes de producción. No reutilizar esa conexión sin TLS verificado para una DB remota.

Faltan servidor, IP/CIDR administrativo, dominio, registry/digests, proveedor de respaldo/KMS, canal de alertas y responsables. Se usan nombres reservados vet.example.com e IP de documentación, no recursos reales inventados. No ejecutar las guías hasta obtener autorización para ese entorno concreto.
