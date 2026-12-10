# Diccionario de datos

Cada tabla tiene PK id BIGINT UNSIGNED AUTO_INCREMENT. creado_en DATETIME(6) NOT NULL tiene valor inicial UTC y creado_por BIGINT UNSIGNED NULL referencia a usuario cuando se incluye. Las tablas editables indican **M** y añaden actualizado_en DATETIME(6) NOT NULL con actualización automática y actualizado_por BIGINT UNSIGNED NULL con FK a usuario. El actor puede ser nulo para bootstrap o procesos del sistema. auditoria_evento registra actor_id en su lugar. Los campos de esta lista son NOT NULL salvo que aparezca NULL o sean columnas generadas. MySQL crea índices de apoyo para FK cuando ningún índice existente cubre el prefijo.

## clinica · M

Configuración de sede.

| Campo | Tipo y nulabilidad |
| --- | --- |
| nombre | VARCHAR(255) NOT NULL |
| zona_horaria | VARCHAR(80) NOT NULL |
| moneda | CHAR(3) NOT NULL |
| activo | BOOLEAN NOT NULL |



## usuario · M

Cuenta personal y guardia de caja.

| Campo | Tipo y nulabilidad |
| --- | --- |
| login | VARCHAR(80) NOT NULL |
| nombre | VARCHAR(255) NOT NULL |
| password_hash | VARCHAR(255) NOT NULL |
| desactivado_en | DATETIME(6) NULL |


- UNIQUE `(login)`.

## rol

Perfil predefinido.

| Campo | Tipo y nulabilidad |
| --- | --- |
| codigo | VARCHAR(80) NOT NULL |


- UNIQUE `(codigo)`.

## permiso

Acción autorizable.

| Campo | Tipo y nulabilidad |
| --- | --- |
| codigo | VARCHAR(80) NOT NULL |


- UNIQUE `(codigo)`.

## usuario_rol

Asignación de perfiles.

| Campo | Tipo y nulabilidad |
| --- | --- |
| usuario_id | BIGINT UNSIGNED NOT NULL |
| rol_id | BIGINT UNSIGNED NOT NULL |

- FK (usuario_id) → usuario (id).
- FK (rol_id) → rol (id).
- UNIQUE `(usuario_id,rol_id)`.

## rol_permiso

Permisos de cada perfil.

| Campo | Tipo y nulabilidad |
| --- | --- |
| rol_id | BIGINT UNSIGNED NOT NULL |
| permiso_id | BIGINT UNSIGNED NOT NULL |

- FK (rol_id) → rol (id).
- FK (permiso_id) → permiso (id).
- UNIQUE `(rol_id,permiso_id)`.

## sesion · M

Sesión revocable de cuenta.

| Campo | Tipo y nulabilidad |
| --- | --- |
| usuario_id | BIGINT UNSIGNED NOT NULL |
| expira_en | DATETIME(6) NOT NULL |
| revocada_en | DATETIME(6) NULL |

- FK (usuario_id) → usuario (id).
- Índice `(usuario_id,revocada_en)`.

## token_renovacion · M

Huella y rotación de renovación.

| Campo | Tipo y nulabilidad |
| --- | --- |
| sesion_id | BIGINT UNSIGNED NOT NULL |
| huella | BINARY(32) NOT NULL |
| expira_en | DATETIME(6) NOT NULL |
| consumido_en | DATETIME(6) NULL |

- FK (sesion_id) → sesion (id).
- UNIQUE `(huella)`.

## veterinario · M

Perfil profesional y guardia de agenda.

| Campo | Tipo y nulabilidad |
| --- | --- |
| usuario_id | BIGINT UNSIGNED NOT NULL |
| registro_profesional | VARCHAR(80) NULL |
| activo | BOOLEAN NOT NULL |

- FK (usuario_id) → usuario (id).
- UNIQUE `(usuario_id)`.

## propietario · M

Contacto responsable.

| Campo | Tipo y nulabilidad |
| --- | --- |
| nombre | VARCHAR(255) NOT NULL |
| telefono | VARCHAR(80) NULL |
| correo | VARCHAR(255) NULL |
| archivado_en | DATETIME(6) NULL |


- Índice `(telefono)`.
- Índice `(nombre)`.

## especie · M

