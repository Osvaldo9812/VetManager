# Diagramas de relaciones operativas

## Atención y trazabilidad clínica

~~~mermaid
flowchart LR
  P[Propietario] --> R[Responsabilidad con vigencia]
  M[Mascota] --> R
  M --> E[Expediente único]
  M --> A[Cita]
  V[Veterinario] --> A
  E --> C[Consulta]
  A -. vínculo opcional .-> C
  V --> C
  C --> N[Enmiendas y diagnósticos]
  C --> PR[Aplicaciones y recetas]
  PR -. consumo propio .-> X[Movimiento de stock]
~~~

Ejemplo: Ana agenda a Luna con la Dra. Ruiz. Al cerrar la consulta, la cita vinculada queda atendida. Si Luna cambia de responsable, se cierra el vínculo de Ana y se abre el nuevo. La mascota y su expediente mantienen su identidad.

## Compra, inventario, venta y caja

~~~mermaid
flowchart LR
  O[Orden de compra futura] --> RC[Recepción parcial futura]
  RC -. extensión de origen .-> M[Movimientos]
  P[Producto] --> L[Lote]
  L --> M
  L --> S[Saldo por lote]
  V[Venta] --> D[Línea y dispensación]
  D --> M
  V --> PA[Pago íntegro]
  T[Turno] --> PA
  PA --> C[Comprobante interno]
  PA --> R[Reversa autorizada]
  R --> DEV[Devolución física]
  DEV -. si reincorporable .-> M
  V -. futuro fiscal .-> F[Factura y eventos]
~~~

Una vacuna aplicada y un servicio de vacunación cobrado comparten el flujo de atención, pero solo la aplicación con stock propio genera consumo. Una venta de medicamento para llevar genera salida por dispensación.
