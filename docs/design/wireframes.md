# Wireframes de VetManager

Los bocetos representan jerarquía y orden de lectura. Los corchetes indican controles o regiones. Las medidas y colores se definen en el [sistema de diseño](design-system.md).

## Estructura, dashboard y adaptación

```text
┌ VetManager ───┬ Clínica Los Olivos        [Buscar] [Cuenta] ┐
│ [Contraer]    ├ Inicio                         Hoy · 4 nov ┤
│ ● Inicio      │ [Citas por estado] [Refuerzos] [Stock bajo] │
│   Agenda      │ Agenda de hoy              [Ver agenda]   │
│   Propietarios│ Hora    Mascota    Profesional    Estado   │
│   Mascotas    │ 10:00   Luna       Dra. Ruiz      Llegó    │
│   Operación   │ Pendientes autorizados                    │
└───────────────┴───────────────────────────────────────────┘
Móvil → [Menú] Clínica [Cuenta] / Inicio / Indicadores / Lista de citas
```

## Listas, fichas y formularios

```text
LISTA     Propietarios                                [Nuevo]
          [Buscar nombre o teléfono] [Limpiar filtros]
          Nombre         Contacto          Mascotas    Acción
          Ana Torres     Teléfono          2          [Ver]
          [Anterior] 1 de 4 [Siguiente]

FICHA     Propietarios / Ana Torres                   [Editar]
          [Contacto]            [Mascotas vinculadas]
          Teléfono, correo      Luna · M-0142         [Ver]

MASCOTA   Mascotas / Luna · M-0142               [Editar ficha]
          Especie · nacimiento estimado · Ana Torres
          [Resumen] [Expediente según permiso]
          Datos administrativos / responsable actual e historial

FORM      Editar mascota · M-0142
          [Nombre]       [Especie]
          [Responsable]  [Exacta | Estimada | Desconocida]
          [Fecha si corresponde]        [Cancelar] [Guardar]
```

En móvil, convertir filas en tarjetas, apilar contacto y mascotas y pasar los campos a una columna.

## Agenda y expediente

```text
AGENDA    [‹] [Hoy] [4 nov] [›] [Profesional]       [Nueva cita]
          [Horario | Lista]                       Zona clínica
          Hora      Dra. Ruiz        Dr. Vega
          10:00     Luna · Llegó      Disponible
          10:30     Disponible       Max · Confirmada
          Detalle → paciente · inicio/fin · estado · acciones válidas

EXPED.    Luna · M-0142 · Ana Torres            [Abrir consulta]
          [Todos] [Consultas] [Prevención] [Recetas]
          4 nov · Dra. Ruiz · Consulta cerrada     [Ver detalle]
            Evaluación · Plan                     [Enmendar]
          3 nov · Dra. Ruiz · Vacuna              [Ver lote]

CONSULTA  Luna · M-0142  [Borrador]
          [Motivo] [Mediciones] [Hallazgos]
          [Evaluación y diagnósticos] [Plan]
          [Vacuna] [Desparasitación] [Receta]
                                  [Guardar] [Cerrar consulta]
```

En móvil, agenda en lista agrupada por hora y profesional. Identidad de Luna permanece encima del contenido clínico y en el diálogo de cierre.

## Inventario, venta y caja

```text
INVENT.   [Buscar producto] [Bajo mínimo]            [Entrada]
          Producto           Utilizable   Mínimo      Estado
          Vacuna A           8 dosis      10 dosis    Bajo mínimo
          Detalle → [Lotes] [Movimientos] [Registrar ajuste]

VENTA     Venta pendiente · V-024                Turno abierto
          [Agregar producto o servicio]    Resumen
          Concepto · cantidad · precio     Total · moneda
          Lote / receta si corresponde     [Método único] [Cobrar]
          Resultado → pago confirmado · [Ver comprobante interno]

CAJA      Turno T-015 · Abierto                   [Cerrar turno]
          Fondo inicial · efectivo esperado · otros medios
          [Pagos y reembolsos] → [Contado] [Diferencia] [Motivo]
```

En móvil, el total va antes del botón de cobro y se mantienen visibles método y moneda. El cierre muestra la diferencia antes de confirmar.

## Gestión

```text
USUARIOS  [Buscar] [Rol] [Estado]                  [Nuevo usuario]
          Nombre       Roles          Estado       [Ver]
          Detalle → [Datos] [Roles predefinidos] [Auditoría autorizada]

CONFIG.   [Clínica] [Horarios] [Productos] [Servicios]
          [Nombre] [Zona horaria] [Moneda]           [Guardar]

REPORTES  [Citas | Cobros | Existencias] [Periodo]    [Aplicar]
          Totales / detalle conciliable / filtros activos
```

En móvil, presentar la sección activa con un selector si las pestañas desbordan. **Revisión**. Recorrer los bocetos con recepción, clínica y caja. Confirmar qué información debe verse antes de abrir cada detalle.
