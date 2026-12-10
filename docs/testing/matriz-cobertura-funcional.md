# Matriz de cobertura funcional

Cada fila relaciona riesgo con evidencia ejecutable. «E2E» no significa cubrir todas las variantes del módulo. La evidencia de ejecución está en resultados.json y resultados-fase-29.md.

| Caso | Backend | Frontend / E2E | Qué se comprueba |
|---|---|---|---|
| Login | AuthenticationIT | AuthService, rutas, E2E 01 | Credenciales, cuenta inactiva, expiración, refresh, replay, logout, 401/403, CSRF |
| Propietarios | OwnerContactTest, OwnerServiceTest, AuthenticationIT | Componentes/servicios HTTP, E2E 02 | Registro persistido, contactos, filtros y fechas inválidas, eliminación con historial |
| Mascotas | PetRulesTest, AuthenticationIT | Formularios, PetApi, E2E 03 | Responsable existente, raza/especie, fechas, foto multipart y permisos clínicos |
| Citas | AppointmentRulesTest, AuthenticationIT | Agenda/rutas, E2E 04 | Disponibilidad, reserva real y conflicto HTTP 409 |
| Conflictos de agenda | AuthenticationIT | E2E 04 | Reservas concurrentes serializadas en MySQL; segundo intento solapado rechazado |
| Consultas | AuthenticationIT | Consultations, E2E 05 | Borrador por UI y motivo persistido; cierre y corrección sin sobrescribir histórico en IT |
| Vacunación | AuthenticationIT, InventoryIT | Preventive, E2E 06 | Preparación/aplicación por API real, lectura UI y consumo de lote; no recomienda esquemas |
| Recetas | PrescriptionPdfTest, AuthenticationIT | Prescriptions, E2E 07 | Emisión por API real, historial UI, PDF protegido, identidad e inmutabilidad en IT |
| Hospitalización | HospitalizationIT | Rutas, E2E 08 | Ingreso UI; ocupación concurrente, seguimiento y alta obligatoria en IT |
| Inventario | InventoryIT | Validadores y servicios, E2E 09 | Producto UI con mínimo cero; FEFO, vencidos, negativos, cantidades, repetición y concurrencia en IT |
| Compras | PurchaseIT | PurchaseApi, E2E 10 | Envío desde UI sin aumentar stock; recepciones parciales, lotes y devoluciones en IT |
| Ventas | SalesIT | POS, E2E 11 | Cobro UI, salida única, pagos, rollback completo tras salida parcial en IT |
| Caja | SalesIT | POS, E2E 12 | Apertura/cierre UI; doble cierre, autorización, diferencias y sucursales en IT |
| Facturación | FiscalRulesTest, BillingIT | Billing, E2E 13 | Solicitud UI a LOCAL_TEST queda en cola sin UUID fiscal; errores/reconciliación/cancelación en IT |
| Permisos y móvil | AuthenticationIT y suites de módulo | Guardias/rutas, E2E 14 a 390×844 | ASSISTANT sin SALE_READ: URL denegada, menú oculto y API 403 |
| Laboratorio/cirugías | LaboratoryIT, SurgeryIT | Rutas | Resultados/versiones, adjuntos protegidos, consentimiento, reporte y programación |
| Reportes/notificaciones | ReportExportTest, NotificationTemplatesTest, SalesIT, NotificationIT | Reportes y notificaciones | Aislamiento por sucursal, formatos, plantillas, preferencias, reintentos y adaptador falso |

## Límites y criterios de aceptación

No se confunden escenarios con cantidad de métodos: un IT puede verificar varios pasos y rechazos. Las suites de repositorio se ejecutan dentro de IdentityPersistenceIT y de las pruebas integradas de módulos; no se duplica cada consulta con un mock de Repository. La navegación se comprueba en app.routes.spec.ts y en cada recorrido con API real.

Criterio de entrega de esta fase: suites ejecutadas sin fallos ni omitidos, artefactos generados, datos aislados, matriz trazable y brechas de cobertura declaradas. Alcanzar los objetivos porcentuales y ampliar matrices de navegador continúan como trabajo explícito de calidad; no autorizan la fase 30.
