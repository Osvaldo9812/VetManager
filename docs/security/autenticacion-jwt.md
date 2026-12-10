# Autenticación y seguridad JWT · Fase 10

VetManager usa sesiones revocables en MySQL y un JWT de acceso de corta duración. La SPA y la API comparten origen. Angular conserva el token de acceso y los datos de presentación de la cuenta en memoria. La contraseña se transmite para iniciar sesión y se verifica contra un hash BCrypt con costo 12.

~~~mermaid
sequenceDiagram
    participant A as Angular
    participant S as Spring Security y API
    participant M as MySQL
    A->>S: GET /auth/csrf
    S-->>A: Cookie CSRF y token en respuesta sin caché
    A->>S: POST /auth/login con credenciales y cabecera CSRF
    S->>M: Verificar cuenta activa y crear sesión
    S-->>A: Access JWT y cookie HttpOnly de renovación
    A->>S: GET /auth/me con Bearer
    S->>M: Verificar sesión, cuenta y permisos vigentes
    A->>S: POST /auth/refresh con cookie y CSRF
    S->>M: Bloquear sesión, consumir huella y guardar su reemplazo
    S-->>A: Nuevo JWT y nueva cookie
    A->>S: POST /auth/logout con cookie y CSRF
    S->>M: Revocar sesión
    S-->>A: 204 y eliminación de cookie
~~~

## Configuración y arranque

El perfil `mysql` habilita autenticación y aplica V2 sobre el esquema Flyway. Conserva las variables de la [guía MySQL](../../backend/docs/persistencia-mysql.md). Inyecta los secretos mediante un gestor de secretos o un entorno privado del proceso.

| Variable | Uso |
| --- | --- |
| `VET_JWT_KEY` | Obligatoria en perfil mysql. Clave aleatoria de al menos 32 bytes, codificada en Base64. |
| `VET_JWT_KEY_ID` | Identificador público de la clave actual. Valor predeterminado `current`. |
| `VET_JWT_PREVIOUS_KEY` y `VET_JWT_PREVIOUS_KEY_ID` | Par opcional de verificación durante rotación. Usar un identificador distinto y retirar la clave anterior al terminar la ventana de hasta cinco minutos. |
| `VET_AUTH_ALLOWED_ORIGINS` | Lista separada por comas de orígenes exactos, incluyendo esquema y puerto si aplica. Vacía por defecto. La SPA usa el mismo origen mediante proxy en desarrollo y en producción. |
| `VET_BOOTSTRAP_LOGIN` y `VET_BOOTSTRAP_PASSWORD` | En `auth-bootstrap`, crean el primer ADMIN desde Fase 11. Exige al menos 12 caracteres y un máximo de 72 bytes UTF-8. Si ya existe la cuenta, consulta el modo `rbac-bootstrap` de la [guía RBAC](usuarios-rbac.md). |

Ejemplo local en PowerShell 7. Configura primero las variables de MySQL y usa un esquema dedicado.

~~~powershell
$env:VET_JWT_KEY = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:VET_BOOTSTRAP_LOGIN = Read-Host 'Usuario inicial'
$env:VET_BOOTSTRAP_PASSWORD = Read-Host 'Contraseña inicial' -MaskInput
try {
    mvn.cmd '-Dspring-boot.run.profiles=mysql,auth-bootstrap' spring-boot:run
} finally {
    Remove-Item Env:VET_BOOTSTRAP_LOGIN,Env:VET_BOOTSTRAP_PASSWORD -ErrorAction SilentlyContinue
}
~~~

Una vez creada la cuenta, detén el proceso y arranca normalmente con `mvn.cmd '-Dspring-boot.run.profiles=mysql' spring-boot:run`. En otra terminal, desde frontend, ejecuta `npm.cmd start` y abre `http://localhost:4200/login`. Chrome admite cookies Secure en localhost. En despliegue usa HTTPS y un proxy con origen coherente. Conserva la clave entre reinicios si se desea validar JWT emitidos con esa clave. El arranque predeterminado sin mysql sigue disponible para salud y pruebas HTTP básicas.

