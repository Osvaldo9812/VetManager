# Resultados verificados — Fase 29

Ejecución local del **6 de noviembre de 2026**, Windows 11, zona America/Mexico_City. No se ejecutó la fase 30. Se mantuvieron las funcionalidades existentes; los cambios corresponden a pruebas, aislamiento y reportes.

## Resultado final

| Ejecución | Resultado |
|---|---|
| Maven coverage verify | BUILD SUCCESS, 5 min 5 s: 38 pruebas unitarias/web + 59 de integración = **97**, 0 fallos, errores u omitidas |
| Angular test:coverage | **61 pruebas**, 17 archivos, 0 fallos; JUnit y cobertura generados |
| Playwright Edge | **14 recorridos**, 34,1 s, 0 fallos, omitidos o flaky; sin retries |
| Angular build | Correcto, con aviso de presupuesto de tamaño |
| Scripts de reportes y servidor E2E | Sintaxis Node comprobada |

Total: **172 pruebas/recorridos**, sin sumar de nuevo el método Java que orquesta Playwright. El perfil e2e también repite las unitarias Java: no se cuentan como pruebas adicionales. `resultados.json` conserva el resumen y referencias a cada suite JUnit. El comando con control de cobertura y mínimos es `node tools/testing/report.mjs --check-coverage`.

## Cobertura medida y objetivos

| Capa | Líneas | Ramas | Objetivo global |
|---|---:|---:|---|
| Backend JaCoCo (456 clases) | **88,37 %** | **65,77 %** | 80 % líneas / 70 % ramas |
| Frontend V8 (todo src/app) | **43,22 %** | **40,75 %** | 80 % líneas / 70 % ramas |

Backend cumple el objetivo de líneas; falta cobertura de ramas. Frontend requiere ampliar pruebas de pantallas y estados de error. El objetivo de 90 % de ramas en reglas críticas requiere medición/revisión específica y no se declara alcanzado. Se versiona un suelo medido para detectar regresiones, sin convertir esos valores bajos en el objetivo de calidad.

Las E2E verifican flujos completos pero no se suman a JaCoCo/V8. Un recorrido exitoso no demuestra todas las variantes: por ejemplo, vacuna y receta se preparan por API real y se comprueban en UI; las correcciones e inmutabilidad se verifican en integración. La matriz documenta esa distinción.

## Fallos encontrados y correcciones

| Hallazgo | Corrección y evidencia |
|---|---|
| Primer E2E: 10/14; consulta buscaba texto visible cuando el motivo estaba en un textarea | Aserción por etiqueta y valor; E2E 05 pasa y verifica el dato persistido por API. |
| Inventario tenía dos campos Nombre en formularios diferentes | Selector acotado al grupo Datos de catálogo; E2E 09 pasa. Se corrigió además el título para describir mínimo cero, sin atribuirle una validación de entrada que no ejecuta. |
| Fixture de compras llamaba /purchases en vez de /purchases/orders | Contrato corregido; E2E 10 pasa y comprueba que SUBMITTED no cambia stock. |
| Cuenta RECEPTIONIST sí tiene permiso de ventas; la prueba esperaba denegación | Se usa ASSISTANT sin SALE_READ. E2E 14 pasa con URL, menú y API 403. No se cambiaron permisos productivos. Una ejecución intermedia de 13/14 aún utilizó la fixture Java anterior; se recompiló y repitió el conjunto completo. |
| Preparación de jaula esperaba cuerpo JSON en una respuesta vacía | El cliente de pruebas admite respuestas vacías y consulta el catálogo para identificar la jaula. |
| Riesgo de variables externas distintas para Flyway y DataSource | IsolatedDatabase fija ambas conexiones al contenedor en todas las IT; integración completa pasa con validate y migraciones reales. |
| Posible contexto Spring cacheado después de detener el contenedor | Cierre explícito AFTER_CLASS para las IT, evitando reutilizar conexiones a un contenedor terminado. |
| Faltaba evidencia directa de rollback después de una salida parcial en un cobro | Nuevo caso SalesIT: segundo producto insuficiente; ambos stocks, pagos, ledger, venta pendiente y caja conservan el estado esperado. Pasa. |

Los fallos de selectores y fixtures pertenecían a la nueva suite; no se detectó ni se afirma haber corregido un defecto funcional de producción en esta fase. Los logs SQL de duplicados y claves foráneas son esperados en casos negativos y no equivalen a fallos JUnit.

## Pendientes conocidos

- Bundle inicial Angular: 647,31 kB frente al aviso de 600 kB. El build pasa; no se aumentó el presupuesto para ocultarlo.
- Flyway avisa que MySQL 8.4 es más reciente que su versión probada. Las 20 migraciones se aplicaron y validaron en contenedores; revisar actualización compatible en un cambio controlado.
- Cobertura frontend y ramas backend por debajo de objetivos. Priorizar permisos, estados rechazados, errores de formulario y operaciones monetarias; evitar pruebas que solo ejecutan código sin comprobar resultados.
- Esta ejecución usa Edge, no una matriz Chrome/Firefox/Safari, y no constituye prueba de carga ni validación integral de accesibilidad.

## Entregables y cierre

Suite en backend/src/test y frontend/src/app/**/*.spec.ts más frontend/e2e. Estrategia en estrategia-testing.md, matriz en matriz-cobertura-funcional.md, ejecución y explicación de cada archivo en guia-ejecucion.md. Reportes HTML/JUnit/XML detallados están en los directorios indicados por la guía; resultados.json es el resumen portable.

Se completó la implementación y ejecución de la suite solicitada, con objetivos porcentuales todavía pendientes declarados. La autorización para la fase 30 sigue pendiente del usuario.
