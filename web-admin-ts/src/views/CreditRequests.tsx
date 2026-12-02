import { useEffect, useState } from 'react';
import type { CreditStatus } from '@importadora/shared-types';
import {
  approveCreditRequest,
  listCreditRequests,
  rejectCreditRequest,
  type CreditRequestSummary,
} from '../api/credits';
import { messageOf } from '../api/errors';
import { formatBs } from '../lib/money';

const FILTERS: { value: CreditStatus | ''; label: string }[] = [
  { value: 'PENDING', label: 'Pendientes' },
  { value: 'APPROVED', label: 'Aprobadas' },
  { value: 'REJECTED', label: 'Rechazadas' },
  { value: '', label: 'Todas' },
];

function formatDate(value: string): string {
  return new Intl.DateTimeFormat('es-BO', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(new Date(value));
}

/** Cola de aprobación de crédito: una tarjeta por pedido, decisión explícita. */
export default function CreditRequests() {
  const [status, setStatus] = useState<CreditStatus | ''>('PENDING');
  const [page, setPage] = useState(0);
  const [items, setItems] = useState<CreditRequestSummary[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const [actionId, setActionId] = useState<number | null>(null);
  const [rejectingId, setRejectingId] = useState<number | null>(null);
  const [reason, setReason] = useState('');

  useEffect(() => {
    let cancelled = false;
    setBusy(true);
    setError(null);
    listCreditRequests(status, page)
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
  }, [status, page, reloadKey]);

  function refresh(message: string): void {
    setNotice(message);
    setRejectingId(null);
    setReason('');
    setReloadKey((current) => current + 1);
  }

  async function handleApprove(id: number): Promise<void> {
    setActionId(id);
    setError(null);
    try {
      await approveCreditRequest(id);
      refresh('Crédito aprobado. El pedido quedó confirmado.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setActionId(null);
    }
  }

  async function handleReject(id: number): Promise<void> {
    if (reason.trim() === '') {
      setError('Escribí el motivo del rechazo.');
      return;
    }
    setActionId(id);
    setError(null);
    try {
      await rejectCreditRequest(id, reason.trim());
      refresh('Crédito rechazado. El pedido quedó cancelado.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setActionId(null);
    }
  }

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Créditos</h1>
      <p className="mt-2 text-lg text-slate-600">
        Aprobar o rechazar solicitudes, una por una. El límite y el saldo son informativos.
      </p>

      <div className="mt-6 flex flex-wrap gap-2">
        {FILTERS.map((filter) => (
          <button
            key={filter.label}
            type="button"
            onClick={() => {
              setStatus(filter.value);
              setPage(0);
            }}
            className={
              status === filter.value
                ? 'rounded-xl bg-slate-900 px-4 py-2 text-base font-semibold text-white'
                : 'rounded-xl border border-slate-300 px-4 py-2 text-base font-medium text-slate-700'
            }
          >
            {filter.label}
          </button>
        ))}
      </div>

      {error !== null && (
        <p role="alert" className="mt-4 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
          {error}
        </p>
      )}
      {notice !== null && (
        <p role="status" className="mt-4 rounded-xl bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          {notice}
        </p>
      )}

      <p className="mt-4 text-sm text-slate-500">
        {busy ? 'Cargando…' : `${totalElements} solicitud(es)`}
      </p>

      {items.length === 0 && !busy && (
        <p className="mt-4 rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
          No hay solicitudes en esta vista.
        </p>
      )}

      <div className="mt-4 space-y-4">
        {items.map((request) => (
          <article key={request.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-xl font-semibold text-slate-900">
                  {request.customerName ?? 'Cliente'}
                </h2>
                <p className="mt-1 text-sm text-slate-600">
                  Pedido #{request.order?.id ?? '—'} · {formatDate(request.createdAt)}
                </p>
              </div>
              <div className="text-right">
                <p className="text-2xl font-bold text-slate-900">
                  {formatBs(request.order?.totalBs ?? null)}
                </p>
                <p className="text-sm text-slate-500">
                  Límite {formatBs(request.creditLimitBs)} · Saldo {formatBs(request.currentBalanceBs)}
                </p>
              </div>
            </div>

            {request.order !== null && request.order.lines.length > 0 && (
              <ul className="mt-3 divide-y divide-slate-100 border-t border-slate-100 text-sm">
                {request.order.lines.map((line) => (
                  <li key={line.productId} className="flex justify-between gap-3 py-2">
                    <span className="text-slate-700">
                      {line.quantity} × {line.internalCode ?? line.productId}
                      {line.description !== null ? ` — ${line.description}` : ''}
                    </span>
                    <span className="font-medium text-slate-900">{formatBs(line.lineTotalBs)}</span>
                  </li>
                ))}
              </ul>
            )}

            {request.status === 'PENDING' ? (
              <div className="mt-4">
                <div className="flex flex-wrap gap-3">
                  <button
                    type="button"
                    disabled={actionId !== null}
                    onClick={() => void handleApprove(request.id)}
                    className="rounded-xl bg-emerald-700 px-6 py-3 text-base font-semibold text-white disabled:opacity-50"
                  >
                    Aprobar
                  </button>
                  <button
                    type="button"
                    disabled={actionId !== null}
                    onClick={() => {
                      setRejectingId(rejectingId === request.id ? null : request.id);
                      setReason('');
                      setError(null);
                    }}
                    className="rounded-xl border border-red-300 px-6 py-3 text-base font-semibold text-red-700 disabled:opacity-50"
                  >
                    Rechazar
                  </button>
                </div>

                {rejectingId === request.id && (
                  <div className="mt-3 rounded-xl bg-red-50 p-4">
                    <label className="block text-sm font-medium text-red-900" htmlFor={`reason-${request.id}`}>
                      Motivo del rechazo
                    </label>
                    <textarea
                      id={`reason-${request.id}`}
                      value={reason}
                      onChange={(event) => setReason(event.target.value)}
                      rows={2}
                      className="mt-2 w-full rounded-lg border border-red-200 px-3 py-2 text-base outline-none focus:border-red-700"
                    />
                    <div className="mt-3 flex gap-3">
                      <button
                        type="button"
                        disabled={actionId !== null}
                        onClick={() => void handleReject(request.id)}
                        className="rounded-lg bg-red-700 px-5 py-2 text-base font-semibold text-white disabled:opacity-50"
                      >
                        Confirmar rechazo
                      </button>
                      <button
                        type="button"
                        onClick={() => setRejectingId(null)}
                        className="rounded-lg px-5 py-2 text-base font-medium text-slate-700"
                      >
                        Cancelar
                      </button>
                    </div>
                  </div>
                )}
              </div>
            ) : (
              <p className="mt-4 text-sm font-medium text-slate-700">
                {request.status === 'APPROVED' ? 'Aprobada' : 'Rechazada'}
                {request.rejectionReason !== null ? `: ${request.rejectionReason}` : ''}
              </p>
            )}
          </article>
        ))}
      </div>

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