Si TLS termina en el proxy y Spring recibe HTTP, declara el origen público HTTPS exacto en `VET_AUTH_ALLOWED_ORIGINS` o configura el procesamiento de cabeceras reenviadas únicamente detrás de un proxy confiable que sustituya las cabeceras del cliente. Mantén la API interna fuera del acceso directo en este último caso.

## Contrato y decisiones de seguridad

Todos los endpoints de sesión están bajo `/api/v1/auth`.

- `GET /csrf` entrega un token para enviar como `X-XSRF-TOKEN` en login, refresh y logout. Spring Security valida el valor junto a la cookie. El flujo de cookies requiere mismo sitio y está diseñado para mismo origen. CORS rechaza orígenes externos por defecto y admite únicamente los configurados.
- `POST /login` devuelve JWT, vencimiento e identidad. Las credenciales incorrectas y la cuenta inactiva comparten 401. Login aplica límites locales por cuenta y dirección de conexión. Detrás de un proxy esa dirección puede ser compartida. La limitación distribuida y el criterio de IP confiable requieren configuración del perímetro.
- `GET /me` devuelve la identidad de una sesión válida. La API comprueba firma HS256, emisor, audiencia, vencimiento, cuenta activa y sesión vigente. Carga permisos actuales desde MySQL. Las rutas futuras se cierran por defecto. Una sesión válida sin acceso recibe 403.
- `POST /refresh` usa un valor aleatorio de 256 bits en una cookie Secure, HttpOnly, SameSite=Strict y limitada a la ruta de autenticación. MySQL conserva su huella SHA-256. La transacción gira el valor una sola vez y conserva las huellas consumidas para detectar reuso. Reutilizar una huella consumida revoca toda la sesión, incluido su JWT vigente. Duraciones de referencia de cinco minutos para acceso, 30 minutos desde la última renovación y ocho horas de sesión absoluta.
- `POST /logout` revoca la sesión en MySQL y borra la cookie. Puede funcionar cuando el JWT ya expiró porque usa la cookie y CSRF. Angular limpia su estado tras el 204 y comunica el cierre a otras pestañas. Si el servidor no confirma el cierre, la interfaz indica que debe reintentarse.
- Angular usa Web Locks en navegadores compatibles para serializar cambios de sesión entre pestañas y comparte una única renovación en curso por pestaña. Sin Web Locks la coordinación se limita a la pestaña actual. Una respuesta de renovación perdida puede exigir iniciar sesión de nuevo. El interceptor repite una lectura como máximo una vez tras renovar y entrega al usuario los errores de operaciones de escritura para que el flujo decida cómo recuperarse.

El aprovisionamiento inicial queda separado del inicio de sesión normal. La [Fase 11](usuarios-rbac.md) agrega administración de usuarios, roles, permisos, auditoría administrativa y revocación al desactivar cuentas. Las huellas consumidas deben conservarse durante la vigencia de su sesión. Queda por acordar la limpieza de sesiones vencidas y la recuperación de contraseña.

## Archivos creados o modificados

Las rutas Java son relativas a `backend/src/main/java/com/vetmanager/security`.