Catálogo de especies.

| Campo | Tipo y nulabilidad |
| --- | --- |
| nombre | VARCHAR(80) NOT NULL |
| activo | BOOLEAN NOT NULL |


- UNIQUE `(nombre)`.

## raza · M

Catálogo opcional por especie.

| Campo | Tipo y nulabilidad |
| --- | --- |
| especie_id | BIGINT UNSIGNED NOT NULL |
| nombre | VARCHAR(80) NOT NULL |
| activo | BOOLEAN NOT NULL |

- FK (especie_id) → especie (id).
- UNIQUE `(especie_id,nombre)`.
- UNIQUE `(id,especie_id)`.

## mascota · M

Identidad clínica y administrativa.

| Campo | Tipo y nulabilidad |
| --- | --- |
| codigo | VARCHAR(80) NOT NULL |
| nombre | VARCHAR(255) NOT NULL |
| especie_id | BIGINT UNSIGNED NOT NULL |
| raza_id | BIGINT UNSIGNED NULL |
| nacimiento | DATE NULL |
| precision_nacimiento | ENUM('EXACTA', 'ESTIMADA', 'DESCONOCIDA') NOT NULL |
| archivado_en | DATETIME(6) NULL |

- FK (especie_id) → especie (id).
- FK (raza_id, especie_id) → raza (id, especie_id).
- UNIQUE `(codigo)`.
- Índice `(nombre)`.
- CHECK `((precision_nacimiento = 'DESCONOCIDA') = (nacimiento IS NULL))`.

## responsabilidad · M

Historial de responsable principal.

| Campo | Tipo y nulabilidad |
| --- | --- |
| mascota_id | BIGINT UNSIGNED NOT NULL |
| propietario_id | BIGINT UNSIGNED NOT NULL |
| desde | DATETIME(6) NOT NULL |
| hasta | DATETIME(6) NULL |
| vigente | BIGINT UNSIGNED GENERATED ALWAYS AS (IF(hasta IS NULL, mascota_id, NULL)) STORED · admite NULL |

- FK (mascota_id) → mascota (id).
- FK (propietario_id) → propietario (id).
- UNIQUE `(vigente)`.
- Índice `(mascota_id,desde)`.
- Índice `(propietario_id,hasta)`.
- CHECK `(hasta IS NULL OR hasta > desde)`.

## expediente

Identidad del expediente longitudinal.

| Campo | Tipo y nulabilidad |
| --- | --- |
| mascota_id | BIGINT UNSIGNED NOT NULL |

- FK (mascota_id) → mascota (id).
- UNIQUE `(mascota_id)`.
- UNIQUE `(id,mascota_id)`.

## horario_veterinario · M

Disponibilidad semanal en hora local.

| Campo | Tipo y nulabilidad |
| --- | --- |
| veterinario_id | BIGINT UNSIGNED NOT NULL |
| dia | TINYINT UNSIGNED NOT NULL |
| inicio | TIME NOT NULL |
| fin | TIME NOT NULL |

- FK (veterinario_id) → veterinario (id).
- Índice `(veterinario_id,dia)`.
- CHECK `(dia BETWEEN 1 AND 7 AND fin > inicio)`.

## bloqueo_agenda

Excepción a disponibilidad.

| Campo | Tipo y nulabilidad |
| --- | --- |
| veterinario_id | BIGINT UNSIGNED NOT NULL |
| inicio | DATETIME(6) NOT NULL |
| fin | DATETIME(6) NOT NULL |
| motivo | VARCHAR(255) NOT NULL |

- FK (veterinario_id) → veterinario (id).
- Índice `(veterinario_id,inicio)`.
- CHECK `(fin > inicio)`.

## cita · M

Reserva por profesional.

| Campo | Tipo y nulabilidad |
| --- | --- |
| mascota_id | BIGINT UNSIGNED NOT NULL |
| veterinario_id | BIGINT UNSIGNED NOT NULL |
| inicio | DATETIME(6) NOT NULL |
| fin | DATETIME(6) NOT NULL |
| motivo | VARCHAR(255) NOT NULL |
| estado | ENUM('PROGRAMADA', 'CONFIRMADA', 'LLEGO', 'ATENDIDA', 'CANCELADA', 'INASISTENCIA') NOT NULL |

