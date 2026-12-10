# Gestión de propietarios · Fase 12

El módulo registra responsables y sus datos de contacto. La ficha consulta vínculos vigentes e históricos con mascotas. La migración V4 crea la base relacional de especies, razas, mascotas y responsabilidades que necesita el historial. La gestión de mascotas y el expediente clínico se mantienen en sus fases correspondientes.

## Operaciones y permisos

| Operación | Endpoint | Permiso y resultado |
| --- | --- | --- |
| Buscar y listar | GET /api/v1/owners | OWNERS_READ. Devuelve elementos, total, página y tamaño. Busca por nombre completo o dígitos del teléfono. Filtra estado y fechas de registro. |
| Ver ficha | GET /api/v1/owners/{id} | OWNERS_READ. Devuelve contacto e historial. Las fichas archivadas siguen disponibles. |
| Registrar | POST /api/v1/owners | OWNERS_WRITE. Devuelve 201 y la ubicación de la ficha. El servidor asigna fecha y estado activo. |
| Editar | PUT /api/v1/owners/{id} | OWNERS_WRITE. Actualiza datos de contacto. Una ficha archivada es de solo lectura. |
| Archivar | DELETE /api/v1/owners/{id} | OWNERS_ARCHIVE. Registra fecha y devuelve 204. Si hay una responsabilidad vigente, devuelve 409. Repetir el archivo de una ficha archivada devuelve 204. |

V4 asigna los tres permisos a **RECEPTIONIST**. Una cuenta ADMIN puede asignarse también ese rol si realiza recepción. Las cuentas con solo permiso de lectura pueden abrir fichas y consultar el historial. Angular oculta la edición y el archivo según los permisos. La API aplica sus propias comprobaciones y responde 401 o 403 según el caso. En **Usuarios y permisos** se pueden asignar los roles necesarios. [Matriz de perfiles](../05-roles-y-permisos.md) · [Guía RBAC](../security/usuarios-rbac.md)

## Validación, búsqueda y duplicados

Nombre y apellidos son obligatorios. Teléfono, correo, dirección y contacto de emergencia son opcionales. El contacto de emergencia exige nombre y teléfono juntos. Los teléfonos aceptan separadores de presentación y se guardan con 7 a 15 dígitos. Se conserva cualquier prefijo de país capturado en los dígitos. El correo se valida y guarda en minúsculas.

Ejemplo: dos responsables pueden compartir el número de una familia. Si coinciden nombre completo, teléfono o correo, la API responde 409 con `POSIBLE_DUPLICADO`. Recepción puede comprobar la coincidencia y confirmar si se trata de personas distintas. La confirmación crea o edita registros independientes. El backend serializa la comprobación y escritura para que dos altas simultáneas también reciban la advertencia cuando corresponda. Editar solo la dirección de un registro existente evita volver a pedir confirmación por un teléfono compartido.

El listado empieza con activos y muestra 20 elementos por página de manera predeterminada. Admite `q`, `state=ACTIVE|ARCHIVED|ALL`, `registeredFrom`, `registeredTo`, `page` desde cero y `size` entre 1 y 100. Las fechas se muestran en UTC y el rango incluye ambos días. Angular conserva los filtros en memoria al volver desde una ficha y los reinicia cuando cambia la cuenta. [Consultas Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/jpa/query-methods.html)

## Historial y archivo lógico

Un propietario puede tener varias mascotas. La tabla responsabilidad conserva un período por vínculo y permite un responsable principal vigente por mascota. El archivo solo cambia la fecha de baja del propietario y conserva los períodos anteriores. Las altas o transferencias futuras de mascotas deberán bloquear la fila del propietario y comprobar que siga activo antes de abrir un vínculo. Las operaciones de propietarios registran actor, destino, fecha y correlación en auditoría, con metadatos que omiten los datos de contacto. [Bloqueos de InnoDB](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)

## Archivos