| Archivo | Función |
| --- | --- |
| `backend/pom.xml` | Agrega Spring Security OAuth2 Resource Server para JWT. |
| `backend/src/main/resources/application-mysql.yml` | Vincula la lista de orígenes permitidos a configuración externa. |
| `backend/src/main/resources/db/migration/V2__create_auth_sessions.sql` | Crea sesiones y huellas de renovación con claves foráneas e índice único. |
| `AccessTokens.java` | Emite JWT y valida firma, clave, emisor, audiencia y tiempo. |
| `AuthSessionStore.java` | Ejecuta SQL parametrizado, bloquea filas y registra consumo y revocación en UTC. |
| `AuthService.java` | Verifica BCrypt, crea sesiones, rota tokens y reconstruye la identidad autorizada. |
| `AuthController.java` | Expone login, logout, refresh, CSRF y perfil. Gestiona cookies y respuestas sin caché. |
| `SecurityConfig.java` | Registra CORS, CSRF, autenticación Bearer, permisos y respuestas 401/403. |
| `LoginThrottle.java` | Limita intentos por cuenta y dirección de conexión con una ventana y memoria acotadas. |
| `BootstrapAccount.java` | Crea una cuenta inicial con hash únicamente si se activa el perfil de aprovisionamiento. |
| `backend/src/test/java/com/vetmanager/security/AuthenticationIT.java` | Pruebas MockMvc con MySQL real, cookies, CSRF, CORS, vencimiento, logout y reuso. |
| `backend/src/test/java/com/vetmanager/users/persistence/IdentityPersistenceIT.java` | Proporciona una clave de prueba generada en memoria para el perfil mysql. |
| `frontend/src/app/models/auth.ts` | Tipos para identidad y respuesta de acceso. |
| `frontend/src/app/core/session-store.ts` | Señales con el JWT y el usuario en memoria y comprobación local del vencimiento. |
| `frontend/src/app/core/api-interceptors.ts` | Adjunta el Bearer en la API propia y coordina renovación tras 401. |
| `frontend/src/app/services/auth-service.ts` | Orquesta credenciales, CSRF, rotación, recuperación y cierre de sesión. |
| `frontend/src/app/guards/session-guard.ts` y `app.routes.ts` | Protegen el shell y sus rutas, y redirigen a login conservando el destino. |
| `frontend/src/app/features/login/login.ts`, `login.html` y `login.scss` | Formulario Material, validación, estados y estilos responsivos de acceso. |
| `frontend/src/app/layout/shell.ts`, `shell.html` y `shell.scss` | Muestran la identidad de sesión y añaden el cierre desde el menú de perfil. |
| `frontend/src/app/app.routes.spec.ts`, `core/api-interceptors.spec.ts` y `services/auth-service.spec.ts` | Verifican guard, contrato HTTP, renovación y cierre de sesión. |
| `backend/README.md` y `frontend/README.md` | Enlazan la guía de arranque autenticado. |
| `backend/docs/persistencia-mysql.md` | Documenta el requisito de clave JWT y V2 al activar MySQL. |
| `docs/security/autenticacion-jwt.md` | Documenta la fase, los contratos y la operación local. |

Ejecuta `mvn.cmd -Pmysql-it verify` en backend con Docker disponible, y `npm.cmd test` y `npm.cmd run build` en frontend.

La verificación de esta fase completó 15 pruebas del backend, incluidas nueve de integración con MySQL 8.4, y nueve pruebas de Angular. El build de producción de Angular y el empaquetado Maven finalizaron correctamente. Flyway aplicó V1 y V2 en contenedores de prueba y mantuvo el aviso de compatibilidad para MySQL 8.4 descrito en la guía de persistencia.

En Chrome se probó el build con Spring Boot y MySQL reales, mediante un proxy local y credenciales desechables. Se comprobó rechazo de contraseña, acceso a la ruta original después del login, renovación al recargar, ausencia de tokens en el almacenamiento web y bloqueo después del logout. Para el entorno aislado de Windows se apuntaron `jdk.net.unixdomain.tmpdir` y `java.io.tmpdir` a una ruta corta escribible, lo que resolvió el fallo de loopback de Tomcat durante la prueba.

Referencias: [Spring Security y JWT](https://docs.spring.io/spring-security/reference/6.5/servlet/oauth2/resource-server/jwt.html) · [Prácticas de rotación y detección de reuso](https://www.rfc-editor.org/rfc/rfc9700.html)
