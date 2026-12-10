# Arquitectura frontend Angular

Aplicación standalone con rutas por funcionalidad y carga diferida para áreas internas. El shell contiene sidebar, header y área de trabajo conforme a [navegación](../design/navegacion.md). Angular Material aporta controles base; tokens y estilos comunes materializan el [sistema de diseño](../design/design-system.md). Organizar por funcionalidad facilita encontrar pantalla, pruebas y acceso a datos en un mismo lugar. La carga diferida reduce el arranque y añade una carga inicial al entrar a cada área. [Guía de estilo de Angular](https://angular.dev/style-guide)

~~~mermaid
flowchart LR
  S["Shell y Router"] --> P["Página de Agenda"]
  P --> W["Componentes de agenda"]
  P --> F["Estado de Agenda"]
  F --> C["Cliente REST de Agenda"]
  C --> I["HttpClient e interceptores"]
  I --> A["API de VetManager"]
~~~

## Responsabilidades

| Capa | Función y costo |
| --- | --- |
| Shell | Navegación por perfil, foco y adaptación de barra. Centraliza el comportamiento, por lo que requiere probar estados de sesión y tamaños de pantalla. |
| Core | Sesión, guards, interceptores HTTP y tratamiento de errores inesperados. Limitar a capacidades globales para evitar acoplamiento. |
| Features | Páginas, componentes, formularios, estado y cliente de cada área. Una pantalla cruza áreas mediante navegación o contratos públicos pequeños. |
| Shared | UI accesible y genérica, como estado vacío y resumen de errores. Generalizar cuando dos usos reales compartan comportamiento. |
| Tema | Tokens de marca y semánticos. Reduce divergencias y obliga a probar estados Material, contraste y foco. |

Usar formularios reactivos tipados para altas y flujos con campos condicionales. Usar signals para estado local y derivado y RxJS para HTTP y flujos asíncronos. Los filtros y paginación compartibles viven en parámetros de ruta cuando no contienen datos personales. El estado de sesión vive en memoria. Añadir un almacén global de negocio solo si aparece coordinación que lo justifique. La mezcla de signals y observables requiere convenciones explícitas en el límite HTTP.

## Interacción y fallos

Los interceptores adjuntan credenciales solo a la API propia y normalizan Problem Details. Ante 401, una renovación coordinada por pestaña puede recuperar una lectura; si falla, pedir inicio de sesión. Las mutaciones sensibles se recuperan desde su flujo con la misma clave, incluidos cobros con resultado incierto. En 403 y 404 se muestra una salida segura. Un 409 de agenda conserva la captura, actualiza disponibilidad y devuelve el foco al horario. Un 422 asigna errores a campos; un fallo de red se distingue de un rechazo de negocio.

Ejemplo: recepción abre Agenda, filtra por profesional y elige la hora de Luna. La página conserva el borrador si el horario se ocupa. El formulario comprueba la forma de los datos y el servidor decide disponibilidad. Este reparto permite resolver el conflicto sin perder la identidad del paciente ni el motivo de cita.

## Pruebas y revisión

Probar componentes de tabla, etiquetas de estado, validación condicional y manejo del foco; simular 401, 409 y pérdida de respuesta. Ejecutar E2E con cuentas por rol. Elegir versión de Angular, Angular Material, Node y gestor de paquetes como conjunto compatible antes de inicializar el proyecto.
