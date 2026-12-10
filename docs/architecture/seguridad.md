# Seguridad y control de acceso

Spring Security valida la autenticación y aplica autorización en API y casos de uso. El navegador sirve la SPA y accede a la API desde el mismo origen HTTPS. Esta topología reduce la configuración CORS y permite restringir los endpoints de sesión al origen previsto, a cambio de coordinar despliegue y rutas del proxy.

## Sesión propuesta

- Inicio de sesión con cuenta personal, hash adaptativo y límites de intentos por cuenta y origen. Errores de acceso con mensaje genérico. Definir alta inicial y recuperación con responsables del piloto.
- JWT de acceso firmado de vida breve, inicialmente 5 minutos, mantenido en memoria y enviado como Bearer a la API. Validar algoritmo permitido, firma, emisor, audiencia, expiración y sesión. El token identifica usuario y sesión sin datos clínicos. Usar el soporte JWT de Spring Security de la versión gestionada por Spring Boot 3. [Validación JWT en Spring Security](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)
- Renovación con token opaco aleatorio, persistido como hash y entregado en cookie Secure, HttpOnly y SameSite=Strict con ruta limitada al grupo de sesión. Rotar en cada renovación, proteger login, renovación y salida con verificación de origen y defensa CSRF explícita. CSRF aprovecha credenciales que el navegador envía automáticamente. Coordinar renovaciones en paralelo y probar múltiples pestañas para evitar tratar una carrera legítima como reutilización maliciosa. [Protección CSRF en Spring Security](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
- Consultar sesión y cuenta activas y permisos vigentes al autorizar cada petición protegida. Al desactivar cuenta o cerrar sesión, revocar las sesiones correspondientes. Peticiones posteriores quedan denegadas aunque el JWT conserve vigencia. Definir cómo tratar operaciones ya iniciadas. La consulta añade latencia y dependencia de MySQL a cambio de revocación efectiva.
- Separar claves de firma y secretos de base de datos. Rotar claves con identificador y ventana de verificación acotada. Proteger la SPA frente a XSS mediante uso de plantillas, política CSP revisada y evitando insertar HTML sin sanitizar. Mantener tokens fuera de almacenamiento web, URLs y registros.

~~~mermaid
sequenceDiagram
  actor U as Personal
  participant A as Angular
  participant S as Spring Security
  participant D as Sesiones y permisos
  U->>A: Iniciar sesión
  A->>S: Credenciales por HTTPS
  S->>D: Verificar cuenta y crear sesión
  S-->>A: JWT de acceso y cookie de renovación
  A->>S: Solicitar expediente con Bearer
  S->>D: Verificar sesión y permisos vigentes
  S->>S: Evaluar alcance del expediente
  S-->>A: Datos permitidos o error público
~~~

## Autorización y trazabilidad

Denegar por defecto. Comprobar permisos de acción, alcance por registro y campos devueltos según la [matriz de roles](../05-roles-y-permisos.md). Ejemplo: farmacia ve las indicaciones requeridas para dispensar; el caso de uso de expediente comprueba si el veterinario tiene acceso por asignación. En listados y reportes aplicar el alcance antes de contar o paginar. Mantener separado el permiso para auditoría y exportación. Proteger la última cuenta administrativa mediante validación concurrente.

Los guards de Angular y la visibilidad de controles orientan la navegación. La API sigue siendo el punto de autorización. Auditar inicios, fallos relevantes, revocación, cambios de roles, acciones sensibles y denegaciones relevantes según la política acordada. Evitar enumeración de pacientes mediante respuestas genéricas cuando corresponda.

## Pruebas y pendientes

Probar JWT expirado, firma alterada y audiencia inválida; petición tras desactivar cuenta; acceso a otro expediente por ID; cambios concurrentes de roles; renovación desde varias pestañas y rechazo CSRF. Revisar tiempos absolutos y de inactividad, recuperación de cuenta, política de bloqueo, retención y tratamiento de accesos de urgencia.
