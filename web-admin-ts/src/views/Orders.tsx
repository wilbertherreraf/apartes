import { useEffect, useState } from 'react';
import type { OrderStatus, OrderType } from '@importadora/shared-types';
import { listDistributors, type DistributorSummary } from '../api/distributors';
import { messageOf } from '../api/errors';
import {
  assignOrderDistributor,
  confirmOrder,
  deliverOrder,
  listOrders,
  returnOrder,
  type OrderSummary,
} from '../api/orders';
import { formatBs } from '../lib/money';
import { currentRole } from '../lib/session';

const TYPE_LABELS: Record<OrderType, string> = {
  SALE: 'Venta',
  CREDIT: 'Crédito',
  SAMPLE: 'Muestra',
};

const STATUS_LABELS: Record<OrderStatus, string> = {
  PENDING: 'Pendiente',
  CONFIRMED: 'Confirmado',
  DELIVERED: 'Entregado',
  CANCELLED: 'Cancelado',
};

function statusClass(status: OrderStatus): string {
  switch (status) {
    case 'CONFIRMED':
    case 'DELIVERED':
      return 'bg-emerald-100 text-emerald-900';
    case 'CANCELLED':
      return 'bg-red-100 text-red-900';
    default:
      return 'bg-amber-100 text-amber-900';
  }
}

