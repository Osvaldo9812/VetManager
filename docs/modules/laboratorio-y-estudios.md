# Fase 21 · Laboratorio y estudios

## Uso del módulo

El menú **Laboratorio** reúne catálogos, solicitudes, muestras, resultados, referencias, revisión veterinaria y adjuntos. Desde una consulta se puede abrir **Solicitar estudio**, y desde el expediente se consulta el historial filtrado por mascota.

Un estudio agrupa una o varias pruebas. Una prueba es una determinación que recibe un valor informado. Por ejemplo, la clínica configura un estudio con las determinaciones que ofrece su laboratorio, el tipo de muestra requerido y los métodos disponibles. Para Luna, el veterinario elige el estudio y el laboratorio y registra el motivo de solicitud.

Los resultados se capturan como texto literal. Se conservan los números, signos, precisión y resultados cualitativos introducidos por el personal. La pantalla presenta el valor y la referencia configurada. La revisión y los comentarios clínicos los introduce el veterinario.

## Flujo de una clínica

1. Administración configura **Laboratorios**, **Métodos** y **Tipos de muestras**.
2. Crea un estudio con código, nombre y tipo de muestra. Agrega las pruebas que lo integran.
3. Configura las referencias de cada combinación de especie, prueba, método y laboratorio. Puede indicar límites numéricos, unidad y una referencia textual.
4. El veterinario solicita el estudio desde su consulta. Selecciona método, laboratorio y personal autorizado para procesarlo. Si deja la asignación en el solicitante, se utiliza su propia cuenta con permiso de procesamiento.
5. El personal asignado registra código único, tipo, fecha y observaciones de la muestra. La solicitud pasa a **Recolectado**.
6. Pulsa **Iniciar procesamiento**, captura todos los valores requeridos y conserva una versión de resultados. Después marca **Completar procesamiento**.
7. El veterinario revisa la versión vigente y registra una decisión y un comentario. Puede validarla o indicar que el informe requiere corrección.
8. Si hay una corrección, el personal conserva una nueva versión con motivo. La versión anterior y su revisión permanecen en el historial. La nueva versión queda pendiente de revisión.
9. Los PDF, PNG y JPEG se incorporan como adjuntos protegidos de la solicitud y se descargan mediante una petición autenticada.

## Estados y revisión

~~~mermaid
stateDiagram-v2
    [*] --> REQUESTED
    REQUESTED --> COLLECTED: Registro de muestra
    COLLECTED --> PROCESSING: Personal autorizado
    PROCESSING --> COMPLETED: Resultados completos registrados
    REQUESTED --> CANCELLED: Motivo documentado
    COLLECTED --> CANCELLED: Motivo documentado
    PROCESSING --> CANCELLED: Motivo documentado
    COMPLETED --> COMPLETED: Nueva versión de resultados y revisión independiente
~~~

**Solicitado**, **recolectado**, **procesando**, **completado** y **cancelado** describen el trabajo de laboratorio. La revisión veterinaria se registra por separado para cada versión. Un estudio completado puede tener revisión pendiente.

La decisión de revisión es una acción explícita del profesional. La aplicación mantiene vacía la decisión hasta su selección y exige comentario. Una nueva versión requiere una nueva revisión y conserva las anteriores.

## Referencias configurables y datos históricos

Cada referencia corresponde exactamente a cuatro identificadores.

| Dimensión | Procedencia |
| --- | --- |
| Especie | Se conserva la especie de la mascota al registrar la solicitud. |
| Prueba | Determinación incluida en el estudio solicitado. |
| Método | Selección del veterinario en la solicitud. |
| Laboratorio | Selección del proveedor o laboratorio de procesamiento. |

Las combinaciones pueden tener límites y textos distintos. Cuando falta una referencia exacta, el resultado se conserva con referencia sin configurar. Las pantallas muestran esa ausencia.

