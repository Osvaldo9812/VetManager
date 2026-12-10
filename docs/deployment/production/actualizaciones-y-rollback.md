# Actualizaciones y rollback

## Antes de promover

Actualizar por release inmutable, no por git pull en caliente ni por tags latest. CI construye las imágenes Linux compatibles, ejecuta pruebas, escanea dependencias/base/SBOM y publica en registry autorizado; ese publish tampoco se ejecutó aquí. Bundle contiene digests, configuración y revisión de SQL firmados/aprobados. La cuenta de servidor solo necesita lectura del registry.

En staging nuevo ejecutar instalación completa, datos ficticios, RBAC, operaciones representativas, reinicio y recuperación. Revisar cada migración pendiente: impacto/tiempo, bloqueos, índices, conversión de datos y compatibilidad de aplicación anterior/nueva. **No ejecutar DROP/TRUNCATE/borrados o cambios que pierdan datos** en esta fase; no basta con que Flyway devuelva éxito. Si se requiere uno, rediseñar como expandir/migrar/contraer en otra aprobación. No modificar checksums históricos, ejecutar clean ni repair para saltar un fallo.

Registrar snapshot de release anterior, copia cifrada completa comprobada, historial Flyway, configuración y plan de contingencia. Backups sin prueba de restauración no habilitan la promoción. Si falta alguna evidencia, no iniciar.

## Ventana planificada

1. Notificar ventana y comprobar que no hay operaciones clínicas/caja en curso.
2. Mantener MySQL y detener ingreso/servidor del proyecto, sin eliminar sus datos.
3. Descargar las imágenes nuevas antes de la ventana; seleccionar release/configuración compatibles.
4. Aplicar solo SQL aprobado con migrate; arrancar y comprobar salud.
5. Probar endpoints y flujos sintéticos autorizados. Reabrir solo al cumplir aceptación.

Desde la release vigente, con la función prod definida en instalación:

```bash
prod ps
prod images
prod stop proxy backend
```

No detener/borrar MySQL como mecanismo de actualización. Descargar y revisar la release nueva en /srv/vetmanager/releases/<id>; guardar la configuración previa fuera de Git y actualizar enlace current/env de forma controlada por root. Cambiar los tres digests de imágenes, incluidos los jobs que comparten backend. Volver a crear la función desde el directorio nuevo para evitar mezclar rutas.

```bash
prod config --quiet
prod pull
prod --profile tools run --rm --no-build migrate
prod up -d --no-build --pull never --wait --wait-timeout 240 backend frontend proxy
prod ps
```

pull debe terminar antes de la parada cuando sea posible; nunca compilar en el servidor. migrate valida historial y usa solo secreto migrador. up solo usa imágenes ya aprobadas. No repetir bootstrap ni regenerar secretos sobre una base existente. `unless-stopped` no es un coordinador de despliegue ni un remedio para contenedores unhealthy.

Verificar DNS/origen, TLS real, contenido Angular/cache, readiness DB, cuenta de prueba y permisos, logs sanitizados, backup reciente y alertas. Anotar horas/artefactos/resultados, sin payloads clínicos ni tokens. No interpretar -k, un 200 de liveness o Docker running como aceptación suficiente.

## Si falla una migración

No iniciar aplicación nueva. Conservar error/código e historial de la tarea. En MySQL algunos DDL hacen commit implícito: **no prometer rollback automático transaccional de todo el esquema**. Revisar el estado real con solo lectura, no repetir o reparar a ciegas. Elegir corrección no destructiva aprobada o restauración a otra base/volumen. No sobrescribir ni borrar la fuente.

## Rollback de aplicación compatible

Si esquema y datos siguen siendo compatibles con la versión anterior, cerrar tráfico, seleccionar el bundle/env y digests anteriores y arrancarlos con --no-build/--pull never. No ejecutar una migración descendente. Probar autenticación/permisos/readiness y reabrir con evidencia. Respetar la versión de configuración; no reutilizar claves rotadas incorrectamente ni restaurar permisos obsoletos.

## Recuperación cuando el esquema es incompatible

Restaurar el snapshot aprobado en **otro proyecto y volumen nuevos**, sin puertos públicos ni canales externos. Seguir la guía de backups; verificar identidad/historial/relaciones y versión compatible. Revocar sesiones de la copia y reconciliar pagos/CFDI/envíos. Una restauración puede perder operaciones posteriores al punto de copia: la dirección debe autorizar esa decisión; no declarar RPO cumplido sin medirlo.

Solo después cambiar el tráfico al conjunto recuperado. Conservar volumen original y nuevo para investigación; no hacer down -v, prune ni DROP para dejar todo verde. Archivar evidencia y resolver causa antes del siguiente intento.

## Mantenimiento del host y certificados

Parchear Ubuntu/Docker en ventana independiente y ensayar reinicio. No habilitar Watchtower/actualización automática de tags de aplicación/MySQL. Las imágenes fijadas por digest requieren revisión explícita para recibir parches.

Certbot renueva por un mecanismo separado que solo recrea proxy; el hook nunca migra datos. Revisar fallo de renovación, clave/cadena, permisos y certificado servido, sin revertir toda la base por un problema TLS. Actualizar el hook/configuración junto con la release cuando cambian las rutas.
