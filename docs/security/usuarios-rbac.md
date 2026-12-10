# Usuarios, roles y permisos · Fase 11

VetManager resuelve los permisos efectivos uniendo los roles de la cuenta. Spring Security verifica cada método y ruta con los permisos vigentes que carga al validar el JWT. Angular muestra las opciones de administración que corresponden a la sesión y vuelve a consultar `/auth/me` al entrar o después de un cambio.

## Primer ADMIN

- **Esquema nuevo.** Sigue la [guía JWT](autenticacion-jwt.md) con el perfil `mysql,auth-bootstrap`. Desde V3, ese perfil crea la cuenta inicial y le asigna ADMIN en la misma transacción.
- **Cuenta creada en Fase 10.** Configura MySQL y la clave JWT como de costumbre. Define `VET_BOOTSTRAP_LOGIN` con la cuenta activa elegida y arranca una vez con el perfil `mysql,rbac-bootstrap`. El proceso asigna ADMIN y registra la operación. Este modo no requiere contraseña adicional ni cambia la contraseña existente. Detén el proceso y vuelve a arrancar con el perfil normal.

~~~powershell
$env:VET_BOOTSTRAP_LOGIN = Read-Host 'Cuenta activa elegida para ADMIN'
try {
    mvn.cmd '-Dspring-boot.run.profiles=mysql,rbac-bootstrap' spring-boot:run
} finally {
    Remove-Item Env:VET_BOOTSTRAP_LOGIN -ErrorAction SilentlyContinue
}
~~~

Ambos modos exigen que todavía no exista un ADMIN activo. La migración agrega catálogos y auditoría. Las cuentas previas conservan sus roles. Los perfiles de aprovisionamiento requieren acceso al proceso del backend y se usan de manera explícita.

## Roles y autorización

V3 incorpora **ADMIN, VETERINARIAN, RECEPTIONIST, ASSISTANT, PHARMACIST y CASHIER**. ADMIN recibe los nueve permisos administrativos de esta fase. Los otros roles comienzan sin privilegios administrativos. Los permisos y controles de alcance de los módulos veterinarios se incorporarán cuando existan sus endpoints. El catálogo admite roles y permisos personalizados. Los códigos iniciales y los permisos reservados conservan su identidad y los permisos de ADMIN se mantienen fijos.

| API | Permiso |
| --- | --- |
| GET /api/v1/users y /users/{id} | USERS_READ. El listado devuelve páginas de 30 cuentas mediante `page` desde cero. |
| POST /users, PUT /users/{id}, PUT /users/{id}/status y DELETE /users/{id} | USERS_WRITE. DELETE desactiva la cuenta y conserva su historial. |
| PUT /users/{id}/roles | USERS_ASSIGN. Sustituye las asignaciones por los IDs enviados. |
| GET /roles y /roles/{id} | ROLES_READ |
| POST /roles, PUT /roles/{id} y DELETE /roles/{id} | ROLES_WRITE |
| PUT /roles/{id}/permissions | ROLES_ASSIGN. Sustituye los permisos por los IDs enviados. |
| GET /permissions y /permissions/{id} | PERMISSIONS_READ |
| POST /permissions, PUT /permissions/{id} y DELETE /permissions/{id} | PERMISSIONS_WRITE |
| GET /api/v1/audit | AUDIT_READ. Devuelve los 100 cambios confirmados más recientes. |