Administración actualiza una referencia mediante una versión nueva. La API comprueba el número esperado para rechazar cambios basados en un catálogo obsoleto. Al guardar resultados, cada valor recibe una copia de la referencia vigente que se utilizó. Esa instantánea conserva límites, texto, unidad, combinación y versión.

Por ejemplo, si administración cambia una referencia después de registrar un informe, el historial mantiene la referencia de aquel informe. Una corrección nueva conserva la referencia vigente al registrarse. El personal revisa la unidad introducida, que debe coincidir con la referencia cuando esta declara una unidad.

La aplicación valida la consistencia de los límites de configuración y las unidades. Los resultados permanecen como valores informados y su significado clínico se recoge en el comentario profesional.

## Muestras y conjunto de pruebas

Cada estudio declara un tipo de muestra. Una solicitud puede registrar varias muestras de ese tipo antes de procesarse, cada una con código único. La recolección debe ser posterior a la solicitud y los resultados posteriores a la última recolección registrada.

El conjunto de pruebas queda fijado al solicitar el estudio. Agregar otra prueba al catálogo posteriormente conserva las solicitudes previas con su conjunto original. Al guardar una versión, el servidor exige un valor por prueba solicitada y rechaza pruebas ajenas o repetidas.

Las solicitudes contienen entre 1 y 100 pruebas. La organización de paneles que requieran distintos tipos de muestra se realiza mediante estudios separados en esta versión del módulo.

## Modelo

