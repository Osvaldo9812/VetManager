# VetManager

Plataforma de gestión veterinaria con Angular, Angular Material, Java 21, Spring Boot 3, MySQL 8.4 y Docker Compose.

Proyecto en desarrollo. La configuración Docker se verificó en un laboratorio con datos ficticios; no representa un despliegue productivo ni certificación de seguridad o cumplimiento legal.

## Estructura

- `frontend/`: aplicación Angular y pruebas.
- `backend/`: API Spring Boot, pruebas y migraciones Flyway.
- `infra/`: Nginx, inicialización MySQL y plantillas de producción.
- `tools/`: herramientas de pruebas y verificación.
- `docs/`: requerimientos, diseño, arquitectura y documentación de módulos.

## Ejecutar y aprender

- [Instalación Docker en Windows](docs/deployment/instalacion-docker.md)
- [Actualización Docker](docs/deployment/actualizacion-docker.md)
- [Respaldos](docs/deployment/respaldos-docker.md)
- [Pruebas y resultados](docs/deployment/pruebas-docker.md)
- [Estrategia Ubuntu, pendiente de autorización de despliegue](docs/deployment/production/README.md)
- [Auditoría de seguridad y pendientes](docs/security/phase30/informe-seguridad.md)

Copiar `.env.example` a una configuración local y seguir la guía antes de iniciar. No ejecutar migraciones ni tareas administrativas sobre una base existente sin revisar el entorno y el plan de recuperación.

## Secretos y datos

No subir `.env`, `.secrets/`, claves, certificados privados, backups, logs, resultados generados o datos de pacientes. Los ejemplos contienen configuración sin credenciales reales. Generar secretos distintos para cada entorno y mantenerlos fuera de las imágenes y Git.

No activar canales externos ni realizar despliegues reales sin configuración y autorización.