- FK (mascota_id) → mascota (id).
- FK (veterinario_id) → veterinario (id).
- UNIQUE `(id,mascota_id)`.
- Índice `(veterinario_id,estado,inicio,fin)`.
- Índice `(inicio,estado)`.
- CHECK `(fin > inicio)`.

## cita_evento

Cambios de franja y estado con evidencia.

| Campo | Tipo y nulabilidad |
| --- | --- |
| cita_id | BIGINT UNSIGNED NOT NULL |
| tipo | VARCHAR(80) NOT NULL |
| antes | JSON NULL |
| despues | JSON NOT NULL |
| motivo | VARCHAR(255) NULL |

- FK (cita_id) → cita (id).
- Índice `(cita_id,creado_en)`.

## consulta · M

Episodio clínico con cita opcional.

| Campo | Tipo y nulabilidad |
| --- | --- |
| expediente_id | BIGINT UNSIGNED NOT NULL |
| mascota_id | BIGINT UNSIGNED NOT NULL |
| cita_id | BIGINT UNSIGNED NULL |
| veterinario_id | BIGINT UNSIGNED NOT NULL |
| motivo | TEXT NOT NULL |
| hallazgos | TEXT NULL |
| evaluacion | TEXT NULL |
| plan | TEXT NULL |
| cerrado_en | DATETIME(6) NULL |

- FK (veterinario_id) → veterinario (id).
- FK (expediente_id, mascota_id) → expediente (id, mascota_id).
- FK (cita_id, mascota_id) → cita (id, mascota_id).
- UNIQUE `(cita_id)`.
- Índice `(expediente_id,creado_en)`.
- CHECK `(cerrado_en IS NULL OR (evaluacion IS NOT NULL AND plan IS NOT NULL))`.

## consulta_acceso · M

Asignación de personal a episodio.

| Campo | Tipo y nulabilidad |
| --- | --- |
| consulta_id | BIGINT UNSIGNED NOT NULL |
| usuario_id | BIGINT UNSIGNED NOT NULL |
| revocado_en | DATETIME(6) NULL |

- FK (consulta_id) → consulta (id).
- FK (usuario_id) → usuario (id).
- UNIQUE `(consulta_id,usuario_id)`.

## medicion

Captura clínica con unidad.

| Campo | Tipo y nulabilidad |
| --- | --- |
| consulta_id | BIGINT UNSIGNED NOT NULL |
| tipo | VARCHAR(80) NOT NULL |
| valor | DECIMAL(18,6) NOT NULL |
| unidad | VARCHAR(80) NOT NULL |
| medido_en | DATETIME(6) NOT NULL |

- FK (consulta_id) → consulta (id).
- Índice `(consulta_id,medido_en)`.

## diagnostico

Evaluación diagnóstica del episodio.

| Campo | Tipo y nulabilidad |
| --- | --- |
| consulta_id | BIGINT UNSIGNED NOT NULL |
| descripcion | TEXT NOT NULL |
| certeza | ENUM('PRESUNTIVO', 'CONFIRMADO') NOT NULL |

- FK (consulta_id) → consulta (id).

## enmienda

Corrección aditiva de consulta.

| Campo | Tipo y nulabilidad |
| --- | --- |
| consulta_id | BIGINT UNSIGNED NOT NULL |
| motivo | VARCHAR(255) NOT NULL |
| contenido | TEXT NOT NULL |

- FK (consulta_id) → consulta (id).
- Índice `(consulta_id,creado_en)`.

## producto · M

Catálogo y umbral en unidad base.

| Campo | Tipo y nulabilidad |
| --- | --- |
| sku | VARCHAR(80) NOT NULL |
| nombre | VARCHAR(255) NOT NULL |
| unidad | VARCHAR(80) NOT NULL |
| minimo | DECIMAL(18,6) NOT NULL |
| control_lote | BOOLEAN NOT NULL |
| requiere_receta | BOOLEAN NOT NULL |
| archivado_en | DATETIME(6) NULL |


- UNIQUE `(sku)`.
- Índice `(nombre)`.
- CHECK `(minimo >= 0)`.

## servicio · M

Concepto cobrable sin inventario.

