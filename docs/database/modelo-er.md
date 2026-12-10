# Modelo entidad–relación

Los paneles comparten entidades de referencia. Se omiten aristas de autoría técnica para facilitar la lectura. El diccionario y el SQL contienen todas las claves.

## Identidad y operación clínica

~~~mermaid
erDiagram
    CLINICA {
        bigint id PK
    }
    USUARIO {
        bigint id PK
    }
    ROL {
        bigint id PK
    }
    PERMISO {
        bigint id PK
    }
    USUARIO_ROL {
        bigint id PK
    }
    ROL_PERMISO {
        bigint id PK
    }
    SESION {
        bigint id PK
    }
    TOKEN_RENOVACION {
        bigint id PK
    }
    VETERINARIO {
        bigint id PK
    }
    PROPIETARIO {
        bigint id PK
    }
    ESPECIE {
        bigint id PK
    }
    RAZA {
        bigint id PK
    }
    MASCOTA {
        bigint id PK
    }
    RESPONSABILIDAD {
        bigint id PK
    }
    EXPEDIENTE {
        bigint id PK
    }
    HORARIO_VETERINARIO {
        bigint id PK
    }
    BLOQUEO_AGENDA {
        bigint id PK
    }
    CITA {
        bigint id PK
    }
    CITA_EVENTO {
        bigint id PK
    }
    CONSULTA {
        bigint id PK
    }
    CONSULTA_ACCESO {
        bigint id PK
    }
    MEDICION {
        bigint id PK
    }
    DIAGNOSTICO {
        bigint id PK
    }
    ENMIENDA {
        bigint id PK
    }
    PRODUCTO {
        bigint id PK
    }
    LOTE {
        bigint id PK
    }
    APLICACION {
        bigint id PK
    }
    RECETA {
        bigint id PK
    }
    RECETA_VERSION {
        bigint id PK
    }
    RECETA_INDICACION {
        bigint id PK
    }
    USUARIO ||--o{ USUARIO_ROL : usuario_id
    ROL ||--o{ USUARIO_ROL : rol_id
    ROL ||--o{ ROL_PERMISO : rol_id
    PERMISO ||--o{ ROL_PERMISO : permiso_id
    USUARIO ||--o{ SESION : usuario_id
    SESION ||--o{ TOKEN_RENOVACION : sesion_id
    USUARIO ||--o| VETERINARIO : usuario_id
    ESPECIE ||--o{ RAZA : especie_id
    ESPECIE ||--o{ MASCOTA : especie_id
    RAZA o|--o{ MASCOTA : raza_id
    MASCOTA ||--o{ RESPONSABILIDAD : mascota_id
    PROPIETARIO ||--o{ RESPONSABILIDAD : propietario_id
    MASCOTA ||--o| EXPEDIENTE : mascota_id
    VETERINARIO ||--o{ HORARIO_VETERINARIO : veterinario_id
    VETERINARIO ||--o{ BLOQUEO_AGENDA : veterinario_id
    MASCOTA ||--o{ CITA : mascota_id
    VETERINARIO ||--o{ CITA : veterinario_id
    CITA ||--o{ CITA_EVENTO : cita_id
    VETERINARIO ||--o{ CONSULTA : veterinario_id
    EXPEDIENTE ||--o{ CONSULTA : expediente_id
    CITA o|--o{ CONSULTA : cita_id
    CONSULTA ||--o{ CONSULTA_ACCESO : consulta_id
    USUARIO ||--o{ CONSULTA_ACCESO : usuario_id
    CONSULTA ||--o{ MEDICION : consulta_id
    CONSULTA ||--o{ DIAGNOSTICO : consulta_id
    CONSULTA ||--o{ ENMIENDA : consulta_id
    PRODUCTO ||--o{ LOTE : producto_id
    CONSULTA ||--o{ APLICACION : consulta_id
    PRODUCTO ||--o{ APLICACION : producto_id
    VETERINARIO ||--o{ APLICACION : veterinario_id
    APLICACION o|--o| APLICACION : seguimiento_de_id
    LOTE o|--o{ APLICACION : lote_id
    CONSULTA ||--o{ RECETA : consulta_id
    RECETA ||--o{ RECETA_VERSION : receta_id
    VETERINARIO ||--o{ RECETA_VERSION : veterinario_id
    RECETA_VERSION ||--o{ RECETA_INDICACION : version_id
    PRODUCTO o|--o{ RECETA_INDICACION : producto_id
~~~

## Operación comercial y abastecimiento

~~~mermaid
erDiagram
    USUARIO {
        bigint id PK
    }
    PROPIETARIO {
        bigint id PK
    }
    PRODUCTO {
        bigint id PK
    }
    SERVICIO {
        bigint id PK
    }
    LOTE {
        bigint id PK
    }
    SALDO_LOTE {
        bigint id PK
    }
    APLICACION {
        bigint id PK
    }
    RECETA_INDICACION {
        bigint id PK
    }
    VENTA {
        bigint id PK
    }
    VENTA_LINEA {
        bigint id PK
    }
    DISPENSACION {
        bigint id PK
    }
    TURNO {
        bigint id PK
    }
    PAGO {
        bigint id PK
    }
    COMPROBANTE {
        bigint id PK
    }
    REVERSA {
        bigint id PK
    }
    DEVOLUCION {
        bigint id PK
    }
    IDEMPOTENCIA {
        bigint id PK
    }
    PROVEEDOR {
        bigint id PK
    }
    ORDEN_COMPRA {
        bigint id PK
    }
    ORDEN_COMPRA_LINEA {
        bigint id PK
    }
    RECEPCION_COMPRA {
        bigint id PK
    }
    RECEPCION_COMPRA_LINEA {
        bigint id PK
    }
    MOVIMIENTO_STOCK {
        bigint id PK
    }
    FACTURA {
        bigint id PK
    }
    FACTURA_EVENTO {
        bigint id PK
    }
    AUDITORIA_EVENTO {
        bigint id PK
    }
    PRODUCTO ||--o{ LOTE : producto_id
    LOTE ||--o| SALDO_LOTE : lote_id
    PRODUCTO ||--o{ APLICACION : producto_id
    APLICACION o|--o| APLICACION : seguimiento_de_id
    LOTE o|--o{ APLICACION : lote_id
    PRODUCTO o|--o{ RECETA_INDICACION : producto_id
    PROPIETARIO o|--o{ VENTA : pagador_id
    VENTA ||--o{ VENTA_LINEA : venta_id
    PRODUCTO o|--o{ VENTA_LINEA : producto_id
    SERVICIO o|--o{ VENTA_LINEA : servicio_id
    RECETA_INDICACION o|--o{ DISPENSACION : indicacion_id
    VENTA_LINEA ||--o{ DISPENSACION : linea_id
    LOTE ||--o{ DISPENSACION : lote_id
    USUARIO ||--o{ TURNO : cajero_id
    VENTA ||--o| PAGO : venta_id
    TURNO ||--o{ PAGO : turno_id
    PAGO ||--o| COMPROBANTE : pago_id
    PAGO ||--o| REVERSA : pago_id
    TURNO ||--o{ REVERSA : turno_id
    USUARIO ||--o{ REVERSA : autorizado_por
    REVERSA ||--o{ DEVOLUCION : reversa_id
    DISPENSACION ||--o{ DEVOLUCION : dispensacion_id
    USUARIO ||--o{ IDEMPOTENCIA : actor_id
    PAGO o|--o{ IDEMPOTENCIA : pago_id
    PROVEEDOR ||--o{ ORDEN_COMPRA : proveedor_id
    ORDEN_COMPRA ||--o{ ORDEN_COMPRA_LINEA : orden_id
    PRODUCTO ||--o{ ORDEN_COMPRA_LINEA : producto_id
    ORDEN_COMPRA ||--o{ RECEPCION_COMPRA : orden_id
    RECEPCION_COMPRA ||--o{ RECEPCION_COMPRA_LINEA : recepcion_id
    ORDEN_COMPRA_LINEA ||--o{ RECEPCION_COMPRA_LINEA : orden_linea_id
    LOTE ||--o{ RECEPCION_COMPRA_LINEA : lote_id
    LOTE ||--o{ MOVIMIENTO_STOCK : lote_id
    APLICACION o|--o| MOVIMIENTO_STOCK : aplicacion_id
    DISPENSACION o|--o| MOVIMIENTO_STOCK : dispensacion_id
    DEVOLUCION o|--o| MOVIMIENTO_STOCK : devolucion_id
    VENTA ||--o{ FACTURA : venta_id
    FACTURA ||--o{ FACTURA_EVENTO : factura_id
    USUARIO o|--o{ AUDITORIA_EVENTO : actor_id
~~~
