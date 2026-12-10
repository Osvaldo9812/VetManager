# Fase 15 · Expediente clínico

## Conceptos

| Concepto | Qué representa | Ejemplo |
| --- | --- | --- |
| Expediente | Contenedor permanente de los registros de una mascota. | El expediente de Luna reúne sus consultas, vacunas, pesos y documentos. |
| Consulta | Episodio de atención con profesional, motivo, evaluación y plan. Puede enlazarse a una cita. | Luna llega por prurito y la veterinaria registra la exploración. |
| Diagnóstico | Conclusión clínica sobre un problema, con el grado de certeza descrito por el profesional. | Sospecha de dermatitis, pendiente de confirmar con pruebas. |
| Tratamiento | Intervención o plan registrado por el profesional. | Control de la evolución después del manejo indicado en la consulta. |

El expediente muestra las consultas y aplicaciones que ya existen en la base. La captura estructurada de consultas, recetas y aplicaciones corresponde a sus respectivos módulos. Aquí se pueden registrar notas de antecedentes, diagnósticos, tratamientos y alergias. Una nota de tratamiento documenta una decisión clínica y carece de efectos automáticos sobre inventario o dispensación.

## Flujo de uso

1. Con una cuenta veterinaria activa y perfil profesional habilitado, abre **Mascotas → ficha → Expediente clínico**. Para un paciente nuevo, recepción puede asignar y confirmar una cita con ese profesional.
2. El resumen muestra las alergias y enfermedades crónicas de la ficha. En los registros clínicos aparecen las notas con su categoría, profesional y fecha. La fecha clínica usa la hora local del navegador y se almacena en UTC. El sello de registro lo asigna MySQL.
3. Usa **Nuevo registro** para anotar, por ejemplo, un antecedente de intolerancia reportado por el responsable. Si detectas un error, pulsa **Corregir** sobre la versión vigente y explica el motivo. El original permanece visible y marcado como corregido.
4. Filtra la línea de tiempo por consulta, vacuna, peso u otra categoría. Las notas originales se sitúan en la fecha clínica y las correcciones en el momento en que se registraron.
5. Adjunta un informe de hasta 2 MiB en PDF, PNG o JPEG. El listado muestra metadatos y la descarga requiere una solicitud autenticada. Un paciente archivado permite consulta por profesionales autorizados y bloquea nuevas notas, correcciones y adjuntos.

## Modelo y acceso