| Campo | Tipo y nulabilidad |
| --- | --- |
| codigo | VARCHAR(80) NOT NULL |
| nombre | VARCHAR(255) NOT NULL |
| precio | DECIMAL(18,4) NOT NULL |
| archivado_en | DATETIME(6) NULL |


- UNIQUE `(codigo)`.
- CHECK `(precio >= 0)`.

## lote

Identidad de lote propio, externo o saldo sin lote comercial.

| Campo | Tipo y nulabilidad |
| --- | --- |
| producto_id | BIGINT UNSIGNED NOT NULL |
| codigo | VARCHAR(80) NOT NULL |
| caduca_en | DATE NULL |
| tipo | ENUM('PROPIO', 'EXTERNO', 'SIN_LOTE') NOT NULL |

- FK (producto_id) → producto (id).
- UNIQUE `(producto_id,tipo,codigo)`.
- UNIQUE `(id,producto_id)`.
- Índice `(caduca_en)`.
- CHECK `(tipo <> 'PROPIO' OR caduca_en IS NOT NULL)`.

## saldo_lote · M

Proyección transaccional de existencias.

| Campo | Tipo y nulabilidad |
| --- | --- |
| lote_id | BIGINT UNSIGNED NOT NULL |
| cantidad | DECIMAL(18,6) NOT NULL |

- FK (lote_id) → lote (id).
- UNIQUE `(lote_id)`.
- CHECK `(cantidad >= 0)`.

## aplicacion

Vacuna o desparasitación y seguimiento.

| Campo | Tipo y nulabilidad |
| --- | --- |
| consulta_id | BIGINT UNSIGNED NOT NULL |
| producto_id | BIGINT UNSIGNED NOT NULL |
| lote_id | BIGINT UNSIGNED NULL |
| veterinario_id | BIGINT UNSIGNED NOT NULL |
| tipo | ENUM('VACUNA', 'DESPARASITACION') NOT NULL |
| origen | ENUM('PROPIO', 'EXTERNO') NOT NULL |
| aplicado_en | DATETIME(6) NOT NULL |
| dosis | DECIMAL(18,6) NULL |
| unidad | VARCHAR(80) NULL |
| via | VARCHAR(80) NULL |
| proxima_fecha | DATE NULL |
| seguimiento_de_id | BIGINT UNSIGNED NULL |

- FK (consulta_id) → consulta (id).
- FK (producto_id) → producto (id).
- FK (veterinario_id) → veterinario (id).
- FK (seguimiento_de_id) → aplicacion (id).
- FK (lote_id, producto_id) → lote (id, producto_id).
- UNIQUE `(seguimiento_de_id)`.
- Índice `(tipo,proxima_fecha)`.
- CHECK `((tipo <> 'VACUNA' AND origen <> 'PROPIO') OR lote_id IS NOT NULL)`.
- CHECK `(tipo <> 'DESPARASITACION' OR (dosis IS NOT NULL AND dosis > 0 AND unidad IS NOT NULL AND via IS NOT NULL))`.

## receta

Identidad de prescripción por episodio.

| Campo | Tipo y nulabilidad |
| --- | --- |
| consulta_id | BIGINT UNSIGNED NOT NULL |

- FK (consulta_id) → consulta (id).

## receta_version

Instantánea emitida por prescriptor.

| Campo | Tipo y nulabilidad |
| --- | --- |
| receta_id | BIGINT UNSIGNED NOT NULL |
| numero | INT UNSIGNED NOT NULL |
| veterinario_id | BIGINT UNSIGNED NOT NULL |
| emitido_en | DATETIME(6) NOT NULL |
| motivo_cambio | VARCHAR(255) NULL |

- FK (receta_id) → receta (id).
- FK (veterinario_id) → veterinario (id).
- UNIQUE `(receta_id,numero)`.
- CHECK `(numero > 0)`.

## receta_indicacion

Medicamento e instrucciones de versión.

| Campo | Tipo y nulabilidad |
| --- | --- |
| version_id | BIGINT UNSIGNED NOT NULL |
| producto_id | BIGINT UNSIGNED NULL |
| medicamento | VARCHAR(255) NOT NULL |
| dosis | DECIMAL(18,6) NOT NULL |
| unidad | VARCHAR(80) NOT NULL |
| via | VARCHAR(80) NOT NULL |
| frecuencia | VARCHAR(255) NOT NULL |
| duracion_instruccion | VARCHAR(255) NOT NULL |

