import { useEffect, useState, type FormEvent } from 'react';
import type {
  RegionalDistributorInput,
  RegionalDistributorResponse,
} from '@importadora/shared-types';
import {
  createRegionalDistributor,
  listRegionalDistributors,
  updateRegionalDistributor,
} from '../api/admin';
import { messageOf } from '../api/errors';
import { currentRole } from '../lib/session';

const inputClass =
  'mt-1 w-full rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700';

interface FormState {
  name: string;
  zone: string;
  active: boolean;
}

const EMPTY_FORM: FormState = { name: '', zone: '', active: true };

function payloadOf(form: FormState): RegionalDistributorInput {
  return {
    name: form.name.trim(),
    zone: form.zone.trim(),
    active: form.active,
  };
}

/** ABM de distribuidores regionales: escritura ADMIN; APPROVER solo activos. */
export default function RegionalDistributors() {
  const isAdmin = currentRole() === 'ADMIN';
  const [items, setItems] = useState<RegionalDistributorResponse[]>([]);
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
    listRegionalDistributors(applied, active, page)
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

  function startEdit(distributor: RegionalDistributorResponse): void {
    setEditingId(distributor.id);
    setForm({
      name: distributor.name,
      zone: distributor.zone,
      active: distributor.active,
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
        await createRegionalDistributor(payloadOf(form));
        setNotice('Distribuidor creado.');
      } else {
        await updateRegionalDistributor(editingId, payloadOf(form));
        setNotice('Distribuidor actualizado.');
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
          <h1 className="text-3xl font-bold text-slate-900">Distribuidores</h1>
          <p className="mt-2 text-lg text-slate-600">
            {isAdmin
              ? 'Alta, edición y baja lógica de distribuidores regionales.'
              : 'Consulta de distribuidores activos por zona.'}
          </p>
        </div>
        {isAdmin && (
          <button
            type="button"
            onClick={startCreate}
            className="rounded-xl bg-slate-900 px-5 py-3 text-base font-semibold text-white"
          >
            Nuevo distribuidor
          </button>
        )}
      </div>

      <form onSubmit={handleSearch} className="mt-6 flex flex-wrap gap-3">
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Nombre o zona"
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
            {editingId === null ? 'Nuevo distribuidor' : 'Editar distribuidor'}
          </h2>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className="block text-sm font-medium text-slate-800">
              Nombre
              <input
                value={form.name}
                onChange={(event) => setForm({ ...form, name: event.target.value })}
                required
                minLength={2}
                maxLength={150}
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Zona
              <input
                value={form.zone}
                onChange={(event) => setForm({ ...form, zone: event.target.value })}
                required
                minLength={2}
                maxLength={100}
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
        {busy ? 'Cargando…' : `${totalElements} distribuidor(es)`}
      </p>

      <div className="mt-2 overflow-x-auto rounded-2xl border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th className="px-3 py-2 font-medium">Nombre</th>
              <th className="px-3 py-2 font-medium">Zona</th>
              <th className="px-3 py-2 font-medium">Estado</th>
              {isAdmin && <th className="px-3 py-2 font-medium" />}
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !busy && (
              <tr>
                <td colSpan={isAdmin ? 4 : 3} className="px-3 py-8 text-center text-slate-500">
                  Sin resultados.
                </td>
              </tr>
            )}
            {items.map((distributor) => (
              <tr key={distributor.id} className="border-t border-slate-100">
                <td className="px-3 py-2 text-slate-900">{distributor.name}</td>
                <td className="px-3 py-2 text-slate-600">{distributor.zone}</td>
                <td className="px-3 py-2">
                  <span
                    className={
                      distributor.active
                        ? 'rounded-lg bg-emerald-100 px-2 py-1 text-xs font-medium text-emerald-900'
                        : 'rounded-lg bg-slate-200 px-2 py-1 text-xs font-medium text-slate-700'
                    }
                  >
                    {distributor.active ? 'Activo' : 'Inactivo'}
                  </span>
                </td>
                {isAdmin && (
                  <td className="px-3 py-2 text-right">
                    <button
                      type="button"
                      onClick={() => startEdit(distributor)}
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
