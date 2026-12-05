import { useEffect, useState, type FormEvent } from 'react';
import { messageOf } from '../api/errors';
import {
  downloadReportCsv,
  getReport,
  type CustomersReport,
  type ImportsReport,
  type ReceivablesReport,
  type ReportParams,
  type SalesReport,
  type SamplesReport,
  type StockReport,
} from '../api/reports';
import {
  formatDate,
  formatDateTime,
  formatMoney,
  locationTypeLabel,
  sampleStatusLabel,
} from '../lib/format';

type TabKey = 'sales' | 'receivables' | 'stock' | 'samples' | 'imports' | 'customers';

const TABS: { key: TabKey; label: string }[] = [
  { key: 'sales', label: 'Ventas' },
  { key: 'receivables', label: 'Cartera' },
  { key: 'stock', label: 'Stock' },
  { key: 'samples', label: 'Muestras' },
  { key: 'imports', label: 'Importaciones' },
  { key: 'customers', label: 'Clientes' },
];

const ENDPOINTS: Record<TabKey, string> = {
  sales: '/api/admin/reports/sales',
  receivables: '/api/admin/reports/receivables',
  stock: '/api/admin/reports/stock',
  samples: '/api/admin/reports/samples',
  imports: '/api/admin/reports/imports',
  customers: '/api/admin/reports/customers',
};

const FALLBACK_CSV: Record<TabKey, string> = {
  sales: 'ventas.csv',
  receivables: 'cartera.csv',
  stock: 'stock.csv',
  samples: 'muestras.csv',
  imports: 'importaciones.csv',
  customers: 'clientes.csv',
};

type Loaded =
  | { tab: 'sales'; report: SalesReport }
  | { tab: 'receivables'; report: ReceivablesReport }
  | { tab: 'stock'; report: StockReport }
  | { tab: 'samples'; report: SamplesReport }
  | { tab: 'imports'; report: ImportsReport }
  | { tab: 'customers'; report: CustomersReport };

interface Filters {
  from: string;
  to: string;
  zone: string;
}

function isoDaysAgo(days: number): string {
  const date = new Date();
  date.setDate(date.getDate() - days);
  return date.toISOString().slice(0, 10);
}

function defaultFilters(): Filters {
  return { from: isoDaysAgo(29), to: isoDaysAgo(0), zone: '' };
}

function paramsFor(tab: TabKey, filters: Filters): ReportParams {
  const zone = filters.zone.trim() === '' ? undefined : filters.zone.trim();
  switch (tab) {
    case 'sales':
      return { from: filters.from, to: filters.to, groupBy: 'day', zone };
    case 'receivables':
    case 'stock':
      return { zone };
    case 'samples':
    case 'customers':
      return { from: filters.from, to: filters.to };
    case 'imports':
      return {};
  }
}

async function loadReport(tab: TabKey, filters: Filters): Promise<Loaded> {
  const path = ENDPOINTS[tab];
  const params = paramsFor(tab, filters);
  switch (tab) {
    case 'sales':
      return { tab, report: await getReport<SalesReport>(path, params) };
    case 'receivables':
      return { tab, report: await getReport<ReceivablesReport>(path, params) };
    case 'stock':
      return { tab, report: await getReport<StockReport>(path, params) };
    case 'samples':
      return { tab, report: await getReport<SamplesReport>(path, params) };
    case 'imports':
      return { tab, report: await getReport<ImportsReport>(path, params) };
    case 'customers':
      return { tab, report: await getReport<CustomersReport>(path, params) };
  }
}

function Card({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4">
      <p className="text-sm text-slate-500">{label}</p>
      <p className="mt-1 text-xl font-semibold text-slate-900">{value}</p>
    </div>
  );
}

function Empty() {
  return (
    <p className="rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
      Sin datos en el período
    </p>
  );
}

const cell = 'px-3 py-2';
const headCell = 'px-3 py-2 font-medium';