- FK (version_id) → receta_version (id).
- FK (producto_id) → producto (id).
- CHECK `(dosis > 0)`.

## venta · M

Cabecera de transacción comercial.

| Campo | Tipo y nulabilidad |
| --- | --- |
| folio | VARCHAR(80) NOT NULL |
| pagador_id | BIGINT UNSIGNED NULL |
| estado | ENUM('PENDIENTE', 'CONFIRMADA', 'REVERSADA') NOT NULL |
| moneda | CHAR(3) NOT NULL |
| confirmado_en | DATETIME(6) NULL |

- FK (pagador_id) → propietario (id).
- UNIQUE `(folio)`.
- Índice `(estado,confirmado_en)`.

## venta_linea · M

Producto o servicio y precio histórico.

| Campo | Tipo y nulabilidad |
| --- | --- |
| venta_id | BIGINT UNSIGNED NOT NULL |
| producto_id | BIGINT UNSIGNED NULL |
| servicio_id | BIGINT UNSIGNED NULL |
| descripcion | VARCHAR(255) NOT NULL |
| cantidad | DECIMAL(18,6) NOT NULL |
| precio_unitario | DECIMAL(18,4) NOT NULL |

- FK (venta_id) → venta (id).
- FK (producto_id) → producto (id).
- FK (servicio_id) → servicio (id).
- UNIQUE `(id,producto_id)`.
- CHECK `((producto_id IS NULL) <> (servicio_id IS NULL))`.
- CHECK `(cantidad > 0 AND precio_unitario >= 0)`.

## dispensacion

Asignación de producto vendido a lote e indicación.

| Campo | Tipo y nulabilidad |
| --- | --- |
| linea_id | BIGINT UNSIGNED NOT NULL |
| producto_id | BIGINT UNSIGNED NOT NULL |
| lote_id | BIGINT UNSIGNED NOT NULL |
| indicacion_id | BIGINT UNSIGNED NULL |
| cantidad | DECIMAL(18,6) NOT NULL |

- FK (indicacion_id) → receta_indicacion (id).
- FK (linea_id, producto_id) → venta_linea (id, producto_id).
- FK (lote_id, producto_id) → lote (id, producto_id).
- CHECK `(cantidad > 0)`.

## turno · M

Apertura y arqueo de cajero.

| Campo | Tipo y nulabilidad |
| --- | --- |
| cajero_id | BIGINT UNSIGNED NOT NULL |
| moneda | CHAR(3) NOT NULL |
| fondo | DECIMAL(18,4) NOT NULL |
| cerrado_en | DATETIME(6) NULL |
| esperado_cierre | DECIMAL(18,4) NULL |
| contado | DECIMAL(18,4) NULL |
| motivo_diferencia | VARCHAR(255) NULL |
| abierto | BIGINT UNSIGNED GENERATED ALWAYS AS (IF(cerrado_en IS NULL, cajero_id, NULL)) STORED · admite NULL |

- FK (cajero_id) → usuario (id).
- UNIQUE `(abierto)`.
- Índice `(cajero_id,creado_en)`.
- CHECK `(fondo >= 0 AND (cerrado_en IS NULL OR (contado IS NOT NULL AND contado >= 0 AND esperado_cierre IS NOT NULL AND (contado = esperado_cierre OR motivo_diferencia IS NOT NULL))))`.

## pago

Liquidación íntegra de la venta.

| Campo | Tipo y nulabilidad |
| --- | --- |
| venta_id | BIGINT UNSIGNED NOT NULL |
| turno_id | BIGINT UNSIGNED NOT NULL |
| metodo | ENUM('EFECTIVO', 'TARJETA', 'TRANSFERENCIA', 'OTRO') NOT NULL |
| importe | DECIMAL(18,4) NOT NULL |

- FK (venta_id) → venta (id).
- FK (turno_id) → turno (id).
- UNIQUE `(venta_id)`.
- Índice `(turno_id,creado_en)`.
- CHECK `(importe >= 0)`.

## comprobante

Recibo interno de pago.

| Campo | Tipo y nulabilidad |
| --- | --- |
| pago_id | BIGINT UNSIGNED NOT NULL |
| folio | VARCHAR(80) NOT NULL |

