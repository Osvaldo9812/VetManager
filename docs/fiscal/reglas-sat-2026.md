# Reglas fiscales verificadas · México · 5 de noviembre de 2026

## Fuentes y versión de referencia

Se revisaron el [CFF vigente, reforma DOF 9 de abril de 2026](https://www.diputados.gob.mx/LeyesBiblio/pdf/CFF.pdf), la [compilación oficial SAT de la RMF 2026 hasta la tercera modificación, DOF 2 de octubre](https://www.sat.gob.mx/minisitio/NormatividadRMFyRGCE/documentos2026/rmf/compiladas/Compilado_Tercera_Modificacion_a_la-Resolucion_Miscelanea_Fiscal_para_2026.pdf), la [página oficial del Anexo 20](http://omawww.sat.gob.mx/tramitesyservicios/Paginas/anexo_20.htm) y sus archivos técnicos. La compilación sirve de consulta; el propio SAT remite a las publicaciones del DOF para sustentar actos jurídicos.

La página del Anexo 20 enlazaba el [catálogo CFDI 4.0 del 29 de octubre de 2026](http://omawww.sat.gob.mx/tramitesyservicios/Paginas/documentos/catCFDI_V_4_20261029.xls). Se descargaron sus 48,773,632 bytes y se verificó SHA-256 ca9536cc4e4af64e2f2e0afc527f08bd0d1601e9d30a25d93dc4dcc4e256573b. La edición de septiembre encontrada inicialmente se sustituyó antes de cerrar la implementación.

## Reglas confirmadas y aplicación

| Tema | Referencia y aplicación |
|---|---|
| Formato vigente | SAT identifica CFDI 4.0 como versión válida desde abril de 2023. El contrato prepara datos para 4.0; el XML de prueba no adopta el namespace CFDI ni contiene timbre. [Anexo 20 oficial](http://omawww.sat.gob.mx/tramitesyservicios/Paginas/anexo_20.htm). |
| Receptor | RFC, nombre, domicilio fiscal mediante código postal, régimen y uso deben capturarse correctamente. El formato local no acredita inscripción ni coincidencia con las listas del SAT. Artículos 29 y 29-A del [CFF](https://www.diputados.gob.mx/LeyesBiblio/pdf/CFF.pdf). |
| Constancia | No se exige cargar CSF para facturar; el correo es opcional en esta aplicación. [Comunicado oficial SAT 4-2026](https://www.gob.mx/sat/prensa/aclara-sat-que-constancia-de-situacion-fiscal-no-es-requisito-para-emitir-factura-04-2026?idiom=es). |
| Catálogos | Se validan tipo de persona, régimen, uso compatible y vigencia contra el XLS, no solo contra las enumeraciones históricas del XSD. El catálogo incluye datos que no deben convertirse en recomendaciones de uso. [Catálogo oficial](http://omawww.sat.gob.mx/tramitesyservicios/Paginas/documentos/catCFDI_V_4_20261029.xls). |
| Certificación | Un PAC autorizado valida, asigna folio e incorpora certificación según el marco del CFF. VetManager no se atribuye esas funciones. Ver artículos 29 y 29 Bis del [CFF](https://www.diputados.gob.mx/LeyesBiblio/pdf/CFF.pdf) y [lista oficial de PAC](https://www.sat.gob.mx/portal/public/tramites/lista-de-proveedores-autorizados-de-certificacion-de-cfdi). |
| Solicitar no equivale a cancelar | Las reglas 2.7.1.34 y 2.7.1.35 de la RMF distinguen aceptación y excepciones. La primera contempla respuesta del receptor dentro de tres días siguientes y supuestos especiales. La aplicación espera evidencia del proveedor; no declara aceptación por un contador local. [RMF compilada](https://www.sat.gob.mx/minisitio/NormatividadRMFyRGCE/documentos2026/rmf/compiladas/Compilado_Tercera_Modificacion_a_la-Resolucion_Miscelanea_Fiscal_para_2026.pdf). |
| Motivo y sustitución | Se captura motivo 01, 02, 03 o 04; 01 exige UUID sustituto. No se deduce el motivo a partir de un reembolso comercial. [Proceso oficial de cancelación](https://wwwmat.sat.gob.mx/consultas/91447/nuevo-esquema-de-cancelacion). |
| Plazo de cancelación | El artículo 29-A del CFF vincula el límite al mes de la declaración anual de ISR del ejercicio de expedición y exige sustento del motivo. No se fija una fecha universal en código. [CFF](https://www.diputados.gob.mx/LeyesBiblio/pdf/CFF.pdf). |
| Numeración actual | En RMF 2026, 2.7.1.47 trata de la Cédula de Datos Fiscales; no debe copiarse como regla de plazo de cancelación desde documentación de años anteriores. [RMF compilada, regla 2.7.1.47](https://www.sat.gob.mx/minisitio/NormatividadRMFyRGCE/documentos2026/rmf/compiladas/Compilado_Tercera_Modificacion_a_la-Resolucion_Miscelanea_Fiscal_para_2026.pdf). |
| Conservación | El artículo 30 contempla un plazo general de cinco años con reglas de cómputo y excepciones. No se programa borrado automático de documentos fiscales; la política se define con el responsable fiscal. [CFF](https://www.diputados.gob.mx/LeyesBiblio/pdf/CFF.pdf). |

## Alcance implementado y decisiones profesionales

La etapa inicial prepara operaciones nacionales nominativas de ingreso, en MXN y pagadas, con método PUE. No emite documentos reales. Operaciones globales, receptor genérico/extranjero, pagos diferidos, complementos, egresos y sustituciones completas requieren casos de uso adicionales antes de habilitar producción.

El responsable fiscal captura claves de producto/servicio, unidad, objeto, bases e impuestos. El programa comprueba vigencia, compatibilidad, tasas del catálogo y conciliación aritmética. No elige régimen, deducibilidad, exención o IVA por el nombre “veterinaria”. Tampoco decide que todo reembolso implica cancelación: la acción fiscal puede ser distinta de la reversa comercial.

La regla local de dos decimales para totales MXN y seis para datos de concepto es el alcance técnico inicial, no una afirmación de soporte de todas las monedas o variantes del estándar. El adaptador real deberá completar y validar XSD, matriz de errores, cadena original, firma, certificados, fecha/lugar de emisión, impuestos y reglas del PAC para los escenarios contratados.

Antes de emitir realmente: volver a consultar las fuentes, verificar vigencias del catálogo y situación del emisor, elegir un PAC con autorización vigente y homologar los casos concretos de la clínica. Las referencias y validaciones locales no son una certificación fiscal del sistema.
