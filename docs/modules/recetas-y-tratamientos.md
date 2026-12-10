# Fase 18 · Recetas y tratamientos

## Funcionamiento y ejemplo

En **Recetas**, un veterinario autorizado selecciona una consulta a su cargo, agrega medicamentos y registra dosis, unidad, vía, frecuencia, duración e indicaciones. Puede indicar fechas de inicio y fin para cada medicamento. La receta se emite con una instrucción general de tratamiento y se conserva con su PDF.

Por ejemplo, después de explorar a Luna, el profesional abre **Recetas y tratamientos** desde su consulta, escribe el medicamento y la presentación que decidió prescribir, introduce la dosis y la pauta y revisa los datos antes de pulsar **Emitir receta y PDF**. Los campos comienzan vacíos. Las fechas, dosis y pautas proceden del profesional.

La receta también puede emitirse a partir de una consulta finalizada del mismo responsable mientras el paciente permanezca activo. La emisión agrega un documento vinculado al episodio y aparece en la línea de tiempo del expediente.

## Preparación y uso

1. Administración abre **Recetas** y configura nombre, dirección y contacto de la clínica. La configuración usa un número de versión para detectar cambios simultáneos.
2. El veterinario debe tener un perfil activo habilitado desde Agenda. En **Recetas**, completa su registro profesional. La emisión exige ese dato y la configuración de clínica. El registro profesional es el dato aportado por la cuenta autorizada.
3. Desde **Consultas → Recetas y tratamientos**, pulsa **Crear receta**. Selecciona el episodio y añade hasta 20 medicamentos. La pauta combina frecuencia y duración en texto para admitir las instrucciones que decida el profesional.
4. Escribe las indicaciones del tratamiento, revisa la dosis y emite. La dosis acepta hasta doce dígitos enteros y seis decimales, con un mínimo de 0.000001. El formulario utiliza punto decimal y el contrato JSON conserva la dosis como cadena decimal para preservar su precisión.
5. **Descargar PDF** guarda la versión seleccionada. **Abrir PDF para imprimir** abre el documento conservado en una pestaña, donde se utiliza la impresión del visor del navegador.
6. Para corregir, abre la versión vigente y pulsa **Corregir versión vigente**. Indica el motivo, revisa los datos precargados y emite una nueva versión. El selector de versiones permite consultar y descargar el original.

## Modelo