~~~mermaid
erDiagram
    MASCOTA ||--|| EXPEDIENTE : tiene
    EXPEDIENTE ||--o{ EXPEDIENTE_HISTORIA : conserva
    VETERINARIO ||--o{ EXPEDIENTE_HISTORIA : registra
    EXPEDIENTE_HISTORIA o|--o| EXPEDIENTE_HISTORIA : corrige
    EXPEDIENTE ||--o{ EXPEDIENTE_ADJUNTO : contiene
    VETERINARIO ||--o{ EXPEDIENTE_ADJUNTO : incorpora
    EXPEDIENTE ||--o{ CONSULTA : agrupa
    CONSULTA ||--o{ APLICACION : documenta
    MASCOTA ||--o{ MASCOTA_PESO : registra
~~~

- La relación única entre mascota y expediente se mantiene desde la Fase 13. Las tablas de historia y adjuntos referencian al veterinario. La API deriva esa identidad de la sesión y el perfil profesional.
- La corrección guarda el contenido nuevo, el autor, el sello de registro, el motivo y el ID anterior. La clave foránea compuesta impide corregir un registro de otro expediente. Una restricción única y un bloqueo transaccional evitan dos sucesores para la misma versión. La API clínica ofrece operaciones de inserción y lectura.
- La migración concede `MEDICAL_READ` y `MEDICAL_WRITE` al rol `VETERINARIAN`. Además del permiso, el servidor exige un vínculo asistencial con el paciente mediante cita confirmada, recibida, en atención o completada, consulta propia o autorización vigente en una consulta. Las consultas y sus vacunas se filtran individualmente por profesional asignado o autorización en esa consulta. El permiso para abrir el expediente se verifica de nuevo al descargar.
- Los adjuntos se guardan en MySQL, separados de los metadatos de la respuesta. Se verifica tamaño, firma inicial y extensión. La descarga se envía como adjunto binario con `no-store` y `nosniff`. La comprobación de firma identifica el formato y no equivale a un escaneo antimalware. Para operar con datos reales, el cifrado en reposo y de respaldos depende de la configuración de infraestructura.
- El acceso a un expediente se mantiene mientras exista un vínculo habilitante. Las consultas y citas completadas forman parte de ese criterio. Las notas de alergia del expediente son versionadas. El resumen muestra por separado el valor actual de la ficha, que conserva su flujo de edición de la Fase 13.

## API

Base `/api/v1/medical-records/{pet}`. Todos los identificadores se expresan como cadenas en respuestas JSON.

| Método y ruta relativa | Permiso | Resultado |
| --- | --- | --- |
| `GET /` | `MEDICAL_READ` | Resumen, historia, línea de tiempo y metadatos de adjuntos. |
| `POST /history` | `MEDICAL_WRITE` | Crea una nota con categoría, título, contenido y fecha. |
| `POST /history/{id}/corrections` | `MEDICAL_WRITE` | Añade una versión con título, contenido y motivo de corrección. |
| `POST /attachments` | `MEDICAL_WRITE` | Recibe el campo multipart `file`. |
| `GET /attachments/{id}` | `MEDICAL_READ` | Descarga el archivo del expediente indicado. |

El servidor usa 401 cuando falta autenticación, 403 cuando falta permiso o vínculo, 404 cuando el documento o registro no pertenece al expediente accesible, 409 para corrección duplicada o escritura en paciente archivado y 415 para formato rechazado.

## Archivos y pruebas

| Archivo | Responsabilidad |
| --- | --- |
| `V7__clinical_records.sql` | Define tablas, relaciones, índices y permisos iniciales. |
| `MedicalRecord.java` | Proyección del expediente y sus eventos. |
| `MedicalHistory.java` | Categorías, validación de entrada y representación de versiones. |
| `MedicalAttachment.java` | Metadatos y contenido de descarga. La validación compartida se encuentra en `common/files/ClinicalDocuments.java`. |
| `MedicalRepository.java` | Aplica el alcance asistencial y lee o inserta registros mediante JDBC. |
| `MedicalService.java` | Coordina transacciones, correcciones, resumen, cronología y validaciones de archivos. |
| `MedicalController.java` | API REST, validación y cabeceras de protección de respuestas. |
| `SecurityConfig.java`, `RbacService.java` | Protegen las rutas y reservan los códigos de permisos. |
| `medical-api.ts` | Contratos TypeScript y solicitudes autenticadas a la API. |
| `medical-guard.ts`, `app.routes.ts`, `pet-detail.html` | Protegen la ruta y muestran el enlace desde la ficha. |
| `medical-record.ts`, `medical-record.html`, `medical-record.scss` | Pantalla, formularios, filtro de eventos y gestión de adjuntos con Angular Material. |
| `AuthenticationIT.java` | Comprueba autorización, revisiones, historial, documentos y pacientes archivados en MySQL. |
| `app.routes.spec.ts` | Comprueba redirección, permiso de lectura y visualización de la línea de tiempo. |

En el backend ejecuta `mvn.cmd -Pmysql-it verify` con Java 21 y Docker. En el frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

En Chrome se verificó el expediente de un paciente ficticio después de confirmar una cita. Se añadió un antecedente, se corrigió conservando el original, se adjuntó un documento y se comprobó que la solicitud autenticada de descarga devolvió el archivo. La pantalla se revisó a 390 px de ancho.