Ejemplo: una cuenta con USERS_READ puede consultar el listado. Un intento directo de crear una cuenta devuelve 403. Una sesión ausente o inválida devuelve 401. Las escrituras vuelven a comprobar la cuenta y el permiso dentro de la transacción. Un delegado puede administrar asignaciones cuyo alcance ya posee. Las cuentas ADMIN y su asignación quedan reservadas para ADMIN. Las restricciones únicas y referencias impiden duplicados o eliminar catálogos que aún se utilizan. [Autorización por solicitud en Spring Security](https://docs.spring.io/spring-security/reference/6.5/servlet/authorization/authorize-http-requests.html)

Las mutaciones de RBAC toman un bloqueo sobre la fila estable de ADMIN. Así se serializan las decisiones que podrían quitar al último ADMIN activo. Desactivar o cambiar la contraseña revoca las sesiones existentes en la misma transacción. Reactivar una cuenta permite un nuevo login y conserva la revocación de sus sesiones anteriores. Las asignaciones surten efecto en la siguiente solicitud protegida con el JWT existente. [Lecturas con bloqueo de InnoDB](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)

## Auditoría

Cada cambio confirmado registra actor, instante UTC, acción, entidad, ID de destino, correlación HTTP cuando existe y metadatos mínimos. Las asignaciones conservan los IDs previos y nuevos. Las actualizaciones de contraseña registran que hubo un cambio. La auditoría se confirma con la escritura o se revierte con ella. La lectura es un permiso separado. Los intentos denegados se responden con el contrato de errores de la API.

## Archivos

| Archivo | Función |
| --- | --- |
| `backend/src/main/resources/db/migration/V3__seed_rbac_and_create_audit.sql` | Inserta los roles iniciales y los permisos administrativos y crea la tabla de auditoría. |
| `backend/src/main/java/com/vetmanager/users/RbacController.java` | Publica el CRUD, asignaciones, estado y lectura de auditoría, con validación y errores HTTP. |
| `backend/src/main/java/com/vetmanager/users/RbacService.java` | Implementa transacciones, asignaciones, control de delegación, revocación y auditoría. |
| `backend/src/main/java/com/vetmanager/users/RbacError.java` | Representa errores de negocio con estado HTTP y código estable. |
| `backend/src/main/java/com/vetmanager/security/SecurityConfig.java` | Asocia métodos y rutas a permisos y amplía CORS a PUT y DELETE para los orígenes permitidos. |
| `backend/src/main/java/com/vetmanager/security/AuthService.java` | Expone la identidad autenticada a los controladores y usa una lectura bloqueante al iniciar sesión. |
| `backend/src/main/java/com/vetmanager/security/BootstrapAccount.java` | Crea el primer ADMIN o promueve una cuenta previa mediante el perfil operativo correspondiente. |
| `backend/src/main/java/com/vetmanager/users/persistence/UserAccountRepository.java` | Añade la consulta de login con bloqueo pesimista para coordinarse con cambios de estado y contraseña. |
| `backend/src/test/java/com/vetmanager/security/AuthenticationIT.java` | Prueba autorización directa, delegación, revocación, auditoría y protección de la última cuenta ADMIN. |
| `frontend/src/app/models/rbac.ts` | Define los contratos de usuarios, roles, permisos y páginas. |
| `frontend/src/app/services/rbac-service.ts` | Encapsula las solicitudes HTTP de administración. |
| `frontend/src/app/services/auth-service.ts` y `core/session-store.ts` | Actualizan los permisos de la identidad en memoria. |
| `frontend/src/app/guards/rbac-guard.ts` y `app.routes.ts` | Protegen la ruta /usuarios mediante una lectura de permisos actuales. |
| `frontend/src/app/layout/shell.ts` y `shell.html` | Muestran el destino Usuarios solo a cuentas con acceso de lectura a alguna sección. |
| `frontend/src/app/features/users/users-admin.ts` | Coordina listados, formularios, confirmaciones, estado y permisos de presentación. |
| `frontend/src/app/features/users/users-admin.html` | Presenta tabla paginada, formularios Material, asignaciones, catálogos y mensajes. |
| `frontend/src/app/features/users/users-admin.scss` | Aplica los tokens y la adaptación de paneles, tabla y acciones. |
| `frontend/src/app/features/users/users-admin.spec.ts` | Verifica la visibilidad de acciones para una cuenta de solo lectura. |
| `frontend/src/app/app.routes.spec.ts` | Comprueba el bloqueo de la ruta al entrar por URL sin permiso RBAC. |
| `docs/security/autenticacion-jwt.md` | Actualiza la guía anterior para los dos modos de aprovisionamiento y la revocación al desactivar. |
| `docs/security/usuarios-rbac.md` | Documenta permisos, arranque, archivos y verificaciones de esta fase. |

Desde backend ejecuta `mvn.cmd -Pmysql-it verify` con Docker. Desde frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La verificación completó 16 pruebas de backend, 11 pruebas de Angular y el build de producción. En Chrome, con Spring Boot y MySQL aislado, se comprobó el aprovisionamiento del primer ADMIN, la creación de una cuenta y catálogos, ambas asignaciones, el cambio de estado y el bloqueo de la ruta para una cuenta sin permisos administrativos.
