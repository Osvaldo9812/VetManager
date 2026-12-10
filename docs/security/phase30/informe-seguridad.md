# Fase 30 — Informe de seguridad

## Alcance y conclusión

Auditoría del código local hasta la fase 29 y de las correcciones de esta fase, realizada el 6 de noviembre de 2026. Se revisaron frontend, backend, migraciones, pruebas, configuración, documentos y dependencias resueltas. No se accedió a producción, infraestructura de nube, secretos del entorno ni datos reales. No existe historial Git disponible en este workspace para examinar filtraciones históricas.

**No constituye certificación, pentest externo ni dictamen de cumplimiento legal.** Las correcciones técnicas reducen riesgos concretos; el despliegue requiere resolver respaldo operativo, límites distribuidos, protección externa de auditoría y obligaciones de privacidad. La fase 31 no se inicia.

## Controles revisados

| Área | Evidencia y valoración |
|---|---|
| JWT | HS256 restringido, clave de al menos 32 bytes, kid conocido, firma, issuer, audience y exp; acceso máximo de cinco minutos. Nuevas pruebas de firma, algoritmo, audiencia, emisor, caducidad y rotación. Las claves simétricas sirven al monolito; no compartirlas con consumidores externos. |
| Refresh/sesiones | Token opaco aleatorio de 256 bits, huella SHA-256 en MySQL, rotación transaccional con bloqueo, revocación familiar por replay. Inactividad de renovación 30 minutos y sesión absoluta de ocho horas. Comprobación de cuenta/sesión y permisos actuales en cada petición. |
| Credenciales | BCrypt, límite de 72 bytes UTF-8, errores de login genéricos y hash ficticio para usuario inexistente. Secretos JWT/DB por entorno, nunca en Angular. Retirar perfiles de bootstrap y su contraseña después de aprovisionar. |
| Navegador | Access token en memoria; refresh Secure/HttpOnly/SameSite Strict/ruta auth. Interceptor limita Bearer al API del mismo origen y no repite escrituras al renovar. Logout ahora limpia memoria incluso ante error de red; la revocación remota no puede garantizarse sin respuesta del servidor. |
| RBAC | Denegación por defecto, permisos por endpoint, control de alcance en servicios/repositorios clínicos y por sucursal. RbacService limita delegación, protege ADMIN y evita eliminar al último administrador activo. AUDIT_READ es un permiso global sensible, no debe delegarse a personal ordinario. |
| CSRF/CORS | CSRF explícito para login/refresh/logout, credenciales de negocio mediante Bearer. Lista exacta de orígenes y métodos; sin wildcard con credenciales. Las respuestas CORS y CSRF se ejecutan dentro de la auditoría técnica. |
| SQL/entradas | Parámetros enlazados JPA/JdbcClient; concatenaciones revisadas corresponden a nombres de tabla/columna elegidos por el servidor o fragmentos constantes. Bean Validation se complementa con límites del parser HTTP. No se encontró una concatenación de valor de entrada directamente al SQL en los caminos revisados. |
| XSS | Plantillas Angular, sin bypassSecurityTrust/innerHTML en la búsqueda revisada. Build productivo con CSP automática por hashes, sin unsafe-eval. Angular incluye un fallback unsafe-inline que navegadores CSP3 ignoran al aplicar hashes/strict-dynamic; no se afirma la misma protección en navegadores antiguos. |
| Documentos | Descarga autenticada con permisos y alcance por paciente, nombres controlados, tamaño y firma/extensión PDF/PNG/JPEG; adjuntos clínicos como attachment, fotografías normalizadas y no-store. Una firma válida no demuestra ausencia de malware: antivirus/cuarentena pendientes. |
| Logs y caché | Excepciones públicas sin SQL/stack ni valores rechazados; se suprime el logger Hibernate que puede revelar claves duplicadas personales. API mysql con no-store. CSP de API fuera de dev; Swagger dev conserva su funcionalidad. |
| Auditoría | Se conservan historiales de negocio y se añade seguridad_evento para accesos/denegaciones HTTP, con IP de conexión y sin cuerpos/URLs arbitrarias. Ver política: no es un registro inviolable frente a un DBA. |
| Dependencias | npm audit y OSV Maven antes/después, versiones parcheadas dentro del stack. Ver informe de correcciones y JSON. Un aviso por versión no demuestra que la función vulnerable esté alcanzable. |
| Respaldos | Ensayo MySQL aislado con dump, AES-256-GCM, alteración rechazada y restauración en otra base. No demuestra RPO/RTO del alojamiento real ni entrega un servicio de backups productivo. |

## Fronteras y decisiones de despliegue

Angular → proxy HTTPS → Spring Boot → MySQL/almacenamiento. El proxy debe impedir acceso directo al backend, limitar conexiones/cuerpo/tiempo y aplicar límites distribuidos. Se fija forward-headers-strategy=none: no confiar en X-Forwarded-For del cliente. Detrás de un proxy se registrará su IP y se compartirán cuotas; configurar IP real solo con una cadena de proxies confiables y acceso de red restringido.

En el origen de la SPA aplicar X-Frame-Options DENY, nosniff, Referrer-Policy no-referrer, Permissions-Policy restrictiva y CSP con frame-ancestors none/form-action self, además de la meta CSP generada por Angular. HSTS y redirección HTTP→HTTPS corresponden al terminador TLS. No sustituir la política por unsafe-eval ni servir el build sin su meta CSP. Los headers del backend no protegen automáticamente el HTML servido por otro proceso. El servidor E2E reproduce los headers de aislamiento del frontend; no es un servidor productivo.

Separar usuario migrador de usuario de ejecución. application-mysql admite VET_FLYWAY_* con fallback de desarrollo. En producción ejecutar migraciones con credenciales temporales en un trabajo separado, iniciar aplicación con Flyway deshabilitado y permisos DML mínimos; no inyectar el secreto migrador al proceso público. MySQL requiere red privada, TLS y cifrado de disco respaldado por gestión de claves: no se verificó su despliegue.

## Entregables

Matriz: matriz-riesgos.md. Hallazgos y parches: vulnerabilidades-y-correcciones.md. Evidencia: pruebas-seguridad.md y resultados.json. Políticas: politica-auditoria.md, politica-respaldos.md. Marco mexicano: privacidad-mexico.md. Explicación de archivos: archivos-modificados.md. Las limitaciones operativas son decisiones pendientes, no cumplimiento asumido.
