# Gestión de mascotas · Fase 13

El módulo **Mascotas** ofrece alta, edición administrativa, ficha, fotografía y archivo lógico. El listado busca por nombre y filtra por propietario responsable, especie y estado. La API devuelve 20 filas por página de forma predeterminada, con total y orden estable por nombre e identificador. El selector de responsable busca por nombre y muestra el ID para distinguir homónimos.

## Operaciones

| Operación | Ruta bajo /api/v1/pets |
| --- | --- |
| Listar | GET, con q, ownerId, speciesId, state, page desde cero y size entre 1 y 100. |
| Leer ficha | GET /{id}. La sección clínica se devuelve según permiso y asignación. |
| Registrar y editar | POST y PUT /{id}. El alta exige un responsable activo y crea el expediente. La edición puede transferir la responsabilidad. |
| Archivar | DELETE /{id}. Registra la baja, cierra la responsabilidad vigente y conserva el último responsable y el historial. |
| Consultar catálogos | GET /species, /species/{id}/breeds y /owners. El selector de alta muestra propietarios activos. |
| Foto | GET y PUT /{id}/photo. La carga usa multipart con campo file desde la ficha después del alta. |
| Datos clínicos | PUT /{id}/clinical. Actualiza alergias y enfermedades crónicas dentro del alcance del profesional. |
| Registrar peso | POST /{id}/weights. Agrega una medición con kilogramos, fecha y contexto. El alta admite una medición inicial opcional. |

El código de paciente es único y se genera en el servidor. La raza es opcional y debe pertenecer a la especie seleccionada. La fecha de nacimiento puede ser exacta, estimada o desconocida. La edad se calcula al consultar, con fecha de referencia UTC. El microchip es opcional y admite 15 dígitos, incluidos ceros iniciales. La restricción UNIQUE devuelve 409 si el número ya existe, incluso en una ficha archivada. Las observaciones administrativas se separan de alergias y enfermedades crónicas.

