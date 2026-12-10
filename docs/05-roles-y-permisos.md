# Roles y permisos

## Qué contiene

Define perfiles internos y permisos iniciales. RBAC significa control de acceso basado en roles. El principio de mínimo privilegio da a cada cuenta solo el acceso requerido para su trabajo. La API verifica permiso y alcance del registro incluso cuando la pantalla ya oculta la acción.

| Perfil | Lectura | Escritura y límites |
| --- | --- | --- |
| Recepción | Propietarios, mascotas, agenda e indicadores de citas. | Alta y actualización administrativa, reserva, llegada, cancelación y reprogramación. |
| Veterinario | Expedientes de pacientes bajo su atención, agenda y disponibilidad de insumos pertinentes. | Abrir y cerrar sus consultas, enmendar con motivo, diagnosticar, registrar aplicaciones y emitir recetas. |
| Auxiliar clínico | Datos pertinentes de consultas activas asignadas y agenda de atención. | Capturar mediciones en borrador. El veterinario valida y cierra. |
| Farmacia e inventario | Productos, lotes, existencias e indicaciones necesarias para dispensar. | Preparar líneas de producto y confirmar disponibilidad, registrar entradas y ajustes justificados. La entrega se registra al confirmar la venta. |
| Caja | Ventas, importes, datos mínimos del pagador y su turno. | Preparar cargos, abrir turno, cobrar, emitir comprobante interno y cerrar con arqueo. |
| Dirección | Reportes operativos, detalle financiero autorizado y eventos de auditoría pertinentes. | Autorizar reversas y revisar diferencias. La lectura clínica requiere un rol clínico y el alcance correspondiente. |
| Administración del sistema | Usuarios, roles, configuración y auditoría administrativa. | Gestionar cuentas y parámetros. Los datos clínicos o de caja requieren permisos adicionales. |

## Restricciones transversales

- Denegar por defecto y asignar cuentas personales. Una persona puede acumular roles explícitos y auditados.
- Definir acceso clínico por asignación al episodio de atención. Recepción puede ver que Luna llegó y farmacia la indicación necesaria para dispensar. Cada área recibe campos adecuados a su trabajo.
- Auditoría y permisos de exportación son capacidades independientes. Proteger la última cuenta administrativa activa y auditar altas, bajas y cambios de rol.
- Dirección autoriza reversas. Caja registra el reembolso autorizado en un turno abierto, conservando actor y referencia a la operación original.

## Decisiones para revisar

Acordar cobertura entre veterinarios, quién puede abrir acceso en urgencias, segregación de funciones si una persona atiende y cobra, límites de ajustes, supervisión de reembolsos y visibilidad de auditoría. Revisar escenarios de acceso directo a un registro, cuentas desactivadas y acumulación de roles.