~~~mermaid
erDiagram
    CONSULTA ||--o{ LAB_SOLICITUD : origina
    MASCOTA ||--o{ LAB_SOLICITUD : recibe
    LAB_ESTUDIO ||--o{ LAB_PRUEBA : agrupa
    LAB_ESTUDIO ||--o{ LAB_SOLICITUD : solicita
    LAB_SOLICITUD ||--|{ LAB_SOLICITUD_PRUEBA : fija
    LAB_PRUEBA ||--o{ LAB_SOLICITUD_PRUEBA : incluye
    LAB_PRUEBA ||--o{ LAB_REFERENCIA : configura
    ESPECIE ||--o{ LAB_REFERENCIA : especifica
    LAB_METODO ||--o{ LAB_REFERENCIA : especifica
    LAB_LABORATORIO ||--o{ LAB_REFERENCIA : especifica
    LAB_SOLICITUD ||--o{ LAB_MUESTRA : registra
    LAB_TIPO_MUESTRA ||--o{ LAB_MUESTRA : clasifica
    LAB_SOLICITUD ||--o{ LAB_RESULTADO : versiona
    LAB_RESULTADO ||--|{ LAB_RESULTADO_VALOR : contiene
    LAB_RESULTADO ||--o| LAB_REVISION : revisa
    LAB_SOLICITUD ||--o{ LAB_DOCUMENTO : protege
    LAB_SOLICITUD ||--|{ LAB_EVENTO : audita
~~~

La clave compuesta con consulta comprueba que la mascota corresponda al episodio clínico. Los identificadores de especie, estudio, método y laboratorio mantienen el contexto de la solicitud. Los resultados y revisiones incorporan el usuario responsable y fecha de registro.

El índice único de versión evita duplicados de resultados y cada revisión referencia una versión concreta. Los resultados originales se conservan cuando se agrega una corrección.

## Permisos y acceso

| Permiso | Rol inicial | Uso |
| --- | --- | --- |
| `LAB_READ` | Veterinario y auxiliar | Solicitudes propias, asignadas para procesamiento o autorizadas en la consulta. |
| `LAB_REQUEST` | Veterinario | Solicitud desde una consulta propia con paciente activo. |
| `LAB_PROCESS` | Veterinario y auxiliar | Registro de muestras, procesamiento y resultados por personal asignado o solicitante autorizado. |
| `LAB_REVIEW` | Veterinario | Revisión con perfil profesional activo y autorización clínica sobre la consulta. |
| `LAB_CONFIG` | Administración | Configuración de catálogos y referencias. |

La configuración por sí sola muestra datos de catálogo. El historial de pacientes exige lectura y alcance sobre la solicitud. La asignación de procesamiento concede acceso al estudio concreto y sus adjuntos. La revisión requiere además autorización clínica y un perfil veterinario activo.

El personal de procesamiento se valida contra cuentas activas con permiso `LAB_PROCESS`. El solicitante autorizado puede procesar su propia solicitud. La revisión sigue siendo un paso explícito con su propio sello profesional.

## Validaciones y transacciones

- Códigos de estudios y pruebas válidos y sin duplicados en su ámbito, y códigos de muestras únicos.
- Tipo de muestra correspondiente al estudio, fechas válidas y posteriores a la solicitud o recolección según la etapa.
- Todos los valores requeridos, unidades compatibles con la referencia y hasta 1000 caracteres por valor literal.
- Transiciones permitidas y motivo obligatorio de cancelación.
- Registro de resultados en procesamiento o corrección sobre un estudio completado.
- Motivo de corrección obligatorio después de la primera versión.
- Revisión de la versión vigente, una revisión por versión y comentario obligatorio.
- Archivo de pacientes después de resolver solicitudes activas y revisar las versiones vigentes de estudios completados.

Las modificaciones bloquean la solicitud y comprueban su estado nuevamente. Los comandos de estado y las nuevas versiones usan números esperados para detectar concurrencia. Dos correcciones simultáneas del mismo informe producen una versión válida y un conflicto. Una revisión que llega con una versión anterior recibe 409.

Los instantes se almacenan en UTC y los formularios reciben hora local del navegador. El historial distingue fechas de solicitud, recolección, observación, registro y revisión.

## Adjuntos e historial clínico

Los documentos se almacenan vinculados a la solicitud. Se valida nombre, firma binaria, extensión y límite de 2 MiB utilizando `ClinicalDocuments`, compartido con expediente y cirugía. El formato admitido es PDF, PNG o JPEG.

Las descargas verifican permiso y alcance y usan contenido binario, `attachment`, `nosniff` y `Cache-Control: no-store`. Los documentos se mantienen accesibles para personal autorizado cuando una solicitud se cancela, junto con el historial del motivo.

Los adjuntos pertenecen a la solicitud. La revisión registrada se vincula a la versión estructurada de resultados. Los eventos de solicitud, procesamiento, resultados y revisión se incorporan a la línea de tiempo del expediente.

## API

Base `/api/v1/laboratory`.

| Endpoint | Función |
| --- | --- |
| `GET /context` | Catálogos, referencias vigentes y datos para solicitud según permisos. |
| `POST /catalog/names/{kind}` | Alta de LABORATORY, METHOD o SAMPLE_TYPE. |
| `POST /catalog/studies` | Alta de estudio con tipo de muestra. |
| `POST /catalog/tests` | Alta de prueba dentro de un estudio. |
| `POST /catalog/references` | Nueva versión de referencia para una combinación exacta. |
| `GET /orders?pet=1&state=REQUESTED&page=0` | Historial autorizado, con filtros opcionales. |
| `POST /orders` | Solicitud de estudio y fijación de sus pruebas. |
| `GET /orders/{id}` | Solicitud, muestras, resultados, revisiones, documentos y trazabilidad. |
| `PUT /orders/{id}/status` | Inicio o finalización del procesamiento y cancelación. |
| `POST /orders/{id}/samples` | Registro de muestra y recolección. |
| `POST /orders/{id}/results` | Versión de resultados con referencia conservada. |
| `POST /orders/{id}/reviews` | Revisión veterinaria de la versión vigente. |
| `POST /orders/{id}/documents` | Adjunto multipart. |
| `GET /orders/{id}/documents/{document}` | Descarga privada. |

El historial mantiene 20 filas visibles por página y una adicional para detectar la siguiente página. Los errores utilizan 401 sin sesión, 403 sin permiso de operación, 404 fuera de alcance, 409 para estado o versión incompatible y 422 para datos inválidos.

## Documentación por archivo

| Archivo | Responsabilidad y motivo |
| --- | --- |
| `backend/src/main/resources/db/migration/V13__laboratory_and_studies.sql` | Crea catálogos, referencias versionadas, solicitudes, pruebas fijadas, muestras, resultados, revisiones y documentos. Las claves e índices protegen sus relaciones y búsquedas. |
| `backend/src/main/java/com/vetmanager/laboratory/LaboratoryDtos.java` | Define los contratos y validaciones. Incluye estudios, pruebas, referencias, solicitud, muestra, valores, revisión, documentos y detalle. Un DTO transporta datos entre API y cliente sin exponer acceso directo a tablas. |
| `LaboratoryRepository.java` | Persistencia JDBC, filtros de autorización, bloqueos, referencias exactas e instantáneas. Reconstruye las versiones de un informe junto con su revisión. |
| `LaboratoryService.java` | Reglas de flujo, responsables, tipos de muestra, conjunto de pruebas, versiones y revisión. Valida los datos y conserva las decisiones introducidas por personas autorizadas. |
| `LaboratoryController.java` | Endpoints REST, validación de solicitudes, respuestas privadas y descarga autenticada. |
| `security/SecurityConfig.java` | Aplica los permisos en cada endpoint, incluidos registro y revisión como capacidades separadas. |
| `users/RbacService.java` | Reserva los códigos de permiso del módulo para su administración consistente. |
| `medical/MedicalRepository.java` | Integra los eventos de laboratorio en el expediente del paciente con el alcance clínico existente. |
| `pets/PetQueries.java`, `PetService.java` | Comprueban estudios pendientes antes del archivo del paciente. |
| `backend/src/test/java/com/vetmanager/laboratory/LaboratoryIT.java` | Pruebas MySQL de flujo, dimensiones de referencia, inmutabilidad, concurrencia, roles y adjuntos. Usa datos ficticios en una base temporal. |
| `frontend/src/app/services/laboratory-api.ts` | Interfaces TypeScript y cliente HTTP autenticado para catálogo, solicitudes, muestras, resultados, revisión y documentos. |
| `guards/laboratory-guard.ts` | Controla el acceso a la ruta por permisos de lectura o configuración. |
| `features/laboratory/laboratory.ts` | Coordina formularios, versiones, carga de catálogos y acciones de personal autorizado. Mantiene vacíos los valores de resultados hasta su captura. |
| `features/laboratory/laboratory.html` | Pantallas Angular Material de configuración, solicitud, procesamiento, resultados y revisión. Los límites de referencia se muestran junto al valor literal. |
| `features/laboratory/laboratory.scss` | Reutiliza el estilo clínico compartido y presenta los valores sin indicadores de interpretación automática. |
| `app.routes.ts`, `layout/navigation.ts`, `layout/shell.ts` | Habilitan ruta y menú de Laboratorio según permisos. |
| `features/consultations/consultations.ts`, `consultations.html` | Acceso para solicitar desde el episodio del paciente. |
| `features/medical/medical-record.ts`, `medical-record.html` | Acceso al historial de estudios por mascota y etiqueta de eventos en la línea de tiempo. |
| `app.routes.spec.ts` | Comprueba configuración aislada de datos clínicos y captura de resultados sin controles de revisión para el técnico. |

## Verificación

En backend ejecuta `mvn.cmd -Pmysql-it verify` con Java 21 y Docker. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La integración verifica referencias distintas por especie, método y laboratorio para una misma prueba. Comprueba que un valor literal superior a los límites configurados se conserva exactamente, que una actualización del catálogo mantiene el informe histórico y que una corrección exige otra revisión. También prueba muestras incompatibles, versiones concurrentes, decisiones veterinarias, cancelación, descarga de PDF e imagen y bloqueo de acceso a personal ajeno.

La verificación final pasó 16 pruebas unitarias y 22 de integración del backend sobre MySQL, además de 32 pruebas del frontend y la compilación de producción.
