import { useEffect, useState, type FormEvent } from 'react';
import type { MasterProductInput } from '@importadora/shared-types';
import { messageOf } from '../api/errors';
import {
  createMasterProduct,
  listMasterProducts,
  updateMasterProduct,
  type MasterProductRow,
} from '../api/products';
import { formatBs } from '../lib/money';
import { currentRole } from '../lib/session';

const inputClass =
  'mt-1 w-full rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700';

interface FormState {
  internalCode: string;
  description: string;
  brand: string;
  compatibleVehicle: string;
  referenceOem: string;
  active: boolean;
}

const EMPTY_FORM: FormState = {
  internalCode: '',
  description: '',
  brand: '',
  compatibleVehicle: '',
  referenceOem: '',
  active: true,
};

function payloadOf(form: FormState): MasterProductInput {
  return {
    internalCode: form.internalCode.trim(),
    description: form.description.trim(),
    brand: form.brand.trim() === '' ? null : form.brand.trim(),
    compatibleVehicle:
      form.compatibleVehicle.trim() === '' ? null : form.compatibleVehicle.trim(),
    referenceOem: form.referenceOem.trim() === '' ? null : form.referenceOem.trim(),
    active: form.active,
  };
}

/**
 * ABM de productos maestros. ADMIN ve y edita; APPROVER solo lee y nunca
 * recibe costos ni precios (el backend omite esas claves del JSON).
 */
