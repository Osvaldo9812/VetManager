# Política de auditoría

## Propósito y registros

La auditoría permite responder quién accedió o cambió qué, cuándo y con qué resultado. Hay dos planos complementarios:

1. **Negocio:** historiales y auditoria_evento existentes conservan correcciones, estados y cambios junto a las transacciones correspondientes. Un fallo de escritura impide confirmar el cambio cuando ese caso de uso exige auditoría transaccional.
2. **Acceso técnico:** seguridad_evento añade usuario conocido, acción HTTP, módulo de lista cerrada, identificador numérico, hora UTC, resultado/status HTTP, IP directa válida y traceId. Se escribe en transacción independiente después de la petición, por lo que una denegación no desaparece con un rollback de negocio.

Ejemplo: GET del expediente de mascota 42 denegado genera módulo medical-records, registro 42, status 403 y usuario autenticado si existe. No guarda el nombre de la mascota, el diagnóstico, el archivo ni el motivo escrito. En un login exitoso la identidad proviene del resultado validado; en intentos desconocidos actor_id es NULL. No atribuir al titular una identidad que solo fue escrita en un formulario.

El identificador de una URL representa el objetivo solicitado, no una prueba de que exista. En URLs anidadas se conserva el primer identificador (por ejemplo, paciente); el traceId enlaza el contexto. No se extraen IDs del cuerpo de altas. El resultado PERMITIDO indica HTTP menor de 400, no una firma clínica ni una transacción de negocio verificada. Se excluyen health, OPTIONS y bootstrap CSRF para reducir ruido; CORS/CSRF de operaciones sí quedan dentro del filtro.

## Minimización y acceso

Suprimir SQL sensible reduce detalle diagnóstico; reproducir errores con datos sintéticos y correlacionar por traceId, en vez de habilitar bind/DEBUG en producción.

Nunca registrar contraseñas, hash de contraseñas, JWT, refresh, cookies, Authorization, cuerpos, queries, documentos o datos de pago. No persistir rutas libres ni mensajes de excepción. IP es dato de acceso protegido y se toma de la conexión; se ignoran headers reenviados no confiables. Auditoría queda limitada a AUDIT_READ, un permiso global. GET /api/v1/security-audit devuelve hasta 100 eventos y admite cursor before para paginar; /api/v1/audit conserva el contrato previo.

actor_id es una referencia histórica numérica sin cascada: la eliminación de una cuenta no borra el acceso registrado. El API no permite modificar ni eliminar eventos. Eso **no** hace la tabla inviolable frente al usuario SQL o DBA. Desplegar runtime con INSERT/SELECT necesarios, separar retención y exportación, y copiar a un repositorio externo con almacenamiento inmutable y acceso segregado. Alertar por cambios de roles, denegaciones repetidas, exportaciones y fallos de escritura; los umbrales requieren ajuste operativo.

## Disponibilidad, retención y supervisión

Si falla la auditoría de acceso se emite SECURITY_AUDIT_WRITE_FAILED sin SQL, stack ni valores. No se revierte una operación de negocio ya confirmada ni se presenta una respuesta falsa de rollback. Este modo fail-open técnico tiene riesgo residual: implantar alerta y reconciliación, y decidir si lecturas clínicas deben cerrarse ante una indisponibilidad prolongada. La copia externa/alerta no se implementó ni se da por instalada.

Propuesta a aprobar, no plazo legal: eventos técnicos 12 meses, IP detallada 30 días, logs operativos 30 días. Ajustar según finalidad, incidentes y revisión jurídica. Eventos de negocio siguen la conservación del expediente o comprobante aplicable. Retenciones por investigación suspenden purga. Anonimización/purga requieren cuenta operativa separada, ticket, conteo y evidencia; no existe un borrado automático nuevo en esta fase.

Mantener reloj sincronizado, UTC y control de acceso a exportaciones/backups. Revisar alertas diariamente y permisos mensualmente; ensayar búsquedas por actor/registro/traceId durante un incidente. Responsables: seguridad revisa, dirección autoriza conservación, operación ejecuta y un segundo responsable verifica. Las IP y los propios reportes de auditoría también deben protegerse y respaldarse.
