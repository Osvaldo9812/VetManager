# ADR-025 · Integración PAC mediante puerto y cola persistente

Estado: implementada la infraestructura y el proveedor local de pruebas; emisión real bloqueada.

## Problema

La venta está confirmada en MySQL, pero un PAC constituye otro sistema transaccional. Mantener un bloqueo de venta mientras responde una red no ofrece atomicidad distribuida. Un timeout no demuestra que el proveedor no haya certificado. Repetir con identificadores distintos puede duplicar comprobantes.

## Decisión

Billing obtiene una vista comercial mínima mediante FiscalSaleReader. Conserva una instantánea del emisor, receptor, conceptos y catálogo. La creación del comprobante no modifica caja ni inventario. Una solicitud guarda su operación y su huella antes de llamar al proveedor.

PacAdapter es el puerto: capacidades, ambiente, envío, cancelación y consulta/reconciliación. Un trabajador reclama la operación en una transacción breve, la confirma como RUNNING, llama al adaptador fuera de la transacción y conserva el resultado en otra transacción. La clave externa del documento no cambia entre reintentos.

Los resultados inciertos quedan UNKNOWN/UNCERTAIN. No se reenvían automáticamente; se consulta el mismo documento. Una tarea abandonada por más de diez minutos queda incierta. SKIP LOCKED permite que varios trabajadores reclamen tareas diferentes. Una restricción única impide dos tareas activas del mismo comprobante.

## Aislamiento de pruebas

LOCAL_TEST_NO_FISCAL_VALUE produce TEST_VALIDATED o TEST_CANCELLED. No devuelve UUID fiscal ni crea Comprobante/TFD, certificados o sellos. XML, PDF y descargas incluyen el aviso de prueba. La base impide UUID y estados reales en ambiente TEST.

PRODUCTION_NOT_CONFIGURED es un adaptador cerrado: no hace HTTP y devuelve indisponibilidad. Un modo LIVE sin productionReady también se bloquea en servidor. No existe parámetro HTTP para promover un documento de prueba o suministrar un UUID.

## Ventajas y costos

- No se retienen bloqueos durante una llamada remota y se puede conciliar una respuesta perdida.
- El contrato y los datos comerciales no dependen de la API de un PAC concreto.
- La cola conserva intención, responsable, operación y resultado.
- La entrega necesita consistencia eventual: un 202 significa solicitud registrada, no timbrado.
- La recuperación exige que el PAC elegido permita buscar por referencia estable o tenga una estrategia contractual equivalente.
- Una cola SQL y documentos en BLOB aumentan almacenamiento. Para volumen alto conviene almacenamiento privado de objetos, conservando hashes y controles de acceso.
- La cola es de ejecución como mínimo una vez con incertidumbre explícita, no una garantía de efectos externos exactamente una vez.

## Contrato para un adaptador autorizado

1. Confirmar la autorización del proveedor en la lista SAT y obtener documentación/sandbox propios.
2. Elegir modalidad de firma y custodia de CSD; no usar e.firma como sustitución implícita ni poner secretos en Angular.
3. Completar el mapeo del snapshot a CFDI y validarlo con esquemas/matriz/catálogos vigentes, incluyendo los escenarios fiscales pactados.
4. Persistir el documento enviado y el identificador estable antes del primer envío; no cambiar fecha o sello en un reintento incierto.
5. Configurar origen HTTPS permitido, TLS, límites, tiempos de conexión/lectura, sanitización de códigos y referencias, y recuperación por referencia. Ninguna URL se recibe desde el cliente.
6. Mapear errores definitivos frente a inciertos. Un código HTTP aislado no basta para decidir que un timbre no existe.
7. Conservar los bytes XML/PDF/acuse, validar UUID y correspondencia de emisor/receptor/importes y la cadena de confianza. PacResultVerifier es una defensa básica, no sustituye validación criptográfica ni homologación.
8. Confirmar cancelación solo con evidencia y consultar pendientes. No borrar timbres originales.
9. Probar respuesta perdida después de aceptar, doble envío, expiración de CSD, rechazo, cancelación pendiente/denegada y reinicio del trabajador.
10. Habilitar productionReady únicamente tras satisfacer esos puntos. Este cambio no se autoriza automáticamente por completar la fase 25.

El reembolso comercial permanece independiente. La política fiscal de notas de crédito, sustitución, factura global y plazos debe resolverse antes de ampliar el alcance.