/** Reportes del ADMIN (spec 8): pestañas, totales, tablas y exportación CSV. */
export default function Reports() {
  const [tab, setTab] = useState<TabKey>('sales');
  const [draft, setDraft] = useState<Filters>(defaultFilters);
  const [filters, setFilters] = useState<Filters>(defaultFilters);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [exporting, setExporting] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setBusy(true);
    setError(null);
    setNotice(null);
    loadReport(tab, filters)
      .then((report) => {
        if (!cancelled) {
          setLoaded(report);
        }
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(messageOf(err));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setBusy(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [tab, filters, reloadKey]);

  function handleApply(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    setFilters(draft);
  }

  async function handleExport(): Promise<void> {
    setExporting(true);
    setError(null);
    setNotice(null);
    try {
      const name = await downloadReportCsv(
        ENDPOINTS[tab],
        paramsFor(tab, filters),
        FALLBACK_CSV[tab],
      );
      setNotice(`CSV descargado: ${name}`);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setExporting(false);
    }
  }

  return (
    <main className="mx-auto max-w-6xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Reportes</h1>
      <p className="mt-2 text-lg text-slate-600">
        Ventas, cartera, stock, muestras, importaciones y clientes. Exportables en CSV.
      </p>

      <form
        onSubmit={handleApply}
        className="mt-6 flex flex-wrap items-end gap-3 rounded-2xl border border-slate-200 bg-white p-4"
      >
        <label className="block text-sm font-medium text-slate-800">
          Desde
          <input
            type="date"
            value={draft.from}
            onChange={(event) => setDraft({ ...draft, from: event.target.value })}
            className="mt-1 block rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700"
          />
        </label>
        <label className="block text-sm font-medium text-slate-800">
          Hasta
          <input
            type="date"
            value={draft.to}
            onChange={(event) => setDraft({ ...draft, to: event.target.value })}
            className="mt-1 block rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700"
          />
        </label>
        <label className="block text-sm font-medium text-slate-800">
          Zona
          <input
            value={draft.zone}
            onChange={(event) => setDraft({ ...draft, zone: event.target.value })}
            placeholder="Todas"
            className="mt-1 block w-40 rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700"
          />
        </label>
        <button
          type="submit"
          className="rounded-xl bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white"
        >
          Aplicar
        </button>
        <button
          type="button"
          onClick={() => void handleExport()}
          disabled={exporting}
          className="rounded-xl border border-slate-300 px-5 py-2.5 text-sm font-medium text-slate-700 disabled:opacity-50"
        >
          {exporting ? 'Exportando…' : 'Exportar CSV'}
        </button>
        <p className="text-sm text-slate-500">
          Zona aplica a ventas, cartera y stock; importaciones usa todo el histórico.
        </p>
      </form>

      <div className="mt-6 flex flex-wrap gap-2">
        {TABS.map((item) => (
          <button
            key={item.key}
            type="button"
            onClick={() => setTab(item.key)}
            className={
              tab === item.key
                ? 'rounded-xl bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white'
                : 'rounded-xl border border-slate-300 px-5 py-2.5 text-sm font-medium text-slate-700'
            }
          >
            {item.label}
          </button>
        ))}
      </div>

      {error !== null && (
        <div
          role="alert"
          className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800"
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
      {notice !== null && (
        <p role="status" className="mt-4 rounded-xl bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          {notice}
        </p>
      )}

      {busy && <p className="mt-6 text-slate-500">Cargando…</p>}

      {!busy && loaded !== null && loaded.tab === 'sales' && <SalesView report={loaded.report} />}
      {!busy && loaded !== null && loaded.tab === 'receivables' && (
        <ReceivablesView report={loaded.report} />
      )}
      {!busy && loaded !== null && loaded.tab === 'stock' && <StockView report={loaded.report} />}
      {!busy && loaded !== null && loaded.tab === 'samples' && <SamplesView report={loaded.report} />}
      {!busy && loaded !== null && loaded.tab === 'imports' && <ImportsView report={loaded.report} />}
      {!busy && loaded !== null && loaded.tab === 'customers' && (
        <CustomersView report={loaded.report} />
      )}
    </main>
  );
}

function SalesView({ report }: { report: SalesReport }) {
  return (
    <section className="mt-6 space-y-6">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Card label="Venta bruta" value={formatMoney(report.totals.amountBs)} />
        <Card label="Venta neta" value={formatMoney(report.totals.netAmountBs)} />
        <Card
          label="Devoluciones"
          value={`${formatMoney(report.totals.returnsAmountBs)} (${report.totals.returnsCount})`}
        />
        <Card label="Ticket promedio" value={formatMoney(report.totals.averageTicketBs)} />
        <Card label="Unidades" value={String(report.totals.units)} />
        <Card label="Pedidos" value={String(report.totals.orders)} />
      </div>

      {report.rows.length === 0 ? (
        <Empty />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Período</th>
                <th className={headCell}>Monto</th>
                <th className={headCell}>Unidades</th>
                <th className={headCell}>Pedidos</th>
              </tr>
            </thead>
            <tbody>
              {report.rows.map((row) => (
                <tr key={row.period} className="border-t border-slate-100">
                  <td className={cell}>{row.period}</td>
                  <td className={cell}>{formatMoney(row.amountBs)}</td>
                  <td className={cell}>{row.units}</td>
                  <td className={cell}>{row.orders}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <div className="grid gap-4 lg:grid-cols-3">
        <div className="rounded-2xl border border-slate-200 bg-white p-4">
          <h2 className="text-base font-semibold text-slate-900">Top productos</h2>
          {report.topProducts.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">Sin datos en el período</p>
          ) : (
            <ul className="mt-3 space-y-2 text-sm">
              {report.topProducts.map((row) => (
                <li key={row.productId} className="flex justify-between gap-2">
                  <span className="text-slate-700">
                    {row.internalCode} — {row.description}
                  </span>
                  <span className="whitespace-nowrap font-medium text-slate-900">
                    {row.units} u · {formatMoney(row.amountBs)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>
        <div className="rounded-2xl border border-slate-200 bg-white p-4">
          <h2 className="text-base font-semibold text-slate-900">Top clientes</h2>
          {report.topCustomers.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">Sin datos en el período</p>
          ) : (
            <ul className="mt-3 space-y-2 text-sm">
              {report.topCustomers.map((row) => (
                <li key={row.customerId} className="flex justify-between gap-2">
                  <span className="text-slate-700">{row.ownerName}</span>
                  <span className="whitespace-nowrap font-medium text-slate-900">
                    {formatMoney(row.amountBs)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>
        <div className="rounded-2xl border border-slate-200 bg-white p-4">
          <h2 className="text-base font-semibold text-slate-900">Por zona</h2>
          {report.byZone.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">Sin datos en el período</p>
          ) : (
            <ul className="mt-3 space-y-2 text-sm">
              {report.byZone.map((row) => (
                <li key={row.zone ?? 'sin-zona'} className="flex justify-between gap-2">
                  <span className="text-slate-700">{row.zone ?? 'Sin zona'}</span>
                  <span className="whitespace-nowrap font-medium text-slate-900">
                    {formatMoney(row.amountBs)} · {row.orders} ped.
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </section>
  );
}

function ReceivablesView({ report }: { report: ReceivablesReport }) {
  return (
    <section className="mt-6 space-y-6">
      <div className="grid gap-3 sm:grid-cols-2">
        <Card label="Saldo total" value={formatMoney(report.totals.balanceBs)} />
        <Card label="Clientes sobre límite" value={String(report.totals.overLimitCount)} />
      </div>
      {report.rows.length === 0 ? (
        <Empty />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Cliente</th>
                <th className={headCell}>Teléfono</th>
                <th className={headCell}>Zona</th>
                <th className={headCell}>Saldo</th>
                <th className={headCell}>Límite</th>
                <th className={headCell}>Uso</th>
                <th className={headCell}>Último pago</th>
                <th className={headCell}>Días sin pago</th>
              </tr>
            </thead>
            <tbody>
              {report.rows.map((row) => (
                <tr key={row.customerId} className="border-t border-slate-100">
                  <td className={cell}>{row.ownerName}</td>
                  <td className={cell}>{row.phone ?? '—'}</td>
                  <td className={cell}>{row.zone ?? '—'}</td>
                  <td className={cell}>{formatMoney(row.balanceBs)}</td>
                  <td className={cell}>{formatMoney(row.creditLimitBs)}</td>
                  <td className={cell}>
                    {row.usagePct === null ? '—' : `${formatMoney(row.usagePct)} %`}
                  </td>
                  <td className={cell}>{formatDate(row.lastPaymentAt)}</td>
                  <td className={cell}>{row.daysSinceLastPayment ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function StockView({ report }: { report: StockReport }) {
  return (
    <section className="mt-6 space-y-6">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <Card label="Cantidad" value={String(report.totals.quantity)} />
        <Card label="Reservado" value={String(report.totals.reserved)} />
        <Card label="Disponible" value={String(report.totals.available)} />
        <Card label="Valor a costo" value={formatMoney(report.totals.valueCostBs)} />
        <Card label="Valor a venta" value={formatMoney(report.totals.valueSaleBs)} />
        <Card label="Bajo stock" value={String(report.totals.lowStockCount)} />
      </div>

      {report.aging.length > 0 && (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Antigüedad</th>
                <th className={headCell}>Productos</th>
                <th className={headCell}>Cantidad</th>
              </tr>
            </thead>
            <tbody>
              {report.aging.map((row) => (
                <tr key={row.bucket} className="border-t border-slate-100">
                  <td className={cell}>{row.bucket} días</td>
                  <td className={cell}>{row.products}</td>
                  <td className={cell}>{row.quantity}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {report.rows.length === 0 ? (
        <Empty />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Producto</th>
                <th className={headCell}>Ubicación</th>
                <th className={headCell}>Cantidad</th>
                <th className={headCell}>Reservado</th>
                <th className={headCell}>Disponible</th>
                <th className={headCell}>Mínimo</th>
                <th className={headCell}>Días</th>
                <th className={headCell}>Vendido 30/90</th>
              </tr>
            </thead>
            <tbody>
              {report.rows.map((row) => (
                <tr key={row.stockId} className="border-t border-slate-100">
                  <td className={cell}>
                    <p className="font-medium text-slate-900">{row.internalCode}</p>
                    <p className="text-slate-500">{row.description}</p>
                  </td>
                  <td className={cell}>
                    {locationTypeLabel(row.locationType)}
                    {row.distributorName !== null && (
                      <span className="block text-slate-500">{row.distributorName}</span>
                    )}
                  </td>
                  <td className={cell}>{row.quantity}</td>
                  <td className={cell}>{row.reserved}</td>
                  <td className={cell}>{row.available}</td>
                  <td className={cell}>{row.minQuantity}</td>
                  <td className={cell}>{row.daysInStock ?? '—'}</td>
                  <td className={cell}>
                    {row.sold30} / {row.sold90}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function SamplesView({ report }: { report: SamplesReport }) {
  return (
    <section className="mt-6 space-y-6">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Card
          label="Consignado"
          value={`${report.totals.consignedQty} (${report.totals.consignedCount})`}
        />
        <Card
          label="Vendido"
          value={`${report.totals.soldQty} (${report.totals.soldCount})`}
        />
        <Card
          label="Devuelto"
          value={`${report.totals.returnedQty} (${report.totals.returnedCount})`}
        />
        <Card label="Conversión" value={`${formatMoney(report.totals.conversionPct)} %`} />
        <Card label="Valor consignado" value={formatMoney(report.totals.consignedValueBs)} />
      </div>

      {report.rows.length === 0 ? (
        <Empty />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Cliente</th>
                <th className={headCell}>Producto</th>
                <th className={headCell}>Cantidad</th>
                <th className={headCell}>Estado</th>
                <th className={headCell}>Entregado</th>
                <th className={headCell}>Días</th>
              </tr>
            </thead>
            <tbody>
              {report.rows.map((row, index) => (
                <tr key={`${row.customerId}-${row.productId}-${index}`} className="border-t border-slate-100">
                  <td className={cell}>{row.ownerName}</td>
                  <td className={cell}>{row.internalCode}</td>
                  <td className={cell}>{row.quantity}</td>
                  <td className={cell}>{sampleStatusLabel(row.status)}</td>
                  <td className={cell}>{formatDateTime(row.deliveredAt)}</td>
                  <td className={cell}>{row.ageDays ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {report.byCustomer.length > 0 && (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Cliente</th>
                <th className={headCell}>Consignado</th>
                <th className={headCell}>Vendido</th>
                <th className={headCell}>Devuelto</th>
              </tr>
            </thead>
            <tbody>
              {report.byCustomer.map((row) => (
                <tr key={row.customerId} className="border-t border-slate-100">
                  <td className={cell}>{row.ownerName}</td>
                  <td className={cell}>{row.consignedQty}</td>
                  <td className={cell}>{row.soldQty}</td>
                  <td className={cell}>{row.returnedQty}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function ImportsView({ report }: { report: ImportsReport }) {
  return (
    <section className="mt-6 space-y-6">
      <div className="grid gap-3 sm:grid-cols-3">
        <Card label="Cambios de precio" value={String(report.priceChanges.count)} />
        <Card label="Subieron" value={String(report.priceChanges.increased)} />
        <Card label="Bajaron" value={String(report.priceChanges.decreased)} />
      </div>

      {report.rows.length === 0 ? (
        <p className="rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
          Sin importaciones registradas
        </p>
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Documento</th>
                <th className={headCell}>Perfil</th>
                <th className={headCell}>Estado</th>
                <th className={headCell}>Publicado</th>
                <th className={headCell}>Filas</th>
                <th className={headCell}>Publicadas</th>
                <th className={headCell}>Omitidas</th>
              </tr>
            </thead>
            <tbody>
              {report.rows.map((row) => (
                <tr key={row.documentId} className="border-t border-slate-100">
                  <td className={cell}>{row.fileName}</td>
                  <td className={cell}>{row.profileName}</td>
                  <td className={cell}>{row.status}</td>
                  <td className={cell}>{formatDateTime(row.publishedAt)}</td>
                  <td className={cell}>{row.rowsTotal}</td>
                  <td className={cell}>{row.rowsPublished}</td>
                  <td className={cell}>{row.rowsSkipped}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {report.errorCounts.length > 0 && (
        <div className="rounded-2xl border border-slate-200 bg-white p-4">
          <h2 className="text-base font-semibold text-slate-900">Errores más frecuentes</h2>
          <ul className="mt-3 space-y-2 text-sm">
            {report.errorCounts.map((row) => (
              <li key={row.code} className="flex justify-between gap-2">
                <span className="text-slate-700">{row.code}</span>
                <span className="font-medium text-slate-900">{row.count}</span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}

function CustomersView({ report }: { report: CustomersReport }) {
  return (
    <section className="mt-6 space-y-6">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Card label="Activos" value={String(report.totals.active)} />
        <Card label="Inactivos" value={String(report.totals.inactive)} />
        <Card label="Nuevos en el rango" value={String(report.totals.newInRange)} />
        <Card label="Sin compra 60 días" value={String(report.totals.withoutPurchase60)} />
      </div>
      {report.rows.length === 0 ? (
        <Empty />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className={headCell}>Cliente</th>
                <th className={headCell}>Zona</th>
                <th className={headCell}>Activo</th>
                <th className={headCell}>Último pedido</th>
                <th className={headCell}>Pedidos</th>
                <th className={headCell}>Monto</th>
                <th className={headCell}>Saldo</th>
              </tr>
            </thead>
            <tbody>
              {report.rows.map((row) => (
                <tr key={row.customerId} className="border-t border-slate-100">
                  <td className={cell}>{row.ownerName}</td>
                  <td className={cell}>{row.zone ?? '—'}</td>
                  <td className={cell}>{row.active ? 'Sí' : 'No'}</td>
                  <td className={cell}>{formatDateTime(row.lastOrderAt)}</td>
                  <td className={cell}>{row.ordersCount}</td>
                  <td className={cell}>{formatMoney(row.amountBs)}</td>
                  <td className={cell}>{formatMoney(row.balanceBs)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