La foto JPEG o PNG se valida por contenido y dimensiones, con un límite de 2 MiB y 2048 × 2048 píxeles. Se vuelve a codificar como JPEG para descartar metadatos y se guarda en MySQL. Angular solicita la imagen con el Bearer mediante HttpClient y libera la URL de objeto al salir de la ficha. [Java Image I/O](https://docs.oracle.com/en/java/javase/21/docs/api/java.desktop/javax/imageio/ImageReader.html)

## Permisos y alcance

- **RECEPTIONIST** obtiene PETS_READ, PETS_WRITE y PETS_ARCHIVE. Gestiona los datos administrativos y la foto. Puede capturar un peso inicial.
- **VETERINARIAN** obtiene PETS_READ, PETS_CLINICAL y PETS_MEASURE. Consulta información administrativa y accede al perfil clínico si es el veterinario de una consulta o tiene asignación explícita vigente. El historial se filtra por consulta.
- **ASSISTANT** obtiene PETS_READ_ASSIGNED y PETS_MEASURE. Lista y abre pacientes de consultas activas asignadas, puede capturar peso y recibe la ficha sin alergias, enfermedades crónicas, consultas ni vacunas. El catálogo de responsables para búsqueda general requiere PETS_READ.
- ADMIN conserva el perfil administrativo inicial. Puede asignar los roles operativos que correspondan a su cuenta o a otras cuentas.

La consulta de una mascota archivada conserva la información permitida. El alta de consultas y aplicaciones de vacunas queda para sus módulos. La ficha de esta fase lee los registros existentes que pasan la comprobación de alcance.

## Relaciones de base de datos

| Relación | Integridad y uso |
| --- | --- |
| especie 1:N raza y 1:N mascota | La raza referencia su especie. La FK compuesta de mascota obliga a que ambos catálogos coincidan. |
| propietario N:M mascota en el tiempo | responsabilidad guarda cada período. La columna generada vigente admite un responsable abierto por mascota. Al transferir se cierra el período previo y se abre otro en la misma transacción. El alta y la transferencia bloquean la fila del propietario y verifican que siga activo. |
| mascota 1:1 expediente | El índice único protege un expediente por paciente. V5 crea expedientes para fichas existentes y el alta crea uno en la misma transacción. |
| usuario 1:0..1 veterinario | El perfil profesional referencia una cuenta existente. |
| veterinario 1:N cita y mascota 1:N cita | La reserva prevista identifica a ambos. La tabla se incorpora como dependencia referencial del historial. |
| expediente 1:N consulta y veterinario 1:N consulta | Las claves compuestas verifican que la consulta, el expediente y la cita opcional correspondan a la misma mascota. |
| cita 1:0..1 consulta | La cita opcional es única por consulta. Una consulta espontánea admite cita nula. |
| consulta N:M usuario | consulta_acceso conserva una asignación por par y permite revocarla. |
| producto 1:N lote | Identifica el lote aplicado del catálogo. El producto y lote de una aplicación deben corresponder por FK compuesta. |
| consulta, producto y veterinario 1:N aplicacion | La ficha de vacunas solo lee aplicaciones de tipo VACUNA. Un lote puede aparecer en varias aplicaciones. El seguimiento opcional vincula una aplicación con otra. |
| mascota 1:N mascota_peso y usuario 1:N mascota_peso | Conserva cada peso fechado, su contexto y su autor. Agregar otro peso deja intactas las mediciones previas. |
| mascota 1:0..1 mascota_foto y usuario 1:N mascota_foto | La PK es el ID del paciente. Guardar una foto sustituye la anterior y registra quién la actualizó. |
| usuario 1:N auditoria_evento | Altas, cambios, fotos, pesos y archivos registran actor, ID del paciente y correlación. El registro evita incluir el contenido clínico. |
| rol N:M permiso | V5 añade permisos de mascotas a los roles operativos. |

Las tablas de agenda, clínica y catálogo de productos incorporadas en V5 proporcionan las claves y datos para leer el historial. No se incluyen interfaces para crear consultas o vacunas en esta fase. Una ficha histórica importada sin responsable se muestra como pendiente de asignación y se puede corregir en edición. [Lecturas con bloqueo de InnoDB](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)

## Archivos

| Archivo | Función |
| --- | --- |
| `backend/src/main/resources/db/migration/V5__extend_pet_profiles.sql` | Amplía mascotas, crea pesos, fotos y dependencias clínicas, incorpora catálogos y permisos. |
| `backend/src/main/resources/application-mysql.yml` | Ajusta límites multipart para la foto. |
| `backend/src/main/java/com/vetmanager/pets/Pet.java` | Entidad JPA de identidad y perfil del paciente. |
| `backend/src/main/java/com/vetmanager/pets/PetRepository.java` | Persistencia y bloqueo del paciente antes de escrituras. |
| `backend/src/main/java/com/vetmanager/pets/PetQueries.java` | Listado paginado, catálogos, responsables, expediente, pesos, fotos e historial con alcance. |
| `backend/src/main/java/com/vetmanager/pets/PetService.java` | Aplica reglas y coordina las transacciones de alta, edición, perfil clínico y archivo. |
| `backend/src/main/java/com/vetmanager/pets/PetController.java` | Endpoints, validación y errores HTTP, incluido conflicto por microchip. |
| `backend/src/main/java/com/vetmanager/pets/PetDtos.java` | Contratos de escritura, catálogos, ficha e historial. |
| `backend/src/main/java/com/vetmanager/pets/PetRules.java` | Edad, precisión del nacimiento, microchip, búsqueda literal y errores de dominio. |
| `backend/src/main/java/com/vetmanager/pets/PetPhoto.java` | Inspección y recodificación de la imagen. |
| `backend/src/main/java/com/vetmanager/pets/package-info.java` | Delimita el módulo. |
| `backend/src/main/java/com/vetmanager/security/SecurityConfig.java` | Aplica permisos por ruta y método. |
| `backend/src/main/java/com/vetmanager/users/RbacService.java` | Protege la identidad de los permisos nuevos. |
| `backend/src/test/java/com/vetmanager/pets/PetRulesTest.java` | Pruebas unitarias de edad, microchip y fotografía. |
| `backend/src/test/java/com/vetmanager/security/AuthenticationIT.java` | Prueba el módulo con MySQL, incluido catálogo, foto, peso, ámbito clínico, transferencia y archivo. |
| `frontend/src/app/models/pet.ts` | Tipos de ficha, historial, formularios y listado. |
| `frontend/src/app/services/pet-api.ts` | Cliente HTTP, descarga Blob y carga multipart. |
| `frontend/src/app/guards/pet-guard.ts` | Controla rutas de lectura y escritura. |
| `frontend/src/app/app.routes.ts` y `layout/shell.ts` | Activan las rutas diferidas y muestran el destino según permisos. |
| `frontend/src/app/features/pets/pet-list.ts` | Lista, búsqueda, filtros y paginación. |
| `frontend/src/app/features/pets/pet-owner-picker.ts` | Selector de responsable con búsqueda y coincidencias diferenciadas por ID. |
| `frontend/src/app/features/pets/pet-form.ts` y `pet-form.html` | Formulario administrativo, selección dependiente de raza y captura inicial de peso. |
| `frontend/src/app/features/pets/pet-detail.ts`, `pet-detail.html` y `pet-detail.scss` | Ficha, foto, editor clínico, peso, historiales y archivo. |
| `frontend/src/app/features/pets/pet-validation.ts` y `pet-validation.spec.ts` | Validaciones visuales y pruebas de fechas, microchip y peso. |
| `docs/modules/mascotas.md` | Guía del módulo, permisos, relaciones y verificación. |

En backend ejecuta `mvn.cmd -Pmysql-it verify` con Docker disponible. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La verificación completó 24 pruebas de backend, incluidas 12 de integración con MySQL 8.4, y 17 de Angular. El build de producción y el empaquetado Maven finalizaron correctamente. La prueba de integración usa consultas y vacunas ficticias insertadas como datos de prueba para verificar el historial, y comprueba que el cierre de la consulta elimina el acceso del auxiliar.

En Chrome, con Spring Boot y MySQL aislado, se verificaron el acceso por permiso, el alta con especie, raza y responsable, el peso inicial, la carga y visualización de una foto, los filtros y el archivo.
