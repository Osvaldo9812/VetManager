# Navegación y permisos visibles

Las rutas son nombres propuestos para el diseño. El sidebar agrupa destinos por tarea para que cada perfil encuentre su trabajo diario.

| Grupo | Destinos |
| --- | --- |
| Inicio | Dashboard · /inicio |
| Atención | Agenda · /agenda, Propietarios · /propietarios, Mascotas · /mascotas |
| Operación | Inventario · /inventario, Ventas · /ventas, Caja · /caja |
| Gestión | Reportes · /reportes, Usuarios · /usuarios, Configuración · /configuracion |

El expediente cuelga de /mascotas/:id/expediente. Consultas, diagnósticos, prevención y recetas se abren desde el paciente o una cita autorizada. Farmacia entra a ventas con los datos de dispensación pertinentes. Los detalles de propietario, producto, venta y turno conservan su enlace identificable. La barra activa marca el destino padre también en sus fichas.

## Estructura

- **Sidebar expandido**. Marca, control «Contraer navegación», grupos, iconos y etiquetas. Indicador activo con marca lateral. En rail, conservar el orden y ofrecer «Expandir navegación» y etiquetas al enfocar.
- **Móvil**. Botón «Abrir navegación» en header. Menú superpuesto con fondo atenuado, foco contenido y retorno al botón al cerrarse. Elegir destino cierra el menú.
- **Header**. Nombre de clínica, acceso contextual a búsqueda de propietarios o mascotas según rol y menú de cuenta con identificación y salida. El título y la acción principal van dentro de cada pantalla para que el header se mantenga estable.
- **Rutas profundas**. Usar migas de pan en fichas, por ejemplo «Mascotas / Luna M-0142 / Expediente». Al volver, recuperar página y filtros. Proteger borradores con confirmación de salida.

## Entrada habitual por perfil

Recepción va de Agenda a Propietarios y Mascotas. Veterinaria va de Agenda o Mascotas al expediente autorizado. Auxiliar abre la consulta activa asignada para capturar mediciones. Farmacia entra a Inventario y a la preparación de líneas permitidas. Caja abre su turno y pasa a Ventas. Dirección usa Reportes y el detalle financiero autorizado. Administración entra a Usuarios y Configuración. Inicio muestra solo los indicadores autorizados para cada cuenta.

Filtrar destinos y campos según los permisos efectivos. En enlaces directos sin acceso, ofrecer «Volver al inicio» con un mensaje genérico y sin revelar datos del registro. Si una acción permitida está bloqueada por el estado, explicar el motivo en la pantalla, por ejemplo «Abre un turno para cobrar».

**Revisión**. Validar nombres de grupos, destino inicial y visibilidad para personas con varios roles usando la [matriz aprobada](../05-roles-y-permisos.md).