export default function Products() {
  const isAdmin = currentRole() === 'ADMIN';
  const [items, setItems] = useState<MasterProductRow[]>([]);
  const [query, setQuery] = useState('');
  const [applied, setApplied] = useState('');
  const [active, setActive] = useState(true);
  const [page, setPage] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [editingId, setEditingId] = useState<number | null>(null);
  const [form, setForm] = useState<FormState | null>(null);
  const [saving, setSaving] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setBusy(true);
    setError(null);
    listMasterProducts(applied, active, page)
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
  }, [applied, active, page, reloadKey]);

  function handleSearch(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    setPage(0);
    setApplied(query.trim());
  }

  function startCreate(): void {
    setEditingId(null);
    setForm({ ...EMPTY_FORM });
    setNotice(null);
  }

  function startEdit(product: MasterProductRow): void {
    setEditingId(product.id);
    setForm({
      internalCode: product.internalCode,
      description: product.description,
      brand: product.brand ?? '',
      compatibleVehicle: product.compatibleVehicle ?? '',
      referenceOem: product.referenceOem ?? '',
      active: product.active,
    });
    setNotice(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (form === null) {
      return;
    }
    setSaving(true);
    setError(null);
    try {
      if (editingId === null) {
        await createMasterProduct(payloadOf(form));
        setNotice('Producto creado.');
      } else {
        await updateMasterProduct(editingId, payloadOf(form));
        setNotice('Producto actualizado.');
      }
      setForm(null);
      setEditingId(null);
      setReloadKey((current) => current + 1);
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setSaving(false);
    }
  }

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-3xl font-bold text-slate-900">Productos</h1>
          <p className="mt-2 text-lg text-slate-600">
            {isAdmin
              ? 'ABM de productos maestros. El código interno no cambia después de crear.'
              : 'Consulta de productos maestros, sin costos ni precios.'}
          </p>
        </div>
        {isAdmin && (
          <button
            type="button"
            onClick={startCreate}
            className="rounded-xl bg-slate-900 px-5 py-3 text-base font-semibold text-white"
          >
            Nuevo producto
          </button>
        )}
      </div>

      <form onSubmit={handleSearch} className="mt-6 flex flex-wrap gap-3">
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Código, descripción, marca u OEM"
          className="min-w-0 flex-1 rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900"
        />
        <select
          value={active ? 'true' : 'false'}
          onChange={(event) => {
            setPage(0);
            setActive(event.target.value === 'true');
          }}
          disabled={!isAdmin}
          className="rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900 disabled:bg-slate-100"
        >
          <option value="true">Activos</option>
          <option value="false">Inactivos</option>
        </select>
        <button
          type="submit"
          className="rounded-xl bg-slate-900 px-6 py-3 text-base font-semibold text-white"
        >
          Buscar
        </button>
      </form>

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

      {form !== null && (
        <form
          onSubmit={(event) => void handleSubmit(event)}
          className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm"
        >
          <h2 className="text-xl font-semibold text-slate-900">
            {editingId === null ? 'Nuevo producto' : 'Editar producto'}
          </h2>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className="block text-sm font-medium text-slate-800">
              Código interno
              <input
                value={form.internalCode}
                onChange={(event) =>
                  setForm({ ...form, internalCode: event.target.value })
                }
                required
                maxLength={100}
                disabled={editingId !== null}
                className={`${inputClass} disabled:bg-slate-100`}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Descripción
              <input
                value={form.description}
                onChange={(event) =>
                  setForm({ ...form, description: event.target.value })
                }
                required
                maxLength={500}
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Marca
              <input
                value={form.brand}
                onChange={(event) => setForm({ ...form, brand: event.target.value })}
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Vehículo compatible
              <input
                value={form.compatibleVehicle}
                onChange={(event) =>
                  setForm({ ...form, compatibleVehicle: event.target.value })
                }
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Referencia OEM
              <input
                value={form.referenceOem}
                onChange={(event) =>
                  setForm({ ...form, referenceOem: event.target.value })
                }
                className={inputClass}
              />
            </label>
            <label className="mt-6 flex items-center gap-2 text-sm font-medium text-slate-800">
              <input
                type="checkbox"
                checked={form.active}
                onChange={(event) => setForm({ ...form, active: event.target.checked })}
                className="h-5 w-5"
              />
              Activo
            </label>
          </div>
          <div className="mt-5 flex gap-2">
            <button
              type="submit"
              disabled={saving}
              className="rounded-xl bg-slate-900 px-6 py-3 text-base font-semibold text-white disabled:opacity-50"
            >
              {saving ? 'Guardando…' : 'Guardar'}
            </button>
            <button
              type="button"
              onClick={() => {
                setForm(null);
                setEditingId(null);
              }}
              className="rounded-xl border border-slate-300 px-6 py-3 text-base font-medium text-slate-700"
            >
              Cancelar
            </button>
          </div>
        </form>
      )}

      <p className="mt-4 text-sm text-slate-500">
        {busy ? 'Cargando…' : `${totalElements} producto(s)`}
      </p>

      <div className="mt-2 overflow-x-auto rounded-2xl border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th className="px-3 py-2 font-medium">Código</th>
              <th className="px-3 py-2 font-medium">Descripción</th>
              <th className="px-3 py-2 font-medium">Marca</th>
              <th className="px-3 py-2 font-medium">Vehículo</th>
              <th className="px-3 py-2 font-medium">OEM</th>
              {isAdmin && <th className="px-3 py-2 font-medium">Precio Bs</th>}
              <th className="px-3 py-2 font-medium">Estado</th>
              {isAdmin && <th className="px-3 py-2 font-medium" />}
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !busy && (
              <tr>
                <td colSpan={isAdmin ? 8 : 6} className="px-3 py-8 text-center text-slate-500">
                  Sin resultados.
                </td>
              </tr>
            )}
            {items.map((product) => (
              <tr key={product.id} className="border-t border-slate-100">
                <td className="px-3 py-2 font-mono text-slate-900">{product.internalCode}</td>
                <td className="px-3 py-2 text-slate-900">{product.description}</td>
                <td className="px-3 py-2 text-slate-600">{product.brand ?? '—'}</td>
                <td className="px-3 py-2 text-slate-600">
                  {product.compatibleVehicle ?? '—'}
                </td>
                <td className="px-3 py-2 text-slate-600">{product.referenceOem ?? '—'}</td>
                {isAdmin && (
                  <td className="px-3 py-2 font-medium text-slate-900">
                    {formatBs(product.salePriceBs ?? null)}
                  </td>
                )}
                <td className="px-3 py-2">
                  <span
                    className={
                      product.active
                        ? 'rounded-lg bg-emerald-100 px-2 py-1 text-xs font-medium text-emerald-900'
                        : 'rounded-lg bg-slate-200 px-2 py-1 text-xs font-medium text-slate-700'
                    }
                  >
                    {product.active ? 'Activo' : 'Inactivo'}
                  </span>
                </td>
                {isAdmin && (
                  <td className="px-3 py-2 text-right">
                    <button
                      type="button"
                      onClick={() => startEdit(product)}
                      className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                    >
                      Editar
                    </button>
                  </td>
                )}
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
    </main>
  );
}