| Archivo | Función |
| --- | --- |
| `backend/src/main/resources/db/migration/V4__create_owners_and_pet_history.sql` | Crea propietarios, guardia de duplicados, tablas del historial, restricciones, índices y permisos. |
| `backend/src/main/java/com/vetmanager/owners/Owner.java` | Entidad JPA que mapea identificación, contacto, autoría y archivo. |
| `backend/src/main/java/com/vetmanager/owners/OwnerRepository.java` | Implementa búsqueda paginada, consulta de coincidencias y bloqueo de ficha. |
| `backend/src/main/java/com/vetmanager/owners/OwnerService.java` | Coordina CRUD, normalización, historial y auditoría en transacciones. |
| `backend/src/main/java/com/vetmanager/owners/OwnerController.java` | Expone la API, valida solicitudes y devuelve respuestas y errores HTTP. |
| `backend/src/main/java/com/vetmanager/owners/OwnerDtos.java` | Define entradas, resúmenes, ficha, vínculos y página. |
| `backend/src/main/java/com/vetmanager/owners/OwnerContact.java` | Normaliza y valida contactos y escapa los comodines de búsqueda. |
| `backend/src/main/java/com/vetmanager/owners/OwnerError.java` | Codifica conflictos y errores de campo para Problem Details. |
| `backend/src/main/java/com/vetmanager/owners/package-info.java` | Describe el límite funcional del módulo. |
| `backend/src/main/java/com/vetmanager/security/SecurityConfig.java` | Aplica OWNERS_READ, OWNERS_WRITE y OWNERS_ARCHIVE por método y ruta. |
| `backend/src/main/java/com/vetmanager/users/RbacService.java` | Reserva los códigos de permisos para proteger su identidad. |
| `backend/src/test/java/com/vetmanager/owners/OwnerContactTest.java` | Pruebas unitarias de teléfonos, nombres, correos y comodines. |
| `backend/src/test/java/com/vetmanager/security/AuthenticationIT.java` | Comprueba autorización, CRUD, coincidencias, paginación y conservación de vínculos en MySQL. |
| `frontend/src/app/models/owner.ts` | Tipos de filtros y datos HTTP. |
| `frontend/src/app/services/owner-service.ts` | Operaciones HTTP del módulo. |
| `frontend/src/app/guards/owner-guard.ts` | Verifica permiso de lectura y de escritura en las rutas correspondientes. |
| `frontend/src/app/app.routes.ts` y `layout/shell.ts` | Configuran la carga diferida y la visibilidad del destino. |
| `frontend/src/app/features/owners/owner-list.ts` y `owner-list.html` | Listado, búsqueda, filtros y paginación. |
| `frontend/src/app/features/owners/owner-list-state.ts` | Conserva los filtros de navegación en memoria. |
| `frontend/src/app/features/owners/owner-detail.ts` y `owner-detail.html` | Datos de contacto, historial y confirmación de archivo. |
| `frontend/src/app/features/owners/owner-form.ts` y `owner-form.html` | Alta y edición Material con validación visual y confirmación de coincidencias. |
| `frontend/src/app/features/owners/owner-validation.ts` | Validadores de teléfono, campos requeridos y contacto de emergencia. |
| `frontend/src/app/features/owners/owner-page.scss` | Estilos compartidos de las páginas, la tabla y los formularios. |
| `frontend/src/app/features/owners/owner-form.spec.ts` y `app.routes.spec.ts` | Prueban la validación, confirmación y protección de ruta. |
| `docs/modules/propietarios.md` | Documenta el uso, las reglas y los archivos. |

Ejecuta `mvn.cmd -Pmysql-it verify` en backend con Docker disponible. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

Pasaron 20 pruebas del backend, incluidas 11 de integración con MySQL 8.4, y 15 de Angular. También se completaron el empaquetado Maven y el build de producción. El escenario de integración conserva dos vínculos históricos tras archivar una ficha y verifica que una búsqueda por teléfono compartido devuelva registros independientes.

En Chrome, con el backend real y MySQL desechable, se verificaron la habilitación del módulo por permiso, la validación visual, el alta, la edición, la confirmación de una coincidencia, la búsqueda, el archivo y el filtro de archivados. El listado se comprobó a 320 px sin desbordamiento horizontal de la página.
