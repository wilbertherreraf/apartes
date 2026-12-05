import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router-dom';
import { getCustomerSummary, type CustomerSummaryDetail } from '../api/customers';
import { messageOf } from '../api/errors';
import {
  formatDate,
  formatDateTime,
  formatMoney,
  orderStatusLabel,
  orderTypeLabel,
  paymentMethodLabel,
  sampleStatusLabel,
} from '../lib/format';
import { currentRole } from '../lib/session';

type TabKey = 'orders' | 'payments' | 'samples';

const TABS: { key: TabKey; label: string }[] = [
  { key: 'orders', label: 'Pedidos' },
  { key: 'payments', label: 'Cobros' },
  { key: 'samples', label: 'Muestras' },
];

/** Arma el enlace de WhatsApp: solo digitos y prefijo 591 si falta. */
function whatsappUrl(phone: string): string {
  const digits = phone.replace(/\D/g, '');
  const withCountry = digits.startsWith('591') ? digits : `591${digits}`;
  return `https://wa.me/${withCountry}`;
}

function SummaryCard({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4">
      <p className="text-sm text-slate-500">{label}</p>
      <p className="mt-1 text-xl font-semibold text-slate-900">{value}</p>
    </div>
  );
}

function Empty({ text }: { text: string }) {
  return (
    <p className="rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
      {text}
    </p>
  );
}

const cell = 'px-3 py-2';
const headCell = 'px-3 py-2 font-medium';

/** Ficha 360 del cliente, solo lectura y solo ADMIN (spec 7.2, 9). */
export default function CustomerDetail() {
  const params = useParams<{ id: string }>();
  const customerId = Number(params.id);
  const [detail, setDetail] = useState<CustomerSummaryDetail | null>(null);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [tab, setTab] = useState<TabKey>('orders');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!Number.isInteger(customerId) || customerId <= 0) {
      setBusy(false);
      setError('Cliente inválido');
      return;
    }
    let cancelled = false;
    setBusy(true);
    setError(null);
    getCustomerSummary(customerId)
      .then((result) => {
        if (!cancelled) {
          setDetail(result);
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
  }, [customerId, reloadKey]);

  // El guard de rutas compara solo el primer segmento (/customers): el
  // APPROVER llegaria aqui, pero la ficha con saldos es solo del ADMIN.
  if (currentRole() !== 'ADMIN') {
    return <Navigate to="/customers" replace />;
  }

  if (busy) {
    return (
      <main className="mx-auto max-w-5xl px-4 py-10">
        <p className="text-slate-500">Cargando…</p>
      </main>
    );
  }

  if (detail === null) {
    return (
      <main className="mx-auto max-w-5xl px-4 py-10">
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800"
        >
          <span>{error ?? 'No se pudo cargar la ficha'}</span>
          <button
            type="button"
            onClick={() => setReloadKey((current) => current + 1)}
            className="rounded-lg border border-red-300 px-3 py-1.5 font-medium"
          >
            Reintentar
          </button>
        </div>
        <Link
          to="/customers"
          className="mt-4 inline-block rounded-xl border border-slate-300 px-5 py-2.5 text-sm font-medium text-slate-700"
        >
          Volver a clientes
        </Link>
      </main>
    );
  }

  const customer = detail.customer;
  const usage = detail.creditUsagePct;

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-3xl font-bold text-slate-900">{customer.ownerName}</h1>
          <p className="mt-2 text-lg text-slate-600">
            {customer.phone ?? 'Sin teléfono'}
            {customer.carnet !== null ? ` · CI ${customer.carnet}` : ''}
            {customer.zone !== null ? ` · ${customer.zone}` : ''}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {customer.phone !== null && (
            <a
              href={whatsappUrl(customer.phone)}
              target="_blank"
              rel="noreferrer"
              className="rounded-xl bg-emerald-700 px-5 py-2.5 text-sm font-semibold text-white"
            >
              WhatsApp
            </a>
          )}
          <Link
            to="/customers"
            className="rounded-xl border border-slate-300 px-5 py-2.5 text-sm font-medium text-slate-700"
          >
            Volver
          </Link>
        </div>
      </div>

      <div className="mt-4 flex flex-wrap items-center gap-2 text-sm">
        <span
          className={
            customer.active
              ? 'rounded-lg bg-emerald-100 px-2 py-1 font-medium text-emerald-900'
              : 'rounded-lg bg-slate-200 px-2 py-1 font-medium text-slate-700'
          }
        >
          {customer.active ? 'Activo' : 'Inactivo'}
        </span>
        <span className="text-slate-500">
          Último pedido: {formatDateTime(detail.lastOrderAt)} · Último pago:{' '}
          {formatDate(detail.lastPaymentAt)}
        </span>
      </div>

      <div className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <SummaryCard label="Saldo" value={formatMoney(detail.balanceBs)} />
        <SummaryCard label="Límite" value={formatMoney(detail.creditLimitBs)} />
        <SummaryCard
          label="Uso del crédito"
          value={usage === null ? '—' : `${formatMoney(usage)} %`}
        />
        <SummaryCard label="Muestras abiertas" value={String(detail.openSamples)} />
      </div>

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

      <section className="mt-4">
        {tab === 'orders' &&
          (detail.orders.length === 0 ? (
            <Empty text="Sin pedidos registrados" />
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    <th className={headCell}>Pedido</th>
                    <th className={headCell}>Fecha</th>
                    <th className={headCell}>Tipo</th>
                    <th className={headCell}>Estado</th>
                    <th className={headCell}>Total</th>
                  </tr>
                </thead>
                <tbody>
                  {detail.orders.map((order) => (
                    <tr key={order.id} className="border-t border-slate-100">
                      <td className={cell}>#{order.id}</td>
                      <td className={cell}>{formatDateTime(order.createdAt)}</td>
                      <td className={cell}>{orderTypeLabel(order.type)}</td>
                      <td className={cell}>{orderStatusLabel(order.status)}</td>
                      <td className={cell}>{formatMoney(order.totalBs)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))}

        {tab === 'payments' &&
          (detail.payments.length === 0 ? (
            <Empty text="Sin cobros registrados" />
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    <th className={headCell}>Fecha</th>
                    <th className={headCell}>Método</th>
                    <th className={headCell}>Referencia</th>
                    <th className={headCell}>Monto</th>
                  </tr>
                </thead>
                <tbody>
                  {detail.payments.map((payment) => (
                    <tr key={payment.id} className="border-t border-slate-100">
                      <td className={cell}>{formatDateTime(payment.paymentDate)}</td>
                      <td className={cell}>{paymentMethodLabel(payment.method)}</td>
                      <td className={cell}>{payment.reference ?? '—'}</td>
                      <td className={cell}>{formatMoney(payment.amountBs)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))}

        {tab === 'samples' &&
          (detail.samples.length === 0 ? (
            <Empty text="Sin muestras registradas" />
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    <th className={headCell}>Producto</th>
                    <th className={headCell}>Cantidad</th>
                    <th className={headCell}>Estado</th>
                    <th className={headCell}>Entregado</th>
                  </tr>
                </thead>
                <tbody>
                  {detail.samples.map((sample) => (
                    <tr key={sample.id} className="border-t border-slate-100">
                      <td className={cell}>{sample.internalCode ?? sample.productId}</td>
                      <td className={cell}>{sample.quantity}</td>
                      <td className={cell}>{sampleStatusLabel(sample.status)}</td>
                      <td className={cell}>{formatDateTime(sample.deliveredAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))}
      </section>
    </main>
  );
}
