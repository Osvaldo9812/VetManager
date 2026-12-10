# Fase 16 · Consultas y diagnósticos

## Flujo de atención

1. En **Consultas**, busca una mascota activa por nombre o código. Selecciona el paciente y tu perfil veterinario e indica el motivo. El perfil profesional se habilita en la configuración de Agenda. También puedes entrar desde **Atender consulta** en una cita recibida o en atención. En ese caso se precargan paciente y profesional, y la cita debe corresponder a ambos.
2. Crea un borrador. Por ejemplo, para una revisión de Luna, registra sus mediciones, la exploración, la evaluación y el plan. Puedes volver al borrador desde el historial. El sistema detecta si alguien guardó otra versión mientras lo tenías abierto.
3. Selecciona diagnósticos del catálogo y su certeza. El diagnóstico diferencial recoge hipótesis alternativas en texto. Si la evaluación sigue pendiente, puedes dejar vacía la lista de diagnósticos y documentar esa situación en la evaluación. El pronóstico, la exploración y los signos vitales son campos disponibles en el borrador.
4. Guarda los cambios y finaliza. El cierre requiere motivo, paciente, profesional responsable, evaluación y plan. La cita vinculada pasa a completada. Si se capturó peso, se publica una medición en el historial de la mascota con el autor y la fecha de captura.
5. Para corregir una consulta finalizada, añade una enmienda con motivo y contenido. Por ejemplo, aclara en qué momento se obtuvo un hallazgo. El registro original, sus diagnósticos y sus mediciones permanecen intactos. La enmienda identifica al profesional y aparece en la línea de tiempo del expediente.

## Acceso y configuración

| Permiso | Rol inicial | Alcance |
| --- | --- | --- |
| `CONSULTATION_WRITE` | Veterinario | Abre consultas a su cargo. Lee las propias o las autorizadas expresamente. Modifica, finaliza y enmienda las propias con perfil activo. |
| `CONSULTATION_MEASURE` | Auxiliar | Ve borradores con asignación vigente en `consulta_acceso` y captura signos vitales. El servidor excluye exploración, evaluación, plan, diagnósticos y enmiendas de su respuesta. |
| `CONSULTATION_CONFIG` | Administración | Registra diagnósticos y parámetros adicionales. El permiso de configuración por sí solo carece de acceso a consultas de pacientes. |

El catálogo inicial contiene términos de ejemplo. Desde **Consultas**, administración puede añadir una definición como saturación con unidad en porcentaje y límites de captura. Los límites validan el dato ingresado y no interpretan el estado del paciente. Los códigos se mantienen estables para conservar el significado de registros anteriores. La asignación de auxiliares utiliza la relación `consulta_acceso` existente y esta pantalla no gestiona altas ni revocaciones de esa relación.

## Persistencia y concurrencia

