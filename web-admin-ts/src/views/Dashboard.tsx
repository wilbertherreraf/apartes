import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { messageOf } from '../api/errors';
import { getReport, type DashboardSummary } from '../api/reports';
import { formatMoney, orderTypeLabel } from '../lib/format';
import { modulesFor, type PanelModule } from '../lib/modules';
import { currentRole } from '../lib/session';
import type { OrderType } from '@importadora/shared-types';

function ModuleCard({ module }: { module: PanelModule }) {
  return (
    <Link
      to={module.to}
      className="block rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition hover:border-slate-400"
    >
      <h2 className="text-xl font-semibold text-slate-900">{module.label}</h2>
      <p className="mt-2 text-base text-slate-600">{module.description}</p>
      <p className="mt-4 inline-block rounded-lg bg-slate-900 px-3 py-1 text-sm font-medium text-white">
        Abrir
      </p>
    </Link>
  );
}

interface CockpitCard {
  to: string;
  label: string;
  value: string;
  detail?: string;
}

/** Cockpit del ADMIN a partir de `DashboardSummary` (spec 8.2). */
function cockpitOf(summary: DashboardSummary): CockpitCard[] {
  const pending = summary.pendingOrdersByType;
  const pendingTotal = Object.values(pending).reduce((total, count) => total + count, 0);
  const byType = (['SALE', 'CREDIT', 'SAMPLE'] as OrderType[])
    .map((type) => `${orderTypeLabel(type)}: ${pending[type] ?? 0}`)
    .join(' · ');

  return [
    {
      to: '/orders',
      label: 'Pedidos pendientes',
      value: String(pendingTotal),
      detail: byType,
    },
    {
      to: '/credits',
      label: 'Créditos por decidir',
      value: String(summary.pendingCredits.count),
      detail: formatMoney(summary.pendingCredits.amountBs),
    },
    {
      to: '/payments',
      label: 'Cobros de hoy',
      value: String(summary.paymentsToday.count),
      detail: formatMoney(summary.paymentsToday.amountBs),
    },
    {
      to: '/reports',
      label: 'Entregas de hoy',
      value: String(summary.deliveredToday.count),
      detail: formatMoney(summary.deliveredToday.amountBs),
    },
    {
      to: '/reports',
      label: 'Cuentas por cobrar',
      value: formatMoney(summary.receivablesTotalBs),
      detail: 'Saldo de clientes',
    },
    {
      to: '/stock?lowStock=true',
      label: 'Bajo stock',
      value: String(summary.lowStockCount),
      detail: 'Productos bajo el mínimo',
    },
    {
      to: '/reports',
      label: 'Muestras > 30 días',
      value: String(summary.staleSamples.count),
      detail: `${summary.staleSamples.quantity} unidad(es) en consignación`,
    },
    {
      to: '/imports/new',
      label: 'Importaciones en staging',
      value: String(summary.stagingImports),
      detail: 'Pendientes de publicar',
    },
  ];
}

function CockpitCard({ card }: { card: CockpitCard }) {
  return (
    <Link
      to={card.to}
      className="block rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-400"
    >
      <p className="text-sm font-medium text-slate-500">{card.label}</p>
      <p className="mt-1 text-2xl font-semibold text-slate-900">{card.value}</p>
      {card.detail !== undefined && (
        <p className="mt-1 text-sm text-slate-500">{card.detail}</p>
      )}
    </Link>
  );
}

/**
 * Pantalla inicial del panel. Botones grandes, sin menu anidado (AGENTS.md §2).
 * Las tarjetas salen de los modulos permitidos para el rol de la sesion.
 */
export default function Dashboard() {
  const role = currentRole();
  const modules = modulesFor(role);
  const isAdmin = role === 'ADMIN';

  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isAdmin) {
      return;
    }
    let cancelled = false;
    setError(null);
    getReport<DashboardSummary>('/api/admin/reports/summary')
      .then((result) => {
        if (!cancelled) {
          setSummary(result);
        }
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(messageOf(err));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [isAdmin, reloadKey]);

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <header className="mb-8">
        <h1 className="text-3xl font-bold text-slate-900">Panel de importación</h1>
        <p className="mt-2 text-lg text-slate-600">
          Repuestos · Bolivia · precios de venta en bolivianos.
        </p>
      </header>

      {isAdmin && (
        <section className="mb-8">
          <h2 className="text-xl font-semibold text-slate-900">Resumen de hoy</h2>
          {error !== null && (
            <div
              role="alert"
              className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800"
            >
              <span>{error}</span>
              <button
                type="button"
                onClick={() => setReloadKey((current) => current + 1)}
                className="rounded-lg border border-red-300 px-3 py-1.5 font-medium"
              >
                Reintentar
              </button>
            </div>
          )}
          {summary === null && error === null && (
            <p className="mt-3 text-slate-500">Cargando resumen…</p>
          )}
          {summary !== null && (
            <div className="mt-3 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              {cockpitOf(summary).map((card) => (
                <CockpitCard key={card.label} card={card} />
              ))}
            </div>
          )}
        </section>
      )}

      <div className="grid gap-5 sm:grid-cols-2">
        {modules.map((module) => (
          <ModuleCard key={module.path} module={module} />
        ))}
      </div>

      <p className="mt-10 text-sm text-slate-500">
        Backend: Spring Boot en <code className="font-mono">localhost:8080</code>. La app no emite
        facturas ni integra SIAT.
      </p>
    </main>
  );
}
