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
    label: 'Catálogo',
    description: 'Buscar por referencia, marca o vehículo compatible.',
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
