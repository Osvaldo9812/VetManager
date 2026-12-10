export const navigationGroups = [
  { label: 'Inicio', items: [{ path: 'inicio', label: 'Inicio', icon: 'home' }] },
  { label: 'Atención', items: [
    { path: 'agenda', label: 'Agenda', icon: 'calendar' },
    { path: 'propietarios', label: 'Propietarios', icon: 'people' },
    { path: 'mascotas', label: 'Mascotas', icon: 'paw' },
    { path: 'consultas', label: 'Consultas', icon: 'receipt' },
    { path: 'prevencion', label: 'Prevención', icon: 'calendar' },
    { path: 'recetas', label: 'Recetas', icon: 'receipt' },
    { path: 'hospitalizacion', label: 'Hospitalización', icon: 'paw' },
    { path: 'cirugias', label: 'Cirugías', icon: 'calendar' },
    { path: 'laboratorio', label: 'Laboratorio', icon: 'receipt' },
  ] },
  { label: 'Operación', items: [
    { path: 'compras', label: 'Compras', icon: 'box' },
    { path: 'inventario', label: 'Inventario', icon: 'box' },
    { path: 'ventas', label: 'Ventas', icon: 'receipt' },
    { path: 'caja', label: 'Caja', icon: 'wallet' },
    { path: 'facturacion', label: 'Facturación', icon: 'receipt' },
  ] },
  { label: 'Gestión', items: [
    {path:'notificaciones',label:'Notificaciones',icon:'bell'},
    { path: 'reportes', label: 'Reportes', icon: 'chart' },
    { path: 'usuarios', label: 'Usuarios', icon: 'user' },
    { path: 'configuracion', label: 'Configuración', icon: 'settings' },
  ] },
] as const;
