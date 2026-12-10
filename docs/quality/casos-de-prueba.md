# Fase 28 · Casos de prueba y resultados

## Escenarios de aceptación

| Caso | Preparación/acción | Resultado esperado |
| --- | --- | --- |
| CP28-01 | Registrar mascota con propietario inexistente desde API autorizada. | 422; no se crea mascota, responsabilidad o expediente parcial. |
| CP28-02 | Crear consulta con mascota inexistente y profesional válido. | 422; no se crea consulta huérfana. |
| CP28-03 | Reservar simultáneamente el mismo veterinario/franja. | Solo una reserva confirma; la otra recibe conflicto. Una franja adyacente permanece válida. |
| CP28-04 | Emitir/corregir receta sin profesional autorizado o usando versión antigua. | Rechazo; prescriptor/FK obligatorios y PDF/versiones históricas sin sobrescritura. |
| CP28-05 | Dos ingresos concurrentes en la misma jaula. | Solo uno confirma; el otro no deja estancia parcial. |
| CP28-06 | Vender/consumir lote vencido o cantidad mayor a disponible. | Conflicto, sin pago/salida/estado de venta confirmados parcialmente. |
| CP28-07 | Enviar 0, -1 o 0.0000001 como cantidad de entrada. | 422; ningún movimiento. Angular invalida antes de enviar. |
| CP28-08 | Repetir una operación de inventario con misma clave y payload. | Devuelve resultado original, sin otro movimiento. Cambiar payload con la clave produce 409. |
| CP28-09 | Copiar directamente un movimiento con igual operación/lote/tipo en MySQL. | UNIQUE lo rechaza. El registro y saldo originales permanecen. |
| CP28-10 | Escribir saldo negativo o borrar un saldo con movimientos. | CHECK/FK rechazan; saldo anterior y libro permanecen. |
| CP28-11 | Cerrar caja, repetir misma clave, después intentar con clave nueva. | Primer cierre/replay válidos; nueva operación en turno cerrado →409; una sola operación de cierre registrada. |
| CP28-12 | Desactivar sucursal mientras una apertura ya autorizada llega a su transacción. | Apertura bloqueada o rechazada al ver inactiva; no queda turno en sede desactivada. |
| CP28-13 | Cambiar sucursal de turno a otra sin cambiar a una caja de esa sede. | FK compuesta rechaza la escritura. No se atribuye caja a otra sede. |
| CP28-14 | Facturar ID de venta inexistente, con perfiles restantes válidos. | 404; no añade comprobante ni operación fiscal. No invoca PAC. |
| CP28-15 | Cambiar destinatario textual de aviso a un usuario que no es su FK. | CHECK rechaza; se conserva el destinatario original. |
| CP28-16 | Ocupar recurso/guardar entidad con versión desactualizada. | 409 y recarga; no se sobrescribe el cambio reciente. |
| CP28-17 | Entrada inválida frente a valor de retorno inválido del servidor. | Entrada→422; defecto de retorno→500. No confundir problemas de programación con errores del usuario. |
| CP28-18 | CHECK MySQL 3819 frente a SQL incorrecto 1054. | CHECK→409; SQL incorrecto→500. Ninguno expone SQL/valores al cliente. |
| CP28-19 | Cambiar validador Angular entre cantidad positiva e importe no negativo. | ngForm rechaza cero como cantidad y acepta cero como importe; se recalcula al cambiar modo. |
| CP28-20 | Generar y procesar inmediatamente un aviso. | Una fuente UTC común determina programación/elegibilidad; origen, consentimiento y permisos siguen revalidados. |

## Pruebas nuevas/ampliadas

