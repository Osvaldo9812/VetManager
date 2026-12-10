# Persistencia MySQL · VetManager

La Fase 7 activa la persistencia con el perfil Spring `mysql`. El perfil predeterminado conserva el arranque HTTP de la Fase 6. Para habilitar Swagger en desarrollo junto con MySQL, activa `mysql,dev`. El endpoint de salud de la Fase 6 indica que responde el proceso HTTP.

Desde la Fase 10, el perfil `mysql` también requiere `VET_JWT_KEY` y aplica la migración de sesiones V2. Configura la clave según la [guía JWT](../../docs/security/autenticacion-jwt.md) antes de arrancar.

## Conexión local en Windows

1. Prepara un esquema nuevo y dedicado, por ejemplo `vetmanager_dev`, en MySQL 8.4 LTS. Usa `utf8mb4` y `utf8mb4_0900_ai_ci`. Solicita a administración una cuenta limitada a ese esquema con permisos de conexión, lectura y escritura y el DDL requerido para migrar. Para producción, planifica una cuenta de migración separada de la cuenta de aplicación.
2. En PowerShell, desde `backend`, con Java 21 y Maven disponibles, define las variables de esa terminal. Usa el host, puerto y nombre del esquema que hayas preparado. La URL de ejemplo es para el equipo local. Para conexiones remotas configura Connector/J con `sslMode=VERIFY_IDENTITY` y la confianza TLS correspondiente.

~~~powershell
$env:VET_DB_URL = 'jdbc:mysql://127.0.0.1:3306/vetmanager_dev'
$env:VET_DB_USER = Read-Host 'Usuario MySQL de desarrollo'
$env:VET_DB_PASSWORD = Read-Host 'Contraseña MySQL' -MaskInput
try {
    mvn.cmd '-Dspring-boot.run.profiles=mysql,dev' spring-boot:run
} finally {
    Remove-Item Env:VET_DB_PASSWORD -ErrorAction SilentlyContinue
}
~~~

`-MaskInput` requiere PowerShell 7. Para otros shells, inyecta la contraseña desde el gestor de secretos o desde la configuración privada de ejecución del IDE. El valor llega al proceso hijo mediante el entorno. Evita persistirlo en scripts, archivos del repositorio y configuraciones del IDE compartidas. La contraseña de conexión de MySQL y el hash de contraseña de una cuenta de VetManager cumplen funciones distintas.

Spring Boot construye un pool HikariCP a partir de las variables. Connector/J traduce las operaciones JDBC a comunicación con MySQL. Las sesiones del pool usan UTC y Hibernate usa UTC al vincular valores JDBC con zona. Flyway migra el esquema al arrancar y luego Hibernate valida el mapeo con `ddl-auto: validate`. Si un esquema existente carece de historial Flyway, la configuración exige una revisión explícita antes de adoptarlo. La migración no crea esquemas, no aplica baseline automático y no permite `clean`. El DDL de MySQL puede confirmar por sentencia, por lo que un fallo parcial requiere inspeccionar el esquema y el historial antes de volver a intentar. [Propiedades de Spring Boot](https://docs.spring.io/spring-boot/3.5/appendix/application-properties/) · [Flyway y MySQL](https://documentation.red-gate.com/flyway/reference/database-driver-reference/mysql)

## JPA y Hibernate

JPA define el contrato de mapeo entre objetos Java y datos relacionales. Una clase con `@Entity` identifica su tabla y su clave primaria. Hibernate implementa JPA, administra el contexto de persistencia y convierte cambios a SQL al sincronizar la transacción. Spring Data JPA implementa los repositorios y deriva consultas como `findByLogin` a partir del nombre del método. Cargar una cuenta y sus relaciones diferidas debe ocurrir dentro de la transacción del caso de uso. La opción Open Session in View permanece desactivada.

## Migración y relaciones

`V1__create_identity_tables.sql` crea cinco tablas vacías siguiendo el [modelo de datos](../../docs/database/modelo-logico.md). Flyway registra la versión y su checksum en `flyway_schema_history`. Una vez aplicada V1, versiona cambios posteriores en V2, V3 y sucesivas.

| Tabla | Responsabilidad |
| --- | --- |
| `usuario` | Cuenta con login único, nombre, hash BCrypt y fecha opcional de desactivación. |
| `rol` | Catálogo de roles con código único. |
| `permiso` | Catálogo de permisos con código único. |
| `usuario_rol` | Relación N:M entre cuenta y rol. El par de claves es único. |
| `rol_permiso` | Relación N:M entre rol y permiso. El par de claves es único. |

Las entidades dueñas son `UserAccount` y `Role`. Hibernate escribe los pares en las tablas puente y MySQL aplica las claves foráneas. Los vínculos usan carga diferida y carecen de cascada de borrado. Las columnas de auditoría existen desde V1 y la base completa sus fechas. Los actores quedan opcionales hasta que exista un caso de uso con identidad autenticada. V1 no instala cuentas, roles o permisos de ejemplo. La escritura de una cuenta requiere un hash BCrypt. El encoder de Spring Security calcula el hash con sal y compara el candidato con el hash persistido. La autenticación se integra en la fase correspondiente.

## Pruebas

~~~powershell
mvn.cmd verify
mvn.cmd -Pmysql-it verify
~~~

El primer comando ejecuta las pruebas HTTP con el perfil predeterminado. El segundo añade las pruebas de integración en un MySQL 8.4 desechable de Testcontainers. Requiere motor Docker en ejecución y acceso al registro si falta la imagen. Usa un puerto asignado por Docker y credenciales aleatorias de prueba. Verifica conexión y UTC, historial de V1, persistencia y relectura en transacciones distintas, hash almacenado y rechazo de duplicados y relaciones huérfanas. El contenedor queda separado de cualquier MySQL existente.

La ejecución de Fase 7 completó seis pruebas HTTP y tres de integración contra MySQL 8.4.13. Flyway aplicó V1 y Hibernate validó el esquema. La versión de Flyway gestionada por Spring Boot emitió un aviso de compatibilidad para MySQL 8.4. El resultado confirma este recorrido en la versión probada. Antes de producción, revisa el soporte de la combinación y repite las pruebas con las versiones de despliegue fijadas.

## Archivos de la fase

- `pom.xml` incorpora Connector/J, Flyway y el módulo MySQL. El perfil Maven `mysql-it` ejecuta las pruebas de integración con Failsafe.
- `application.yml` conserva el arranque HTTP y fija validación del esquema. `application-mysql.yml` configura el datasource, UTC y Flyway.
- `db/migration/V1__create_identity_tables.sql` contiene la migración de identidad.
- `users/persistence/UserAccount.java`, `Role.java` y `Permission.java` mapean las tablas principales. Sus tres repositorios permiten persistir y consultar por login o código.
- `users/package-info.java` declara el límite del módulo de identidad.
- `security/PasswordConfig.java` registra el codificador BCrypt.
- `IdentityPersistenceIT.java` comprueba migración y persistencia en MySQL.
- El [README del backend](../README.md) enlaza esta guía.
