import type { Role } from '@importadora/shared-types';

/** Modulo del panel: fuente unica del menu, las tarjetas y el guard de rutas. */
export interface PanelModule {
  /** Primer segmento de la ruta (el guard compara por ahi). */
  path: string;
  /** Ruta del enlace: puede ser mas profunda que `path`. */
  to: string;
  label: string;
  description: string;
  roles: Role[];
}

/**
 * Espejo de los @PreAuthorize del backend (AGENTS.md §0.2): si el rol no
 * alcanza, el usuario no ve la opcion ni entra por URL.
 */
export const PANEL_MODULES: PanelModule[] = [
  {
    path: '/imports',
    to: '/imports/new',
    label: 'Importar',
    description: 'Excel del proveedor. Se revisa antes de publicar precios.',
    roles: ['ADMIN'],
  },
  {
    path: '/products',
    to: '/products',
    label: 'Productos',
    description: 'ABM de productos maestros: código, descripción, marca y estado.',
    roles: ['ADMIN', 'APPROVER'],
  },
  {
    path: '/customers',
    to: '/customers',
    label: 'Clientes',
    description: 'ABM de tiendas: propietario, teléfono, carnet y crédito.',
    roles: ['ADMIN', 'APPROVER'],
  },
  {
    path: '/suppliers',
    to: '/suppliers',
    label: 'Proveedores',
    description: 'ABM de proveedores externos (Panamá, Chile, China).',
    roles: ['ADMIN', 'APPROVER'],
  },
  {
    path: '/distributors',
    to: '/distributors',
    label: 'Distribuidores',
    description: 'ABM de distribuidores regionales y su zona.',
    roles: ['ADMIN', 'APPROVER'],
  },
  {
    path: '/users',
    to: '/users',
    label: 'Usuarios',
    description: 'ABM de usuarios, roles y accesos del panel.',
    roles: ['ADMIN'],
  },
  {
    path: '/orders',
    to: '/orders',
    label: 'Pedidos',
    description: 'Pedidos de las tiendas: venta, crédito y muestras.',
    roles: ['ADMIN', 'DISTRIBUTOR'],
  },
  {
    path: '/stock',
    to: '/stock',
    label: 'Stock',
    description: 'Existencias por ubicación, ajustes y movimientos.',
    roles: ['ADMIN'],
  },
  {
    path: '/reports',
    to: '/reports',
    label: 'Reportes',
    description: 'Ventas, cartera, stock, muestras, importaciones y clientes.',
    roles: ['ADMIN'],
  },
  {
    path: '/credits',
    to: '/credits',
    label: 'Créditos',
    description: 'Aprobar o rechazar solicitudes de crédito, una por una.',
    roles: ['ADMIN', 'APPROVER'],
  },
  {
    path: '/payments',
    to: '/payments',
    label: 'Cobros',
    description: 'Registrar pagos y devoluciones en consignación.',
    roles: ['ADMIN', 'DISTRIBUTOR'],
  },
];

export function modulesFor(role: Role | null): PanelModule[] {
  return role === null ? [] : PANEL_MODULES.filter((module) => module.roles.includes(role));
}

/** Ruta permitida para el rol. `/` (inicio) siempre está permitido con sesión. */
export function canOpen(pathname: string, role: Role | null): boolean {
  if (role === null) {
    return false;
  }
  const segment = pathname.split('/')[1] ?? '';
  const module = PANEL_MODULES.find((candidate) => candidate.path === `/${segment}`);
  return module === undefined ? true : module.roles.includes(role);
}
