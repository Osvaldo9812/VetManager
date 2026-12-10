# Componentes UI

Los nombres Angular Material sirven como referencia de diseño. Los patrones de agenda y expediente componen varios elementos. Cada acción visible depende del perfil y del registro según [Fase 1](../05-roles-y-permisos.md).

| Componente | Referencia | Uso y decisión |
| --- | --- | --- |
| Estructura y destinos | MatSidenav, MatNavList, MatIcon, MatTooltip | Un mismo orden en sidebar abierto, rail y menú móvil. Iconos con nombre y ayuda visible en foco en el rail. |
| Header y cuenta | MatToolbar, MatButton, MatMenu | Contexto de clínica, control de navegación y cuenta. En móvil, mostrar nombre corto y reservar el título de pantalla para el contenido. |
| Acciones | MatButton, MatIconButton | Botón relleno para la acción principal, contorno para alternativas y texto para acciones menores. Etiquetas concretas como «Cerrar consulta». |
| Indicador y estado | MatCard, MatChip | Cifra, periodo y enlace al detalle autorizado. Estado con texto y color. Chips informativos sin comportamiento de botón. |
| Listado | MatTable, MatSort, MatPaginator | Encabezados legibles, orden anunciado y paginación con total. Importes y cantidades a la derecha. En móvil, listas etiquetadas con identidad, estado y acceso al detalle. |
| Filtro y búsqueda | MatFormField, MatInput, MatSelect, MatAutocomplete | Buscar mascotas por nombre y responsable. Mostrar ID y responsable en resultados para distinguir homónimos. Mostrar filtros aplicados y «Limpiar filtros». |
| Formularios | MatFormField, MatInput, MatSelect, MatRadioButton, MatDatepicker | Etiquetas persistentes, unidad junto al valor y ayuda antes del error. Elegir fecha de nacimiento exacta, estimada o desconocida. |
| Pestañas y cronología | MatTabs, MatList, MatExpansionPanel | Pestañas para secciones hermanas y lista cronológica con fecha, autor y tipo. Expandir el detalle sin perder contexto. |
| Agenda | MatDatepicker, MatButtonToggle, MatChip | Día y profesional como filtros; franjas con horas y estados legibles. Lista equivalente para teclado y ancho compacto. |
| Confirmación | MatDialog | Mostrar entidad afectada, consecuencia y motivo si aplica. Foco inicial seguro en acciones sensibles, retorno al control al cerrar. En móvil, usar presentación amplia. |
| Progreso y resultado | MatProgressBar, MatSnackBar, MatCard | Mostrar carga con región anunciada. Confirmación breve para guardar datos; comprobante, conflicto y pérdida de conexión permanecen en pantalla. |
| Estado vacío | MatCard y acciones | Distinguir lista vacía, filtros sin coincidencias y error. Ejemplo «Sin citas para el día y profesional seleccionados», con acceso a cambiar filtro o crear cita según permisos. |

## Comportamiento común

- Al enviar, indicar «Guardando…» y bloquear envíos repetidos. Con errores, conservar los datos, mostrar el resumen y llevar el foco al primer campo inválido. Ejemplo «Selecciona un lote vigente» junto al lote.
- Aplicar validación al salir del campo o enviar. Mantener orden de foco visual. En una capa modal, permitir Escape cuando sea seguro y evitar pérdida silenciosa del borrador.
- Acompañar los mensajes críticos con explicación y siguiente paso. Un cobro de resultado incierto muestra el estado pendiente de confirmar y permite recuperar el mismo intento.
- En tablas, ofrecer nombre accesible para acciones por fila, como «Ver a Luna, M-0142». En móvil, mantener los datos secundarios en el detalle. Conservar filtros al volver al listado.

**Revisión**. Probar con teclado el alta y la cancelación de citas, la selección entre mascotas homónimas y la recuperación de un intento de cobro.
