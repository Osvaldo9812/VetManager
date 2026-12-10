# Layout y dashboard · Fase 9

La interfaz aplica el [sistema de diseño aprobado](../../docs/design/design-system.md) y los [grupos de navegación](../../docs/design/navegacion.md). Usa azul noche en la navegación, verde petróleo en acciones y gráficas, superficies claras, Inter variable local y los tamaños de encabezado y espaciado establecidos. La fuente se sirve con el frontend.

## Componentes y comportamiento

| Componente | Uso |
| --- | --- |
| Layout principal | MatSidenav aloja la marca, los grupos y los destinos. En escritorio alterna 240 y 72 px. En tablet mantiene el rail de 72 px con etiquetas accesibles y tooltips. En móvil abre un panel de hasta 280 px y se cierra al navegar, con Escape o mediante el botón de cierre. |
| Header | MatToolbar muestra la clínica de demostración, el botón de notificaciones y el perfil. Conserva 64 px en escritorio y tablet y 56 px en móvil. |
| Menú de perfil | MatMenu contiene el acceso a la ruta reservada de Configuración. El perfil de demostración se identifica también cuando en móvil solo se muestran las iniciales. |
| Notificaciones | MatDialog muestra un contador y dos avisos de ejemplo. El diálogo tiene título, acción de cierre, foco contenido y retorno al botón. |
| Tarjetas | MatCard muestra citas del día, refuerzos pendientes y productos bajo mínimo. La pantalla identifica las cifras como demostración. |
| Gráficas | Una gráfica vertical compara citas por día y una horizontal compara estados. Las barras son decorativas para tecnologías de asistencia. Cada categoría y valor se leen como texto. |
| Próximas citas | MatTable usa encabezados de columna y un título accesible. En ancho estrecho la lista muestra hora, referencia, motivo, profesional y estado. El enlace abre la vista reservada de Agenda. |
| Actividad reciente | Lista cronológica de eventos simulados de agenda, prevención e inventario. |
| Estado técnico | El pie mantiene la comprobación de salud de la Fase 8 separada del contenido de demostración. |

Los ejemplos usan referencias como «Ejemplo 01» y «Profesional A». El diseño deja la búsqueda contextual, el perfil autenticado y los enlaces filtrados de los indicadores para la integración de identidad y datos de sus módulos.

## Archivos

| Archivo | Cambio |
| --- | --- |
| `src/app/layout/shell.ts` | Abre el diálogo de notificaciones y expone el contador. |
| `src/app/layout/shell.html` | Presenta perfil, notificaciones, cierre móvil y enlace de salto que conserva la ruta actual. |
| `src/app/layout/shell.scss` | Aplica dimensiones y adaptación a los nuevos controles del encabezado. |
| `src/app/layout/notification-center.ts` | Declara el diálogo Material y los avisos de demostración. |
| `src/app/features/dashboard/dashboard.ts` | Vincula datos estáticos, gráficas y tabla con la vista. |
| `src/app/features/dashboard/dashboard.html` | Presenta indicadores, gráficas, tabla, lista móvil, actividad y estado de salud. |
| `src/app/features/dashboard/dashboard.scss` | Aplica las rejillas de 12 y 8 columnas y la columna móvil. Cambia a lista cuando el área de citas es estrecha. |
| `src/app/features/dashboard/dashboard-chart.ts` | Renderiza las dos orientaciones de gráficas sin una biblioteca adicional. |
| `src/app/features/dashboard/dashboard-demo.ts` | Centraliza indicadores, series, citas y actividad ficticios. |
| `src/app/shared/status-label.ts` | Incorpora la variante informativa aprobada. |
| `src/styles/_tokens.scss` | Declara los colores semánticos de información. |
| `src/styles.scss` | Integra Inter variable y la escala de títulos en el tema. |
| `public/icons.svg` | Añade iconos de campana y cierre. |
| `package.json` y `package-lock.json` | Fijan Fontsource Inter variable 5.3.0. |
| `README.md` | Enlaza esta guía y actualiza la descripción del tema. |
| `docs/layout-dashboard.md` | Describe componentes, decisiones y comprobaciones de la fase. |

La tabla conserva una estructura nativa con encabezados y nombre accesible. [Referencia de tablas accesibles de W3C](https://www.w3.org/WAI/tutorials/tables/)

## Verificación

- Las cinco pruebas Vitest y el build de producción terminaron correctamente.
- En Chrome se revisaron capturas y dimensiones a 1440, 768 y 320 px. Se verificaron los anchos de navegación de 240, 72 y 280 px, el encabezado de 64 y 56 px, el cambio de tabla a lista y la ausencia de desbordamiento horizontal.
- Se comprobó la navegación a Agenda y Configuración, la contracción en escritorio, Enter para abrir controles y Escape para cerrar panel y diálogo. Se verificó el retorno de foco y el enlace de salto al contenido en una ruta interna.
- Los pares de texto, estado y foco revisados tienen relaciones de contraste entre 6.42:1 y 15.84:1. Esta revisión básica cubre los controles y colores probados. La consulta de salud del recorrido en Chrome usó una respuesta local simulada.