- FK (pago_id) → pago (id).
- UNIQUE `(pago_id)`.
- UNIQUE `(folio)`.

## reversa

Reembolso total autorizado de pago.

| Campo | Tipo y nulabilidad |
| --- | --- |
| pago_id | BIGINT UNSIGNED NOT NULL |
| turno_id | BIGINT UNSIGNED NOT NULL |
| autorizado_por | BIGINT UNSIGNED NOT NULL |
| autorizado_en | DATETIME(6) NOT NULL |
| motivo | VARCHAR(255) NOT NULL |

- FK (pago_id) → pago (id).
- FK (turno_id) → turno (id).
- FK (autorizado_por) → usuario (id).
- UNIQUE `(pago_id)`.
- Índice `(turno_id,creado_en)`.

## devolucion

Retorno físico vinculado a dispensación original.

| Campo | Tipo y nulabilidad |
| --- | --- |
| reversa_id | BIGINT UNSIGNED NOT NULL |
| dispensacion_id | BIGINT UNSIGNED NOT NULL |
| cantidad | DECIMAL(18,6) NOT NULL |
| reincorporable | BOOLEAN NOT NULL |

- FK (reversa_id) → reversa (id).
- FK (dispensacion_id) → dispensacion (id).
- UNIQUE `(reversa_id,dispensacion_id)`.
- CHECK `(cantidad > 0)`.

## idempotencia

Intento comercial y resultado recuperable.

| Campo | Tipo y nulabilidad |
| --- | --- |
| actor_id | BIGINT UNSIGNED NOT NULL |
| operacion | VARCHAR(80) NOT NULL |
| clave | VARBINARY(128) NOT NULL |
| huella | BINARY(32) NOT NULL |
| pago_id | BIGINT UNSIGNED NULL |
| expira_en | DATETIME(6) NOT NULL |

- FK (actor_id) → usuario (id).
- FK (pago_id) → pago (id).
- UNIQUE `(actor_id,operacion,clave)`.
- Índice `(expira_en)`.

## proveedor · M

FUTURO Contacto de abastecimiento.

| Campo | Tipo y nulabilidad |
| --- | --- |
| codigo | VARCHAR(80) NOT NULL |
| nombre | VARCHAR(255) NOT NULL |
| contacto | VARCHAR(255) NULL |
| archivado_en | DATETIME(6) NULL |


- UNIQUE `(codigo)`.

## orden_compra · M

FUTURO Orden a proveedor.

| Campo | Tipo y nulabilidad |
| --- | --- |
| proveedor_id | BIGINT UNSIGNED NOT NULL |
| folio | VARCHAR(80) NOT NULL |
| estado | VARCHAR(80) NOT NULL |
| moneda | CHAR(3) NOT NULL |

- FK (proveedor_id) → proveedor (id).
- UNIQUE `(folio)`.
- Índice `(proveedor_id,creado_en)`.

## orden_compra_linea · M

FUTURO Producto y condiciones de compra.

| Campo | Tipo y nulabilidad |
| --- | --- |
| orden_id | BIGINT UNSIGNED NOT NULL |
| producto_id | BIGINT UNSIGNED NOT NULL |
| cantidad | DECIMAL(18,6) NOT NULL |
| costo | DECIMAL(18,4) NOT NULL |

- FK (orden_id) → orden_compra (id).
- FK (producto_id) → producto (id).
- CHECK `(cantidad > 0 AND costo >= 0)`.

## recepcion_compra

FUTURO Recepción parcial de una orden.

| Campo | Tipo y nulabilidad |
| --- | --- |
| orden_id | BIGINT UNSIGNED NOT NULL |
| folio | VARCHAR(80) NOT NULL |
| recibido_en | DATETIME(6) NOT NULL |

- FK (orden_id) → orden_compra (id).
- UNIQUE `(folio)`.

## recepcion_compra_linea

FUTURO Asignación recibida por lote.

| Campo | Tipo y nulabilidad |
| --- | --- |
| recepcion_id | BIGINT UNSIGNED NOT NULL |
| orden_linea_id | BIGINT UNSIGNED NOT NULL |
| lote_id | BIGINT UNSIGNED NOT NULL |
| cantidad | DECIMAL(18,6) NOT NULL |

