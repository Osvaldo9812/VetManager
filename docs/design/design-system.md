# Sistema de diseño · VetManager

La identidad combina azul noche para orientar, verde petróleo para actuar y superficies claras para leer. La primera captura inspira el contraste entre navegación y trabajo, la segunda la separación entre identidad e historial y la tercera la lectura de próximas citas. Las marcas, cifras y funciones ilustradas pertenecen a las referencias.

## Identidad

**VetManager**, con V y M mayúsculas. El símbolo propuesto es una huella geométrica con una V recortada en la almohadilla central. Construcción sobre una cuadrícula de 24 × 24, cuatro dedos redondeados arriba, almohadilla centrada abajo y margen interior de 2 px. Usar símbolo blanco sobre fondo petróleo en el acceso y en la barra compacta. En la barra expandida, añadir el nombre en blanco con 12 px de separación. Reservar un área libre de 8 px. Tamaño mínimo propuesto de 24 px para el símbolo. El nombre de la clínica aparece en el encabezado como contexto operativo.

## Paleta

| Uso | Fondo | Texto o trazo | Motivo |
| --- | --- | --- | --- |
| Navegación | #10233B | #FFFFFF | Ubicación estable en todas las pantallas. |
| Destino activo | #244560 | #FFFFFF | Añadir marca lateral y etiqueta, incluso con barra compacta. |
| Acción principal | #006B60 | #FFFFFF | Reservar para la acción principal del contexto. |
| Lienzo y tarjetas | #F3F6FA / #FFFFFF | #14253B | Separar contenido y entorno con bordes discretos. |
| Texto secundario | #FFFFFF | #475569 | Mantener legibles fechas y metadatos. |
| Borde de controles | #FFFFFF | #64748B | Distinguir los campos antes de enfocarlos. |
| Información | #DBEAFE | #1E3A8A | Cita confirmada o con llegada, siempre con etiqueta. |
| Éxito | #DCFCE7 | #14532D | Cita atendida u operación confirmada. |
| Advertencia | #FEF3C7 | #78350F | Stock bajo o diferencia de arqueo. |
| Error | #FEE2E2 | #7F1D1D | Conflicto o error que requiere resolver. |
| Neutral | #E2E8F0 | #334155 | Programada, cancelada o inasistencia con texto explícito. |

Para foco, proponer anillo de 2 px con separación de 2 px en #1D4ED8 sobre superficies claras y #93C5FD sobre azul noche. Verificar contraste de textos, foco y estados reales al implementar el tema.

## Tipografía y ritmo

Inter con respaldo de system-ui y sans-serif. Su escala separa navegación, títulos y datos sin recurrir a varias familias. Usar números tabulares en horas, saldos y totales para alinear cifras. Escala en tamaño/interlineado y peso: título 28/36 y 700, sección 20/28 y 650, cuerpo y campos 16/24 y 400, tablas 14/20 y 500, metadatos 13/20 y 400.

Usar múltiplos de 4 px. 4 para icono y etiqueta de estado, 8 para relaciones próximas, 12 para grupos de controles, 16 para relleno compacto, 24 entre secciones y 32 para separar bloques grandes. Radio de 8 px en controles y 12 px en tarjetas. Iconos de 20 o 24 px con nombre accesible cuando son interactivos. Objetivos táctiles de al menos 44 × 44 px. Usar sombra ligera en capas superpuestas y borde en tarjetas para reducir ruido.

## Adaptación por ancho disponible

| Ancho de ventana | Navegación y estructura |
| --- | --- |
| ≥ 1200 px | Sidebar de 240 px o rail de 72 px. Header de 64 px. Margen de 24 px y rejilla de 12 columnas. |
| 768–1199 px | Rail de 72 px. Header de 64 px. Margen de 16 px y rejilla de 8 columnas. |
| < 768 px | Menú superpuesto de hasta 280 px. Header de 56 px. Margen de 16 px y una columna de lectura. |

En escritorio, una ficha puede usar ocho columnas para el historial y cuatro para contexto. Apilar si el contenido pierde legibilidad con la barra abierta. Validar desde 320 px, con zoom y teclado. Ejemplo: en el móvil, Luna y su identificador quedan encima de sus consultas, y los controles del filtro pasan a una segunda fila.

**Revisión**. Aprobar símbolo y paleta, confirmar tipografía disponible y probar contraste y densidad con el personal. Los puntos de corte son propuestas de diseño.
