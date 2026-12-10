# Requerimientos no funcionales

## Qué contiene

Define las condiciones medibles de seguridad, calidad y operación, los riesgos y las decisiones de arquitectura abiertas. Los valores numéricos son propuestas para el piloto.

| ID | Condición | Cómo verificarla |
| --- | --- | --- |
| RNF-01 | Autorizar cada operación y cada registro en la API. Usar TLS en producción, contraseñas con hash adaptativo y secretos fuera del repositorio. | Probar acceso directo con un rol incorrecto, manipular el identificador de otra consulta y verificar que las credenciales y JWT no aparezcan en registros. |
| RNF-02 | Registrar actor, fecha, acción, entidad y resultado en cambios clínicos, accesos administrativos, inventario y caja. Restringir la lectura de auditoría. | Reconstruir una enmienda y una reversa sin consultar contraseñas, tokens ni contenido clínico en logs técnicos. |
| RNF-03 | Meta inicial de p95 ≤ 2 s para buscar mascotas y cargar agenda con 10 usuarios concurrentes y 10 000 mascotas en entorno representativo. | Ejecutar una prueba con datos sintéticos y registrar volumen, errores y latencia por operación. |
| RNF-04 | Proponer RPO ≤ 24 h y RTO ≤ 4 h para el piloto, con respaldos cifrados y restauración ensayada. | Simular pérdida, restaurar en un entorno aislado y medir la antigüedad de los datos y el tiempo hasta reanudar el flujo principal. |
| RNF-05 | Prevenir dobles citas, stock negativo y cobros duplicados bajo concurrencia. | Ejecutar escrituras simultáneas, repetir solicitudes y simular fallo antes de confirmar la operación. Verificar saldos y estados finales. |
| RNF-06 | Usar teclado en flujos principales, etiquetas visibles, foco perceptible y texto para estados de agenda. | Registrar y cancelar una cita con teclado y comprobar que el estado se distingue aunque se ignore el color. |
| RNF-07 | Desplegar con Docker Compose, datos persistentes, migraciones versionadas con Flyway y contrato REST documentado con Swagger/OpenAPI. | Arrancar desde un entorno limpio, recrear contenedores conservando datos y ensayar una migración con copia representativa. |
| RNF-08 | Medir disponibilidad en horario de atención y detectar fallos de aplicación, base de datos y respaldos. | Simular una caída y verificar la alerta, el responsable y el procedimiento de recuperación. Acordar la meta de disponibilidad tras conocer el alojamiento. |
| RNF-09 | Minimizar datos personales, restringir exportaciones y definir conservación y supresión según jurisdicción y obligaciones clínicas. | Aprobar política antes de usar datos reales y comprobar permisos, vencimientos y procedimiento de atención de solicitudes. |

**p95** indica el tiempo dentro del cual responde el 95 % de las solicitudes medidas. **RPO** es la pérdida máxima de datos tolerada, medida en tiempo. **RTO** es el plazo objetivo para restaurar el servicio. Una **migración** es un cambio versionado del esquema o de datos necesarios para la aplicación.

## Stack acordado

Angular y TypeScript con Angular Material para la interfaz. Java 21, Spring Boot 3 y Spring Data JPA para backend y persistencia. MySQL 8 con Flyway para cambios de esquema. Spring Security con JWT para autenticación y autorización, API REST descrita mediante OpenAPI y Swagger, y despliegue con Docker y Docker Compose.

## Riesgos y respuesta propuesta

| Riesgo | Impacto y respuesta |
| --- | --- |
| Reservas o cobros concurrentes | Dos recepcionistas intentan ocupar el mismo horario. Validar y proteger el intervalo en la base de datos, y ensayar la concurrencia real. |
| Identidad clínica duplicada | Dos pacientes llamados Luna pueden mezclar antecedentes. Mostrar identificadores y responsable, advertir coincidencias y reservar la fusión para un flujo controlado futuro. |
| Pérdida o fuga de datos | Un equipo compartido expone una sesión o una falla borra citas. Limitar sesiones, probar revocación y ensayar restauración con datos sintéticos. |
| Errores de stock | Un producto se vende y se registra como aplicado. Vincular cada salida a su origen y registrar la operación en una transacción. |
| Variaciones regulatorias | Una receta o un recibo interno puede ser insuficiente. Confirmar jurisdicción y validar requisitos con los responsables correspondientes antes del piloto real. |
| Ampliación prematura del alcance | Integraciones fiscales, cirugía y múltiples sedes pueden retrasar el flujo principal. Revisar cualquier cambio frente a los criterios de cierre del MVP. |
| Importación histórica | Planillas con duplicados, fechas ambiguas y unidades mezcladas pueden degradar el expediente. Inventariar fuentes, probar con muestras y acordar conciliación antes de importar. |

## Decisiones arquitectónicas para revisar

| ID | Decisión abierta | Propuesta y motivo |
| --- | --- | --- |
| DA-01 | Topología de backend | Monolito modular, una aplicación desplegable con límites por área. Facilita operaciones atómicas entre ventas, caja e inventario. Revisar límites según el equipo. |
| DA-02 | Sesión JWT | Definir duración, almacenamiento en navegador, renovación, revocación y protección aplicable al mecanismo elegido. La baja de una cuenta debe cortar el acceso activo. |
| DA-03 | Concurrencia e idempotencia | Acordar protección de intervalos de agenda, stock por lote y clave única por intento de cobro. Probar concurrencia y reintentos antes de elegir el mecanismo definitivo. |
| DA-04 | Fechas e importes | Proponer instantes en UTC, fechas de negocio en zona de clínica y aritmética decimal para dinero y cantidades. Revisar redondeo, unidades, caducidades y horarios. |
| DA-05 | Alojamiento y continuidad | Definir dónde se aloja, quién responde a alertas, dónde se guardan respaldos y cómo se opera durante una caída. |
| DA-06 | Conservación y adjuntos | Acordar retención, acceso histórico, límites y repositorio de archivos antes de incorporar adjuntos clínicos. |
| DA-07 | API y compatibilidad | Acordar versionado, errores, paginación, correlación de solicitudes y tratamiento de cambios incompatibles. |
| DA-08 | Facturación y datos iniciales | Confirmar dependencia fiscal del piloto, integraciones y estrategia de carga inicial de expedientes, catálogos y lotes. |