~~~mermaid
erDiagram
    EXPEDIENTE ||--o{ CONSULTA : contiene
    MASCOTA ||--o{ CONSULTA : recibe
    VETERINARIO ||--o{ CONSULTA : atiende
    CITA o|--o| CONSULTA : vincula
    CONSULTA ||--o{ DIAGNOSTICO : registra
    DIAGNOSTICO_CATALOGO ||--o{ DIAGNOSTICO : clasifica
    CONSULTA ||--o{ CONSULTA_ENMIENDA : conserva
    VETERINARIO ||--o{ CONSULTA_ENMIENDA : firma
~~~

- Flyway amplía la tabla de consultas existente. La FK compuesta mantiene la correspondencia entre expediente, mascota y cita. El índice único de cita permite una consulta por cita. Una consulta espontánea tiene la FK de cita vacía.
- El bloqueo transaccional y la versión del borrador evitan que dos ediciones se sobrescriban. Una versión obsoleta recibe 409. Las selecciones diagnósticas se reemplazan únicamente dentro del borrador y se protegen al cerrar.
- El cierre verifica el estado de la cita con las reglas de Agenda y guarda el peso, el estado y la bitácora en la misma transacción. Una cita recibida pasa a atención cuando comienza la consulta y debe haber alcanzado su hora programada.
- Los signos base se guardan en el JSON clínico junto a los adicionales. El catálogo adicional define códigos, unidades y rangos. Se valida el rango de captura y la precisión antes de guardar.
- Cada enmienda añade una fila vinculada a la consulta y al veterinario. El cierre y las enmiendas preservan el contenido original, incluso si se necesita aclarar un diagnóstico o un tratamiento.

## API

Base `/api/v1/consultations`. Las respuestas clínicas usan `Cache-Control: no-store`.

| Método y ruta | Función |
| --- | --- |
| `GET /` | Historial en orden descendente por fecha. Acepta `pet` y `page` con 20 filas visibles por página y una fila adicional para detectar la página siguiente. |
| `GET /{id}` | Consulta, signos, diagnósticos, versión y enmiendas según alcance. |
| `POST /` | Abre un borrador con mascota, veterinario, motivo y cita opcional. |
| `PUT /{id}` | Guarda el borrador clínico completo con su versión. |
| `PUT /{id}/measurements` | Guarda únicamente los signos vitales con su versión. |
| `POST /{id}/close` | Finaliza la versión guardada. |
| `POST /{id}/amendments` | Registra una corrección con motivo y contenido. |
| `GET /catalog` | Recupera diagnósticos, parámetros y el perfil del profesional autenticado si corresponde. |
| `POST /catalog/diagnoses` y `POST /catalog/vitals` | Agregan definiciones para su uso posterior. |

## Archivos

| Archivo | Responsabilidad |
| --- | --- |
| `V8__consultations_and_diagnoses.sql` | Extiende consultas, crea catálogos, diagnósticos y enmiendas, y otorga permisos. |
| `Consultation.java` | Entidad de atención con vínculos, texto clínico, signos, auditoría del peso y versión. |
| `Diagnosis.java` | Selección clínica con certeza presuntiva o confirmada. |
| `DiagnosisCatalog.java` | Identidad y nombre del término del catálogo. |
| `ConsultationDtos.java` | Contratos y validaciones de solicitudes y respuestas. |
| `ConsultationRepository.java` | Persistencia JPA, consultas por alcance, catálogos, enmiendas y peso. |
| `ConsultationService.java` | Reglas de negocio, transacciones, borrador, mediciones, cierre y correcciones. |
| `ConsultationController.java` | Endpoints, respuestas HTTP y problemas de dominio. |
| `ConsultationAgenda.java` | Enlace transaccional con la agenda y su bitácora. |
| `MedicalRepository.java` | Incorpora enmiendas autorizadas en la línea de tiempo clínica. |
| `SecurityConfig.java` y `RbacService.java` | Protegen endpoints y reservan los códigos de permiso. |
| `consultation-api.ts` | Contratos y cliente HTTP Angular. |
| `consultation-guard.ts`, `app.routes.ts`, `navigation.ts` y `shell.ts` | Ruta y acceso desde el menú. |
| `consultations.ts`, `consultations.html` y `consultations.scss` | Captura, catálogos, historial paginado y presentación adaptable. |
| `agenda.ts` y `agenda.html` | Acceso a la atención desde una cita. |
| `medical-record.ts` y `medical-record.html` | Etiqueta de enmienda y enlace al historial por mascota. |
| `AuthenticationIT.java` | Prueba de MySQL para borrador, permisos, parámetros, cierre con cita, peso y enmiendas. |
| `app.routes.spec.ts` | Prueba de interfaz para un auxiliar asignado sin controles de cierre. |

## Verificación

Ejecuta `mvn.cmd -Pmysql-it verify` en backend con Java 21 y Docker. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

En Chrome se comprobó con datos ficticios la apertura sin cita, el registro de peso y diagnóstico, el guardado del borrador, el cierre y la enmienda. Se verificó que la pantalla no desbordara la página a 390 px.