- BusinessValidationTest: 22 filas del contrato decimal en guardas y Bean Validation, nulos y versión obsoleta/negativa.
- GlobalExceptionHandlerTest: integridad sin SQL, bloqueo, entrada inválida, retorno inválido, MySQL CHECK y SQL no reconocido.
- InventoryIT.decimalValidationAndDatabaseConstraintsPreserveTheLedger: API inválida y garantías directas del motor, incluido no borrar saldo referenciado.
- SalesIT.cashCloseReplaysOriginalKeyButCannotCloseTwice: replay correcto, cierre distinto rechazado y FK de sucursal.
- SalesIT.branchDeactivationCannotRaceWithAnAuthorizedCashOpening: dos hilos, dos transacciones, latches y el lock de sucursal. No usa sleeps para decidir quién gana.
- BillingIT.missingSaleCannotCreateInvoiceOrFiscalOperation: rollback/no creación ante referencia ausente.
- AuthenticationIT.absentOwnerAndPatientCannotLeaveOrphanClinicalData: comprobación real de API y conteos posteriores.
- NotificationIT: se amplía la generación privada para verificar CHECK de destinatario; también vuelve a comprobar cola, consentimiento, reintentos y concurrencia con la fuente temporal corregida.
- decimal-validator.spec.ts: contrato JSON compartido, formato de entrada y vínculo con ngForm, sin aritmética monetaria en Number.

Se conservan y ejecutan las pruebas de agenda, receta, jaulas, lotes, devoluciones, compras parciales, roles/JWT, laboratorio, cirugía, reportes y fiscalidad de fases anteriores. Los datos son sintéticos y la integración de correo/PAC usa los adaptadores de prueba existentes. No se envían mensajes reales ni se modifica una base operativa.

## Comandos

Desde backend con JAVA_HOME de JDK 21:

```powershell
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it verify
```

Desde frontend (TEMP/TMP apuntaron al directorio local de pruebas previamente existente):

```powershell
npm.cmd test
npm.cmd run build
```

## Resultado final · 6 de noviembre de 2026

- Backend: **36 pruebas unitarias y 58 de integración** (94 casos distintos), sin fallos en las verificaciones finales por grupo.
- Frontend: **56 pruebas correctas**, 16 archivos.
- Build Angular: **correcto**, con advertencia de presupuesto inicial: 647.31 kB frente a 600 kB. No se cambió el presupuesto para ocultar el aviso.
- Migraciones V1–V20 verificadas en MySQL 8.4 aislado; no aplicadas a una base real de la clínica.

La primera ejecución detectó la clasificación real del CHECK de MySQL y sensibilidad temporal de la cola. Después de corregirlo, la siguiente ejecución completa dejó un error en el fixture de un reporte: faltaba creado_por al construir una caja de otra sede. Se corrigió el fixture, conservando las FK y la obligación de identificar responsable. Se repitieron **SalesIT, InventoryIT y NotificationIT (23 casos)** y todas las unitarias con BUILD SUCCESS. Los restantes 35 casos de integración habían pasado en la ejecución completa; los XML finales reúnen 58 sin fallos. No se presenta el comando completo previo como una ejecución exitosa.

Comando de repetición focalizada:

```powershell
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it '-Dit.test=SalesIT,InventoryIT,NotificationIT' verify
```

Logs locales: backend/target/phase28-verify.log, backend/target/phase28-final-verify.log, backend/target/phase28-focused-verify.log, frontend/.angular/phase28-test.log y frontend/.angular/phase28-build.log. Los logs/target/dist son artefactos de ejecución, no documentación de despliegue ni autorización para modificar producción.

La auditoría SQL se entrega para ejecución por el responsable sobre una copia/entorno autorizado; no se ejecutó sobre datos reales. La verificación no constituye una certificación exhaustiva de todos los flujos o volúmenes.
 No se multiplica el número de pruebas unitarias por las 22 filas del contrato: son escenarios de datos dentro de los casos que los recorren.

## Límites y decisiones por revisar

No hay una prueba de todas las intercalaciones posibles ni una prueba de carga productiva; se ejercitan las carreras críticas identificadas. No se prueba restauración de respaldos en esta fase. Falta aceptación visual y revisión formal de accesibilidad en navegador; los formularios se verifican mediante DOM/ngForm y compilación estricta. No se ha aplicado V20 a datos reales ni ejecutado la auditoría de datos en una clínica.

Antes del despliegue: respaldo, auditoría SELECT y ensayo de V20 en copia representativa. No hay reparación automática ni borrado de datos para satisfacer una restricción. Mantener canales externos desactivados hasta su proceso de autorización. La Fase 29 no se inicia.