- FK (recepcion_id) → recepcion_compra (id).
- FK (orden_linea_id) → orden_compra_linea (id).
- FK (lote_id) → lote (id).
- UNIQUE `(recepcion_id,orden_linea_id,lote_id)`.
- CHECK `(cantidad > 0)`.

## movimiento_stock

Libro de movimientos y origen verificable.

| Campo | Tipo y nulabilidad |
| --- | --- |
| lote_id | BIGINT UNSIGNED NOT NULL |
| tipo | ENUM('ENTRADA', 'AJUSTE', 'APLICACION', 'VENTA', 'DEVOLUCION') NOT NULL |
| delta | DECIMAL(18,6) NOT NULL |
| motivo | VARCHAR(255) NULL |
| aplicacion_id | BIGINT UNSIGNED NULL |
| dispensacion_id | BIGINT UNSIGNED NULL |
| devolucion_id | BIGINT UNSIGNED NULL |

- FK (lote_id) → lote (id).
- FK (aplicacion_id) → aplicacion (id).
- FK (dispensacion_id) → dispensacion (id).
- FK (devolucion_id) → devolucion (id).
- UNIQUE `(aplicacion_id)`.
- UNIQUE `(dispensacion_id)`.
- UNIQUE `(devolucion_id)`.
- Índice `(lote_id,creado_en)`.
- CHECK `((tipo = 'ENTRADA' AND delta > 0 AND motivo IS NOT NULL AND aplicacion_id IS NULL AND dispensacion_id IS NULL AND devolucion_id IS NULL) OR (tipo = 'AJUSTE' AND delta <> 0 AND motivo IS NOT NULL AND aplicacion_id IS NULL AND dispensacion_id IS NULL AND devolucion_id IS NULL) OR (tipo = 'APLICACION' AND delta < 0 AND aplicacion_id IS NOT NULL AND dispensacion_id IS NULL AND devolucion_id IS NULL) OR (tipo = 'VENTA' AND delta < 0 AND aplicacion_id IS NULL AND dispensacion_id IS NOT NULL AND devolucion_id IS NULL) OR (tipo = 'DEVOLUCION' AND delta > 0 AND aplicacion_id IS NULL AND dispensacion_id IS NULL AND devolucion_id IS NOT NULL))`.

## factura · M

FUTURO Documento fiscal separado del recibo.

| Campo | Tipo y nulabilidad |
| --- | --- |
| venta_id | BIGINT UNSIGNED NOT NULL |
| referencia_interna | VARCHAR(80) NOT NULL |
| identificador_fiscal | VARCHAR(255) NULL |
| estado | VARCHAR(80) NOT NULL |
| emitido_en | DATETIME(6) NULL |
| receptor_snapshot | JSON NULL |
| importe | DECIMAL(18,4) NOT NULL |
| moneda | CHAR(3) NOT NULL |

- FK (venta_id) → venta (id).
- UNIQUE `(referencia_interna)`.
- UNIQUE `(identificador_fiscal)`.
- CHECK `(importe >= 0)`.

## factura_evento

FUTURO Intentos y cambios de estado fiscal.

| Campo | Tipo y nulabilidad |
| --- | --- |
| factura_id | BIGINT UNSIGNED NOT NULL |
| tipo | VARCHAR(80) NOT NULL |
| referencia | VARCHAR(255) NULL |
| motivo | VARCHAR(255) NULL |

- FK (factura_id) → factura (id).
- Índice `(factura_id,creado_en)`.

## auditoria_evento

Rastro transversal con objetivo tipado.

| Campo | Tipo y nulabilidad |
| --- | --- |
| actor_id | BIGINT UNSIGNED NULL |
| accion | VARCHAR(80) NOT NULL |
| entidad_tipo | VARCHAR(80) NOT NULL |
| entidad_id | BIGINT UNSIGNED NULL |
| resultado | VARCHAR(80) NOT NULL |
| trace_id | VARCHAR(80) NOT NULL |
| metadatos | JSON NULL |

- FK (actor_id) → usuario (id).
- Índice `(entidad_tipo,entidad_id,creado_en)`.
- Índice `(actor_id,creado_en)`.
- Índice `(trace_id)`.
