# Frontend de VetManager · Fase 8

Base Angular standalone, TypeScript estricto, Angular Material, RxJS y SCSS. Usa las rutas y el tema de [diseño](../docs/design/navegacion.md) y la [arquitectura frontend](../docs/architecture/frontend.md).

La [guía de layout y dashboard](docs/layout-dashboard.md) documenta los componentes y cambios de la Fase 9.

## Versiones y comandos

Angular 21.2.26, CLI y builder 21.2.29, Material y CDK 21.2.14, TypeScript 5.9.x, RxJS 7.8.2 y Vitest 4.0.18. La matriz de Angular 21.2 admite Node 22 desde 22.12 y Node 24, con TypeScript desde 5.9 y por debajo de 6. Se usó Node 22.20.0 y npm 10.9.3 disponibles en el equipo. Node 24 LTS sigue siendo la referencia de la guía de instalación. Material y CDK comparten el mismo parche y se verificaron sus dependencias en el registro npm. [Compatibilidad Angular](https://angular.dev/reference/versions) · [Pruebas Angular](https://angular.dev/guide/testing)

Desde esta carpeta en Windows:

~~~powershell
npm.cmd install
npm.cmd test
npm.cmd run build
npm.cmd run build -- --configuration development
npm.cmd start
~~~

Para reproducir exactamente el lockfile usa `npm.cmd ci`. El servidor local se abre en [localhost:4200](http://localhost:4200). El proxy de desarrollo envía `/api/**` al backend local en el puerto 8080. Inicio consulta `GET /api/v1/health` y muestra disponibilidad y reintento manual. El build de producción se genera en `dist/vetmanager-frontend/browser`. Al desplegar, el servidor debe entregar `index.html` para rutas del frontend y enrutar `/api` al backend antes de aplicar esa regla.

La verificación de Fase 8 pasó cinco pruebas y compiló los dos entornos. En el entorno restringido de verificación, Vitest necesitó que TEMP y TMP apuntaran a una carpeta escribible dentro de `.angular` para poder renombrar su caché temporal. Las pruebas HTTP usan transporte simulado.

La navegación es una vista previa de los destinos aprobados, protegida por sesión. Configura el backend y una cuenta con la [guía de autenticación JWT](../docs/security/autenticacion-jwt.md). El backend conserva la autoridad sobre los permisos y datos.

## Conceptos

- **Componente.** Unidad de interfaz que vincula una plantilla con comportamiento y estilos. `Dashboard` representa el estado de salud y `StatusLabel` lo presenta con texto y color. Los componentes standalone declaran sus dependencias en `imports`.
- **Servicio.** Clase reutilizable que concentra una operación. `HealthService` conoce el contrato de salud y deja a la página decidir cómo mostrar el resultado.
- **Routing.** El router asocia una URL con una pantalla. `loadComponent` solicita el componente cuando se visita la ruta. Un guard devuelve acceso o una redirección. En producción, el servidor debe permitir recargar una ruta profunda.
- **Inyección de dependencias.** Angular resuelve instancias por su clase o por un token. Por ejemplo, `HealthService` obtiene `HttpClient` y `API_BASE_URL` con `inject()`. Las pruebas sustituyen el transporte mediante proveedores de prueba.
- **Observable.** Flujo que puede emitir valores, errores y finalización. La petición de salud se ejecuta al suscribirse. `switchMap` mantiene la consulta más reciente y `AsyncPipe` administra la suscripción de la vista.
- **Interfaz TypeScript.** Describe la forma esperada de un dato en compilación. `HealthResponse` tipa el éxito y `ApiFailure` el error normalizado. Los tipos desaparecen al compilar; el interceptor comprueba en ejecución la forma de las extensiones de error.

## Archivos creados

| Archivo | Función |
| --- | --- |
| `README.md` | Guía de uso y registro de archivos. |
| `.gitignore` | Excluye dependencias, cachés y resultados de compilación. |
| `package.json` | Declara dependencias y scripts de instalación, pruebas y build. |
| `package-lock.json` | Fija el árbol instalado por npm. |
| `angular.json` | Define builders, Vitest, recursos públicos, SCSS y configuraciones de build y servidor. |
| `tsconfig.json` | Configuración estricta compartida de TypeScript y plantillas Angular. |
| `tsconfig.app.json` | Delimita los archivos de la aplicación. |
| `tsconfig.spec.json` | Delimita las pruebas y sus tipos. |
| `proxy.conf.json` | Redirige las solicitudes locales de API al backend. |
| `public/icons.svg` | Símbolo de VetManager e iconos locales de navegación. |
| `src/index.html` | Documento en español y punto de montaje del frontend. |
| `src/main.ts` | Arranca la aplicación standalone. |
| `src/styles.scss` | Tema Material y estilos base de texto y foco. Sirve Inter variable localmente con fuentes del sistema como respaldo. |
| `src/styles/_tokens.scss` | Paleta, espaciado y radios compartidos. |
| `src/environments/environment.ts` | Configuración de producción con API de mismo origen. |
| `src/environments/environment.development.ts` | Configuración de desarrollo que usa la misma ruta relativa mediante el proxy. |
| `src/app/app.ts` | Componente raíz que hospeda el router. |
| `src/app/app.config.ts` | Registra router, HttpClient, interceptores y manejo de errores globales. |
| `src/app/app.routes.ts` | Define las rutas diferidas, el guard y el destino para URLs desconocidas. |
| `src/app/app.routes.spec.ts` | Verifica navegación de agenda y redirección de expediente sin sesión. |
| `src/app/core/api-base-url.ts` | Expone la ruta de API mediante un token inyectable. |
| `src/app/core/session-store.ts` | Guarda un token de acceso en memoria para futura integración. |
| `src/app/core/app-error-handler.ts` | Señala fallos inesperados al shell con un mensaje genérico. |
| `src/app/core/api-interceptors.ts` | Restringe el envío del token al origen y prefijo propios. Normaliza Problem Details sin reintentos automáticos. |
| `src/app/core/api-interceptors.spec.ts` | Comprueba salud, aislamiento de credenciales y errores 422 con correlación. |
| `src/app/models/api.ts` | Define interfaces HTTP reutilizables. |
| `src/app/services/health-service.ts` | Expone la consulta observable de salud. |
| `src/app/guards/session-guard.ts` | Redirige la ruta reservada de expediente cuando falta el token. |
| `src/app/layout/navigation.ts` | Describe grupos, etiquetas, rutas e iconos. |
| `src/app/layout/shell.ts` | Maneja el estado responsivo y la navegación. |
| `src/app/layout/shell.html` | Renderiza el header, sidebar, aviso global y contenido. |
| `src/app/layout/shell.scss` | Aplica rail, menú móvil, estado activo y tamaños de la barra. |
| `src/app/shared/empty-state.ts` | Tarjeta reutilizable para estados sin contenido operativo. |
| `src/app/shared/status-label.ts` | Etiqueta de estado con texto y tono semántico. |
| `src/app/features/dashboard/dashboard.ts` | Coordina la consulta de salud y el reintento manual. |
| `src/app/features/dashboard/dashboard.html` | Muestra estado y accesos principales. |
| `src/app/features/dashboard/dashboard.scss` | Adapta la distribución de tarjetas al ancho. |
| `src/app/features/placeholder/placeholder.ts` | Presenta destinos reservados y estados de navegación. |

Los archivos de entorno se compilan en el navegador y solo contienen valores públicos.


## Fase 26 · Reportes y varias sucursales

Implementados reportes administrativos con filtros autorizados por sucursal, tablas, gráficas, Excel/PDF e impresión. V18 conserva datos anteriores en Clínica original y separa stock, ventas, caja y compras por sede. Revisar [funcionamiento y archivos](../docs/modules/reportes-y-estadisticas.md), [arquitectura de sucursales](../docs/architecture/sucursales-y-reportes.md) y [verificación](../docs/setup/verificacion-fase-26.md). Iniciar sesión de nuevo para obtener los nuevos permisos. No se ha iniciado la Fase 27.


## Fase 27 · Notificaciones y recordatorios

Bandeja interna real, reglas/plantillas por sucursal, generación asíncrona en MySQL, correo SMTP con controles explícitos y contrato de WhatsApp desactivado. Worker automático y envíos externos comienzan en false; no se enviaron mensajes reales. [Funcionamiento y archivos](../docs/modules/notificaciones-y-recordatorios.md) · [Configuración y pruebas](../docs/setup/notificaciones.md). La Fase 28 requiere autorización.


## Fase 28 · Validaciones y reglas de negocio

Validaciones decimales compartidas en servicios/Bean Validation y formularios Angular; versiones/duplicados comunes, errores seguros, bloqueo de sucursal en apertura y restricciones aditivas V20. [Matriz](../docs/quality/matriz-reglas-negocio.md) · [Hallazgos y correcciones](../docs/quality/errores-y-correcciones.md) · [Detalle de archivos](../docs/quality/documentacion-tecnica.md) · [Casos y resultados](../docs/quality/casos-de-prueba.md). Ejecutar auditoría de solo lectura y respaldar antes de desplegar sobre datos existentes. No se inicia Fase 29.
