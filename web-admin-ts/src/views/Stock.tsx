import { useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { StockLocation } from '@importadora/shared-types';
import { messageOf } from '../api/errors';
import {
  adjustStock,
  getSettings,
  listStock,
  listStockMovements,
  updateReservationTtl,
  type MovementSummary,
  type StockSummary,
} from '../api/stock';
import Modal from '../components/Modal';
import { formatDateTime, locationTypeLabel } from '../lib/format';

const LOCATIONS: StockLocation[] = ['MAIN_STORE', 'REGIONAL_DISTRIBUTOR', 'IN_TRANSIT'];

const inputClass =
  'mt-2 w-full rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-700';

interface AdjustForm {
  delta: string;
  minQuantity: string;
  note: string;
}

/** Stock por ubicacion, ajustes atomicos y movimientos (spec 4.3-4.5). */
export default function Stock() {
  const [searchParams] = useSearchParams();
  const paramLowStock = searchParams.get('lowStock') === 'true';

  const [query, setQuery] = useState('');
  const [applied, setApplied] = useState('');
  const [location, setLocation] = useState<StockLocation | ''>('');
  const [lowStock, setLowStock] = useState(paramLowStock);
  const [page, setPage] = useState(0);
  const [rows, setRows] = useState<StockSummary[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [adjustTarget, setAdjustTarget] = useState<StockSummary | null>(null);
  const [adjustForm, setAdjustForm] = useState<AdjustForm>({
    delta: '',
    minQuantity: '',
    note: '',
  });
  const [savingAdjust, setSavingAdjust] = useState(false);

  const [movementTarget, setMovementTarget] = useState<StockSummary | null>(null);
  const [movements, setMovements] = useState<MovementSummary[]>([]);
  const [movementPage, setMovementPage] = useState(0);
  const [movementPages, setMovementPages] = useState(0);
  const [movementTotal, setMovementTotal] = useState(0);
  const [movementsBusy, setMovementsBusy] = useState(false);
  const [movementError, setMovementError] = useState<string | null>(null);

  const [ttl, setTtl] = useState('');
  const [savingTtl, setSavingTtl] = useState(false);

  useEffect(() => {
    setLowStock(paramLowStock);
  }, [paramLowStock]);

  useEffect(() => {
    let cancelled = false;
    setBusy(true);
    setError(null);
    listStock({ q: applied, locationType: location, lowStock, page })
      .then((result) => {
        if (cancelled) {
          return;
        }
        setRows(result.content);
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
  }, [applied, location, lowStock, page, reloadKey]);

  useEffect(() => {
    let cancelled = false;
    getSettings()
      .then((result) => {
        if (!cancelled) {
          setTtl(String(result.reservationTtlHours));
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
  }, []);

  useEffect(() => {
    if (movementTarget === null) {
      return;
    }
    let cancelled = false;
    setMovementsBusy(true);
    setMovementError(null);
    listStockMovements(movementTarget.productId, movementPage)
      .then((result) => {
        if (cancelled) {
          return;
        }
        setMovements(result.content);
        setMovementTotal(result.totalElements);
        setMovementPages(result.totalPages);
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setMovementError(messageOf(err));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setMovementsBusy(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [movementTarget, movementPage, reloadKey]);

  function handleSearch(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    setPage(0);
    setApplied(query.trim());
  }

  function openAdjust(row: StockSummary): void {
    setAdjustTarget(row);
    setAdjustForm({ delta: '', minQuantity: String(row.minQuantity), note: '' });
    setNotice(null);
  }

  function openMovements(row: StockSummary): void {
    setMovementTarget(row);
    setMovementPage(0);
    setMovements([]);
  }

  async function handleAdjust(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (adjustTarget === null) {
      return;
    }
    const delta = Number(adjustForm.delta);
    if (adjustForm.delta.trim() === '' || !Number.isInteger(delta) || delta === 0) {
      setError('El ajuste debe ser un número entero distinto de cero');
      return;
    }
    const minQuantity = adjustForm.minQuantity.trim();
    if (minQuantity !== '' && (!Number.isInteger(Number(minQuantity)) || Number(minQuantity) < 0)) {
      setError('El mínimo debe ser un entero mayor o igual a cero');
      return;
    }

    setSavingAdjust(true);
    setError(null);
    try {
      await adjustStock({
        productId: adjustTarget.productId,
        locationType: adjustTarget.locationType,
        distributorId: adjustTarget.distributorId,
        quantityDelta: delta,
        minQuantity: minQuantity === '' ? null : Number(minQuantity),
        note: adjustForm.note.trim() === '' ? null : adjustForm.note.trim(),
      });
      setAdjustTarget(null);
      setNotice('Stock ajustado. Se registró el movimiento.');
      setReloadKey((current) => current + 1);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setSavingAdjust(false);
    }
  }

  async function handleTtl(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const hours = Number(ttl);
    if (!Number.isInteger(hours) || hours < 1 || hours > 720) {
      setError('La retención debe estar entre 1 y 720 horas');
      return;
    }
    setSavingTtl(true);
    setError(null);
    try {
      const result = await updateReservationTtl(hours);
      setTtl(String(result.reservationTtlHours));
      setNotice('Retención de reservas actualizada.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setSavingTtl(false);
    }
  }

  return (
    <main className="mx-auto max-w-6xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Stock</h1>
      <p className="mt-2 text-lg text-slate-600">
        Existencias por ubicación, ajustes manuales y bitácora de movimientos.
      </p>

      <form onSubmit={handleSearch} className="mt-6 flex flex-wrap gap-3">
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Código, descripción o marca"
          className="min-w-0 flex-1 rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900"
        />
        <select
          value={location}
          onChange={(event) => {
            setPage(0);
            setLocation(event.target.value as StockLocation | '');
          }}
          className="rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900"
        >
          <option value="">Todas las ubicaciones</option>
          {LOCATIONS.map((item) => (
            <option key={item} value={item}>
              {locationTypeLabel(item)}
            </option>
          ))}
        </select>
        <label className="flex items-center gap-2 text-sm font-medium text-slate-700">
          <input
            type="checkbox"
            checked={lowStock}
            onChange={(event) => {
              setPage(0);
              setLowStock(event.target.checked);
            }}
            className="h-4 w-4"
          />
          Solo bajo stock
        </label>
        <button
          type="submit"
          className="rounded-xl bg-slate-900 px-6 py-3 text-base font-semibold text-white"
        >
          Buscar
        </button>
      </form>

      <form
        onSubmit={(event) => void handleTtl(event)}
        className="mt-4 flex flex-wrap items-end gap-3 rounded-2xl border border-slate-200 bg-white p-4"
      >
        <label className="block text-sm font-medium text-slate-800">
          Retención de reservas (horas)
          <input
            inputMode="numeric"
            value={ttl}
            onChange={(event) => setTtl(event.target.value)}
            className="mt-1 w-32 rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700"
          />
        </label>
        <button
          type="submit"
          disabled={savingTtl}
          className="rounded-xl bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-50"
        >
          {savingTtl ? 'Guardando…' : 'Guardar retención'}
        </button>
        <p className="text-sm text-slate-500">Entre 1 y 720 horas.</p>
      </form>

      {error !== null && (
        <div role="alert" className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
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

      <p className="mt-4 text-sm text-slate-500">
        {busy ? 'Cargando…' : `${totalElements} registro(s) de stock`}
      </p>

      <div className="mt-2 overflow-x-auto rounded-2xl border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th className="px-3 py-2 font-medium">Producto</th>
              <th className="px-3 py-2 font-medium">Ubicación</th>
              <th className="px-3 py-2 text-right font-medium">Cantidad</th>
              <th className="px-3 py-2 text-right font-medium">Reservado</th>
              <th className="px-3 py-2 text-right font-medium">Disponible</th>
              <th className="px-3 py-2 text-right font-medium">Mínimo</th>
              <th className="px-3 py-2 text-right font-medium">Días</th>
              <th className="px-3 py-2 font-medium">Alerta</th>
              <th className="px-3 py-2 font-medium" />
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 && !busy && (
              <tr>
                <td colSpan={9} className="px-3 py-8 text-center text-slate-500">
                  Sin stock registrado
                </td>
              </tr>
            )}
            {rows.map((row) => (
              <tr key={row.stockId} className="border-t border-slate-100">
                <td className="px-3 py-2">
                  <p className="font-medium text-slate-900">{row.internalCode}</p>
                  <p className="text-slate-500">{row.description}</p>
                </td>
                <td className="px-3 py-2 text-slate-700">
                  {locationTypeLabel(row.locationType)}
                  {row.distributorName !== null && (
                    <span className="block text-slate-500">{row.distributorName}</span>
                  )}
                </td>
                <td className="px-3 py-2 text-right text-slate-900">{row.quantity}</td>
                <td className="px-3 py-2 text-right text-slate-700">{row.reserved}</td>
                <td className="px-3 py-2 text-right font-medium text-slate-900">{row.available}</td>
                <td className="px-3 py-2 text-right text-slate-700">{row.minQuantity}</td>
                <td className="px-3 py-2 text-right text-slate-700">{row.daysInStock ?? '—'}</td>
                <td className="px-3 py-2">
                  {row.lowStock ? (
                    <span className="rounded-lg bg-amber-100 px-2 py-1 text-xs font-medium text-amber-900">
                      Bajo stock
                    </span>
                  ) : (
                    <span className="text-slate-400">—</span>
                  )}
                </td>
                <td className="px-3 py-2 text-right">
                  <div className="flex justify-end gap-1">
                    <button
                      type="button"
                      onClick={() => openAdjust(row)}
                      className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                    >
                      Ajustar
                    </button>
                    <button
                      type="button"
                      onClick={() => openMovements(row)}
                      className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                    >
                      Movimientos
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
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

      {adjustTarget !== null && (
        <Modal title={`Ajustar ${adjustTarget.internalCode}`} onClose={() => setAdjustTarget(null)}>
          <form onSubmit={(event) => void handleAdjust(event)}>
            <p className="text-sm text-slate-600">
              {locationTypeLabel(adjustTarget.locationType)}
              {adjustTarget.distributorName !== null
                ? ` · ${adjustTarget.distributorName}`
                : ''}
              {' · '}
              actual {adjustTarget.quantity}
            </p>
            <label className="mt-4 block text-sm font-medium text-slate-800">
              Ajuste (positivo entra, negativo sale)
              <input
                inputMode="numeric"
                value={adjustForm.delta}
                onChange={(event) =>
                  setAdjustForm({ ...adjustForm, delta: event.target.value })
                }
                placeholder="0"
                required
                className={inputClass}
              />
            </label>
            <label className="mt-4 block text-sm font-medium text-slate-800">
              Mínimo (opcional)
              <input
                inputMode="numeric"
                value={adjustForm.minQuantity}
                onChange={(event) =>
                  setAdjustForm({ ...adjustForm, minQuantity: event.target.value })
                }
                className={inputClass}
              />
            </label>
            <label className="mt-4 block text-sm font-medium text-slate-800">
              Nota (opcional)
              <input
                value={adjustForm.note}
                onChange={(event) => setAdjustForm({ ...adjustForm, note: event.target.value })}
                placeholder="Motivo del ajuste"
                className={inputClass}
              />
            </label>
            <div className="mt-6 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setAdjustTarget(null)}
                className="rounded-xl border border-slate-300 px-5 py-2.5 text-sm font-medium text-slate-700"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={savingAdjust}
                className="rounded-xl bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-50"
              >
                {savingAdjust ? 'Guardando…' : 'Aplicar ajuste'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {movementTarget !== null && (
        <Modal
          title={`Movimientos ${movementTarget.internalCode}`}
          onClose={() => setMovementTarget(null)}
        >
          {movementError !== null && (
            <p role="alert" className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
              {movementError}
            </p>
          )}
          <p className="text-sm text-slate-500">
            {movementsBusy ? 'Cargando…' : `${movementTotal} movimiento(s)`}
          </p>
          {movements.length === 0 && !movementsBusy && (
            <p className="mt-4 text-center text-slate-500">Sin movimientos registrados.</p>
          )}
          <ul className="mt-3 max-h-80 divide-y divide-slate-100 overflow-y-auto">
            {movements.map((movement) => (
              <li key={movement.id} className="py-2">
                <p className="text-sm font-medium text-slate-900">
                  {movement.movementType} · {movement.quantity > 0 ? '+' : ''}
                  {movement.quantity}
                </p>
                <p className="text-xs text-slate-500">
                  {formatDateTime(movement.createdAt)}
                  {movement.note !== null ? ` · ${movement.note}` : ''}
                </p>
              </li>
            ))}
          </ul>
          {movementPages > 1 && (
            <div className="mt-4 flex items-center justify-between gap-2">
              <button
                type="button"
                disabled={movementPage === 0 || movementsBusy}
                onClick={() => setMovementPage((current) => Math.max(current - 1, 0))}
                className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium disabled:opacity-50"
              >
                Anterior
              </button>
              <span className="text-sm text-slate-600">
                {movementPage + 1} / {movementPages}
              </span>
              <button
                type="button"
                disabled={movementPage + 1 >= movementPages || movementsBusy}
                onClick={() => setMovementPage((current) => current + 1)}
                className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium disabled:opacity-50"
              >
                Siguiente
              </button>
            </div>
          )}
        </Modal>
      )}
    </main>
  );
}
