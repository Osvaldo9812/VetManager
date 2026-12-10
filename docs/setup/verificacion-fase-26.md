# Verificación · Fase 26

## Resultados

Verificado en Windows 11 el 5 de noviembre de 2026, con JDK 21, MySQL 8.4 en Testcontainers/Docker y las dependencias existentes del proyecto. No se instalaron herramientas ni se modificó una base de datos real.

- Backend: **23 pruebas unitarias y 46 de integración**, sin fallos en sus verificaciones finales por grupo.
- Frontend: **48 pruebas** correctas en 13 archivos.
- Build Angular: **correcto**, con advertencia de tamaño inicial: 644.33 kB frente al presupuesto de aviso de 600 kB. No se amplió el presupuesto para ocultar el aviso.

La primera ejecución completa de Maven verificó las 42 pruebas de integración anteriores y encontró dos fallos en SalesIT: las pruebas definían «ayer» con CURRENT_DATE() de MySQL UTC. A la hora de ejecución UTC ya correspondía al día siguiente, por lo que los lotes eran del día actual de México y seguían válidos. Se corrigieron esas dos fechas de prueba para utilizar America/Mexico_City. No se cambió la regla de caducidad del negocio.

La segunda ejecución corrió nuevamente las 23 unitarias y las **9 SalesIT** (6 anteriores + 3 nuevas), todas correctas. Los otros 36 casos de integración habían pasado en la ejecución completa. Posteriormente se repitieron inventario, ventas y fiscalidad (19 casos), y tras incorporar lectura de sedes inactivas y una prueba nueva del trabajador fiscal se repitieron ventas y fiscalidad (16 casos). Estas ejecuciones terminaron con BUILD SUCCESS. Los XML finales en target/failsafe-reports contienen **46 casos de integración sin fallos**; los logs conservan la historia de las ejecuciones. No se presenta la primera ejecución completa como un comando exitoso.

## Comandos ejecutados

Desde backend, con JAVA_HOME configurado al JDK 21:

```powershell
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it verify
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it '-Dit.test=SalesIT' verify
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it '-Dit.test=SalesIT,InventoryIT,BillingIT' verify
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it '-Dit.test=SalesIT,BillingIT' verify
```

Desde frontend, TEMP/TMP apuntando al directorio de pruebas local ya existente:

```powershell
npm.cmd test
npm.cmd run build
```

Logs: backend/target/phase26-verify.log, backend/target/phase26-reports-verify.log, backend/target/phase26-final-verify.log, backend/target/phase26-branches-verify.log, frontend/.angular/phase26-test.log y frontend/.angular/phase26-build.log. Son artefactos locales de ejecución, no parte del despliegue.

## Qué verifica cada caso nuevo

| Prueba | Evidencia |
| --- | --- |
| SalesIT.reportQueriesExportsAndBranchAuthorization | Ejecuta SQL de los once reportes reales; niega finanzas/exportación sin permiso; rechaza tamaño inválido y sucursal no autorizada; abre XLSX y PDF generados. |
| SalesIT.separateBranchStockAndExpenseReversalsAreAudited | Un lote tiene saldo 2 en original y 5 en otra sede sin contaminarse. Gasto/reversión repiten UUID sin duplicarse y suman cero. |
| SalesIT.salesAndIncomeDoNotDoubleCountSplitPaymentsAndUseLocalDayBoundaries | Venta única de 10 y cobros de 6+4. Un evento 05:59:59 UTC se informa en el día local anterior de México, no en el siguiente. Los datos son fixtures de prueba aislados. |
| ReportExportTest.excelRetainsAllRowsAndTreatsUntrustedLabelsAsText | XLSX conserva fila 149 y total, escapa XML, no produce fórmulas; XML válido. |
| ReportExportTest.pdfPaginatesAndRetainsLastRowAndPeriod | PDF de 150 filas tiene varias páginas y conserva último registro, fechas y total. |
| BillingIT.backgroundWorkerRetainsInvoiceBranchAndRestoresCallerContext | Un trabajo fiscal toma la sede de la venta, produce solo TEST_VALIDATED, restaura el contexto del llamador y el comprobante se consulta únicamente desde su sede. |
| api-interceptors.spec.ts | X-Branch-Id se envía a operaciones propias y no a autenticación, directorio de sucursales ni sitios externos. |
| reports.spec.ts | Contexto limita sucursales, muestra periodo, consulta sucursal correcta, oculta exportación/administración no autorizadas y presenta errores sin reporte residual. |

Los casos anteriores de compras, farmacia, caja, autenticación, usuarios, laboratorio, hospitalización, cirugía y fiscalidad comprobaron la migración V18 y la compatibilidad del contexto original. Flyway conserva V1–V17 y aplica una migración nueva; no se alteran sus checksums.

## Límites de esta comprobación

No se ejecutó una prueba de carga productiva ni una auditoría formal de accesibilidad. La compilación verifica plantillas y tipos; las pruebas del frontend ejercitan el DOM y los estados de permisos/errores. Falta aceptación visual en navegador con datos operativos de la clínica y comprobación de impresión física. Los archivos PDF se validaron programáticamente, no mediante revisión visual de cada página.

## Aceptación operativa sugerida

1. Respaldar antes de desplegar V18 y revisar que los datos antiguos pertenecen a Clínica original. Detener instancias/worker anteriores, aplicar la migración y arrancar solo la versión nueva antes de habilitar sedes adicionales: no mezclar versiones que actualizan existencia solo por lote con versiones que usan lote/sucursal.
2. Crear sedes y asignar accesos; recordar que ADMIN/BRANCH_ALL ve todas las activas.
3. Clasificar medicamentos y comprobar una recepción/venta/cierre en cada sede.
4. Conciliar ventas vs pagos vs reembolsos y distinguir los gastos registrados de las compras pendientes.
5. Comparar pantalla y archivo con el mismo periodo/sucursales, considerando su hora de generación.
6. Revisar tiempos con volumen real y validar con el responsable de la clínica las definiciones de indicadores.

La Fase 27 requiere autorización independiente.