~~~mermaid
erDiagram
    MASCOTA ||--o{ CONSULTA : recibe
    CONSULTA ||--o{ RECETA : origina
    RECETA ||--|{ RECETA_VERSION : conserva
    VETERINARIO ||--o{ RECETA_VERSION : prescribe
    RECETA_VERSION ||--|{ RECETA_INDICACION : detalla
    RECETA_VERSION ||--|| RECETA_TRATAMIENTO : indica
~~~

**Prescription** representa una versión emitida. Incluye su identidad, consulta, fecha, motivo de corrección y la instantánea de clínica, profesional, paciente, especie y responsable.

**PrescriptionItem** representa un medicamento y presentación con dosis, unidad, vía e indicaciones particulares. Cada fila se guarda en `receta_indicacion` con un orden estable.

**Treatment** representa las indicaciones generales del tratamiento. Su persistencia en `receta_tratamiento` corresponde a una versión específica.

**TreatmentSchedule** representa la pauta de cada medicamento, con frecuencia y duración en texto y fechas opcionales. Es un objeto de valor, es decir, datos que forman parte de una indicación. Sus columnas se guardan junto al medicamento para mantener su correspondencia.

Se utiliza JDBC transaccional, como en los módulos clínicos existentes. Las vistas Java representan los datos persistidos y los contratos REST. Las relaciones con consulta, mascota y veterinario reutilizan las claves existentes.

## Emisión y trazabilidad

- La identidad de receta se guarda en `receta`. Una emisión inicial crea la versión 1 y cada corrección agrega una versión consecutiva en `receta_version`.
- La instantánea conserva los datos visibles al emitir. Si cambia el nombre del paciente o de la clínica, el documento histórico mantiene los datos originales.
- El PDF se genera dentro de la transacción y sus bytes se guardan con la versión. Una descarga histórica recupera esos mismos bytes. Si falla la generación o una inserción, la transacción se revierte.
- Para corregir, la solicitud debe incluir la versión vigente y un motivo. El servidor bloquea las filas implicadas y comprueba nuevamente el número. Si otra sesión ya corrigió, responde 409 y conserva las versiones válidas.
- Las recetas emitidas se ofrecen mediante operaciones de lectura y corrección por nueva versión. Los datos originales, el profesional y el sello de emisión permanecen consultables.
- Los pacientes archivados permiten lectura histórica según permisos. La emisión y la corrección requieren paciente activo y un profesional responsable activo.
- La receta documenta la prescripción. El flujo de dispensación e inventario utilizará sus propios movimientos de existencias.

## Diseño y generación del PDF

El formato A4 utiliza la paleta azul petróleo de VetManager, márgenes de 48 puntos, tipografía Bitstream Vera incrustada y texto seleccionable. Presenta cabecera de clínica, identidad y versión de receta, paciente y responsable, profesional y registro, medicamentos, indicaciones y un espacio para firma manuscrita.

La cabecera y el pie se repiten en cada página. Los textos largos se distribuyen con saltos de página y cada pie identifica receta, versión y numeración de página. Una corrección muestra la versión sustituida y su motivo.

Se eligió Apache PDFBox 3.0.8 para generar el documento directamente en Java y comprobar su texto y renderizado desde las pruebas. La biblioteca añade una dependencia al backend y el formato se controla explícitamente mediante el código de distribución. El renderizado admite acentos y unidades como µg. Los caracteres que la fuente no puede representar se muestran con su código Unicode entre corchetes, manteniendo la información identificable. La licencia de las fuentes se distribuye en `resources/fonts/LICENSE.txt`. [PDFBox, documentación oficial](https://pdfbox.apache.org/3.0/getting-started.html)

La muestra `output/pdf/receta-demostracion.pdf` contiene datos ficticios y permite revisar el formato. La prueba de paginación produce además un documento largo temporal en `backend/target/receta-paginacion.pdf`.

## Permisos y protección

| Permiso | Rol inicial | Uso |
| --- | --- | --- |
| `PRESCRIPTION_READ` | Veterinario | Historial y PDF de consultas propias o con autorización vigente en `consulta_acceso`. |
| `PRESCRIPTION_WRITE` | Veterinario | Emisión y corrección de recetas de consultas a su cargo, y configuración de su registro profesional. |
| `PRESCRIPTION_CONFIG` | Administración | Configuración de datos de clínica para recetas. |

La configuración de clínica por sí sola carece de historial clínico. El servidor verifica permiso y alcance en cada lectura y descarga. La emisión deriva al profesional desde la sesión. Los documentos y respuestas clínicas usan `Cache-Control: no-store` y el PDF se descarga con `Content-Disposition: attachment` y `nosniff`.

La pestaña de impresión recibe el PDF mediante una solicitud autenticada. Los secretos de autenticación permanecen en el flujo de sesión existente. Los campos clínicos se tratan como texto y se incluyen en el documento mediante las funciones de texto de PDFBox.

## API

Base `/api/v1/prescriptions`.

| Método y ruta | Función |
| --- | --- |
| `GET /context` | Configuración de clínica, perfil profesional y consultas propias disponibles para emisión. |
| `PUT /settings` | Guarda la clínica con comprobación de versión. La creación inicial usa versión -1. |
| `PUT /profile` | Registra el número profesional del veterinario autenticado. |
| `GET /?page=0&pet=1` | Historial autorizado por paciente opcional, con 20 registros visibles y una fila adicional de paginación. |
| `POST /` | Emite receta y PDF. Requiere consulta y contenido. |
| `GET /{id}?version=1` | Recupera una versión. Al omitir el número, devuelve la vigente. |
| `POST /{id}/corrections` | Agrega una versión con motivo, contenido y número esperado. |
| `GET /{id}/pdf?version=1` | Descarga el documento conservado de una versión. |

Los errores utilizan 401 sin sesión, 403 cuando falta autorización de escritura, 404 para documentos fuera de alcance, 422 ante datos inválidos y 409 ante versiones obsoletas.

## Archivos

| Archivo | Responsabilidad |
| --- | --- |
| `backend/pom.xml` | Incluye PDFBox 3.0.8. |
| `V10__prescriptions_and_treatments.sql` | Crea configuración, recetas, versiones, indicaciones, tratamiento y permisos. |
| `Prescription.java` | Versiones y contratos de contexto, configuración, emisión y corrección. |
| `PrescriptionItem.java` | Datos y validación de medicamento, dosis y vía. |
| `Treatment.java`, `TreatmentSchedule.java` | Indicaciones generales y pauta por medicamento. |
| `PrescriptionRepository.java` | Consultas JDBC con alcance, instantáneas, contenido y PDF. |
| `PrescriptionService.java` | Transacciones, registro profesional, emisión y corrección concurrente. |
| `PrescriptionController.java` | Endpoints, validación y descarga protegida. |
| `PrescriptionPdf.java` | Formato A4, tipografía, distribución, páginas y pies. |
| `resources/fonts/Vera.ttf`, `VeraBd.ttf`, `LICENSE.txt` | Fuentes incrustadas y licencia de redistribución. |
| `SecurityConfig.java`, `RbacService.java` | Protección y reserva de permisos. |
| `MedicalRepository.java` | Incorpora cada versión al historial cronológico del expediente. |
| `AuthenticationIT.java` | Pruebas de emisión, precisión, permisos, inmutabilidad y correcciones simultáneas. |
| `PrescriptionPdfTest.java` | Verifica texto, acentos, paginación y representación visual. Genera la muestra ficticia. |
| `frontend/src/app/services/prescription-api.ts` | Tipos y solicitudes HTTP autenticadas. |
| `guards/prescription-guard.ts` | Acceso a la ruta por permisos. |
| `features/prescriptions/prescriptions.ts` | Editor, emisión, corrección, versiones, configuración y descarga. |
| `features/prescriptions/prescriptions.html`, `prescriptions.scss` | Formularios Material, presentación y adaptación de pantalla. |
| `app.routes.ts`, `layout/navigation.ts`, `layout/shell.ts` | Ruta y menú de Recetas. |
| `features/consultations/consultations.ts`, `consultations.html` | Acceso a prescripciones desde la consulta. |
| `features/medical/medical-record.ts`, `medical-record.html` | Evento de receta y acceso al historial por mascota. |
| `app.routes.spec.ts` | Comprueba los campos clínicos vacíos y la configuración administrativa aislada del historial. |

## Pruebas

En backend ejecuta `mvn.cmd -Pmysql-it verify` con Java 21 y Docker. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La integración comprueba que dos correcciones concurrentes producen una versión nueva y un conflicto, que el PDF original permanece idéntico, que cambios posteriores de clínica y paciente no alteran la instantánea, que un profesional ajeno recibe 404 y que una dosis inválida es rechazada. La prueba de PDF verifica una muestra A4 y un documento de varias páginas, y genera imágenes para inspeccionar el diseño.

La verificación final pasó 16 pruebas unitarias y 16 de integración del backend sobre MySQL, además de 26 pruebas del frontend y la compilación de producción. Se inspeccionaron las páginas renderizadas de la muestra y del documento largo para comprobar cabeceras, márgenes, texto y pies.