function formatDate(value: string): string {
  return new Intl.DateTimeFormat('es-BO', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(new Date(value));
}

const selectClass =
  'rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-slate-700';

/**
 * Pedidos que llegan del móvil. ADMIN confirma y asigna reparto; el
 * DISTRIBUTOR solo ve los pedidos que tenga asignados.
 */
export default function Orders() {
  const isAdmin = currentRole() === 'ADMIN';
  const [page, setPage] = useState(0);
  const [items, setItems] = useState<OrderSummary[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirmingId, setConfirmingId] = useState<number | null>(null);
  const [assigningId, setAssigningId] = useState<number | null>(null);
  const [deliveringId, setDeliveringId] = useState<number | null>(null);
  const [returningId, setReturningId] = useState<number | null>(null);
  const [distributors, setDistributors] = useState<DistributorSummary[]>([]);
  const [choice, setChoice] = useState<Record<number, string>>({});
  const [pins, setPins] = useState<Record<number, string>>({});
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isAdmin) {
      return;
    }
    listDistributors()
      .then(setDistributors)
      .catch((err: unknown) => setError(messageOf(err)));
  }, [isAdmin]);

  useEffect(() => {
    let cancelled = false;
    setBusy(true);
    setError(null);
    listOrders(page)
      .then((result) => {
        if (cancelled) {
          return;
        }
        setItems(result.content);
        setTotalElements(result.totalElements);
        setTotalPages(result.totalPages);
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
  }, [page, reloadKey]);

  async function handleConfirm(order: OrderSummary): Promise<void> {
    setConfirmingId(order.id);
    setError(null);
    try {
      await confirmOrder(order.id);
      setReloadKey((current) => current + 1);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setConfirmingId(null);
    }
  }

  async function handleAssign(order: OrderSummary): Promise<void> {
    const distributorId = Number(choice[order.id] ?? '');
    if (!Number.isInteger(distributorId) || distributorId <= 0) {
      setError('Elegí un distribuidor para el reparto');
      return;
    }
    setAssigningId(order.id);
    setError(null);
    try {
      await assignOrderDistributor(order.id, distributorId);
      setReloadKey((current) => current + 1);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setAssigningId(null);
    }
  }

  async function handleDeliver(order: OrderSummary): Promise<void> {
    const pin = (pins[order.id] ?? '').trim();
    if (!/^\d{4,6}$/.test(pin)) {
      setError('El PIN tiene 4 a 6 dígitos');
      return;
    }
    setDeliveringId(order.id);
    setError(null);
    try {
      await deliverOrder(order.id, pin);
      setPins((current) => ({ ...current, [order.id]: '' }));
      setReloadKey((current) => current + 1);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setDeliveringId(null);
    }
  }

  async function handleReturn(order: OrderSummary): Promise<void> {
    const pin = (pins[order.id] ?? '').trim();
    if (!/^\d{4,6}$/.test(pin)) {
      setError('El PIN tiene 4 a 6 dígitos');
      return;
    }
    setReturningId(order.id);
    setError(null);
    try {
      await returnOrder(order.id, pin);
      setPins((current) => ({ ...current, [order.id]: '' }));
      setReloadKey((current) => current + 1);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setReturningId(null);
    }
  }

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Pedidos</h1>
      <p className="mt-2 text-lg text-slate-600">
        {isAdmin
          ? 'Lo que piden las tiendas desde el móvil. Los pedidos a crédito se deciden en Créditos.'
          : 'Los pedidos que el importador te asignó para entregar.'}
      </p>

      <div className="mt-6 flex flex-wrap items-center gap-3">
        <button
          type="button"
          onClick={() => setReloadKey((current) => current + 1)}
          disabled={busy}
          className="rounded-xl border border-slate-300 px-5 py-3 text-base font-medium text-slate-700 disabled:opacity-50"
        >
          Actualizar
        </button>
        <span className="text-sm text-slate-500">
          {busy ? 'Cargando…' : `${totalElements} pedido(s)`}
        </span>
      </div>

      {error !== null && (
        <p role="alert" className="mt-4 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
          {error}
        </p>
      )}

      {!busy && items.length === 0 && (
        <p className="mt-6 rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
          {isAdmin ? 'Todavía no hay pedidos.' : 'No tenés pedidos asignados.'}
        </p>
      )}

      <ul className="mt-4 space-y-3">
        {items.map((order) => (
          <li key={order.id} className="rounded-2xl border border-slate-200 bg-white p-4">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div>
                <p className="text-base font-semibold text-slate-900">
                  {order.customerName ?? `Cliente #${order.id}`}
                </p>
                <p className="text-sm text-slate-500">
                  Pedido #{order.id} · {TYPE_LABELS[order.type]} · {formatDate(order.createdAt)}
                </p>
              </div>
              <span
                className={`rounded-lg px-3 py-1 text-sm font-medium ${statusClass(order.status)}`}
              >
                {STATUS_LABELS[order.status]}
              </span>
            </div>

            <ul className="mt-3 divide-y divide-slate-100">
              {order.lines.map((line) => (
                <li
                  key={`${order.id}-${line.productId}`}
                  className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm"
                >
                  <span className="text-slate-800">
                    {line.quantity} × {line.internalCode ?? line.productId}
                    {line.description !== null ? ` — ${line.description}` : ''}
                  </span>
                  <span className="font-medium text-slate-900">{formatBs(line.lineTotalBs)}</span>
                </li>
              ))}
            </ul>

            <p className="mt-2 text-right text-lg font-semibold text-slate-900">
              Total: {formatBs(order.totalBs)}
            </p>

            {order.distributorName !== null && (
              <p className="mt-2 text-sm text-slate-600">
                Reparto: <span className="font-medium text-slate-800">{order.distributorName}</span>
              </p>
            )}

            {isAdmin && order.status === 'PENDING' && order.type !== 'CREDIT' && (
              <div className="mt-3 flex justify-end">
                <button
                  type="button"
                  onClick={() => void handleConfirm(order)}
                  disabled={confirmingId === order.id}
                  className="rounded-xl bg-slate-900 px-5 py-2 text-sm font-semibold text-white disabled:opacity-50"
                >
                  {confirmingId === order.id ? 'Confirmando…' : 'Confirmar'}
                </button>
              </div>
            )}

            {isAdmin && order.status === 'CONFIRMED' && order.distributorId === null && (
              <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
                <label className="text-sm text-slate-600" htmlFor={`distributor-${order.id}`}>
                  Reparto
                </label>
                <select
                  id={`distributor-${order.id}`}
                  value={choice[order.id] ?? ''}
                  onChange={(event) =>
                    setChoice((current) => ({ ...current, [order.id]: event.target.value }))
                  }
                  className={selectClass}
                >
                  <option value="">Elegí distribuidor</option>
                  {distributors.map((distributor) => (
                    <option key={distributor.id} value={distributor.id}>
                      {distributor.name} · {distributor.zone}
                    </option>
                  ))}
                </select>
                <button
                  type="button"
                  onClick={() => void handleAssign(order)}
                  disabled={assigningId === order.id}
                  className="rounded-xl border border-slate-300 px-4 py-2 text-sm font-semibold text-slate-700 disabled:opacity-50"
                >
                  {assigningId === order.id ? 'Asignando…' : 'Asignar'}
                </button>
              </div>
            )}

            {(order.status === 'CONFIRMED' || order.status === 'DELIVERED') &&
              order.distributorId !== null && (
                <div className="mt-3 flex flex-wrap items-end justify-end gap-2">
                  <div>
                    <label
                      className="block text-sm text-slate-600"
                      htmlFor={`pin-${order.id}`}
                    >
                      PIN del cliente
                    </label>
                    <input
                      id={`pin-${order.id}`}
                      type="password"
                      inputMode="numeric"
                      autoComplete="one-time-code"
                      maxLength={6}
                      value={pins[order.id] ?? ''}
                      onChange={(event) =>
                        setPins((current) => ({
                          ...current,
                          [order.id]: event.target.value.replace(/\D/g, ''),
                        }))
                      }
                      placeholder="4 a 6 dígitos"
                      className={`${selectClass} mt-1 w-32`}
                    />
                  </div>
                  {order.status === 'CONFIRMED' ? (
                    <button
                      type="button"
                      onClick={() => void handleDeliver(order)}
                      disabled={deliveringId === order.id}
                      className="rounded-xl bg-emerald-700 px-4 py-2 text-sm font-semibold text-white disabled:opacity-50"
                    >
                      {deliveringId === order.id ? 'Entregando…' : 'Entregar'}
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() => void handleReturn(order)}
                      disabled={returningId === order.id}
                      className="rounded-xl border border-red-300 px-4 py-2 text-sm font-semibold text-red-700 disabled:opacity-50"
                    >
                      {returningId === order.id ? 'Devolviendo…' : 'Devolver'}
                    </button>
                  )}
                </div>
              )}
          </li>
        ))}
      </ul>

      {totalPages > 1 && (
        <div className="mt-4 flex items-center gap-3">
          <button
            type="button"
            disabled={page === 0 || busy}
            onClick={() => setPage((current) => Math.max(current - 1, 0))}
            className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium disabled:opacity-50"
          >
            Anterior
          </button>
          <span className="text-sm text-slate-600">
            Página {page + 1} de {totalPages}
          </span>
          <button
            type="button"
            disabled={page + 1 >= totalPages || busy}
            onClick={() => setPage((current) => current + 1)}
            className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium disabled:opacity-50"
          >
            Siguiente
          </button>
        </div>
      )}
    </main>
  );
}
