import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import type { CustomerInput, CustomerResponse } from '@importadora/shared-types';
import {
  createCustomer,
  listCustomers,
  updateCustomer,
} from '../api/customers';
import { messageOf } from '../api/errors';
import { formatBs } from '../lib/money';
import { currentRole } from '../lib/session';

const inputClass =
  'mt-1 w-full rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700';

interface FormState {
  ownerName: string;
  zone: string;
  phone: string;
  carnet: string;
  informativeCreditLimit: string;
  pin: string;
  active: boolean;
}

const EMPTY_FORM: FormState = {
  ownerName: '',
  zone: '',
  phone: '',
  carnet: '',
  informativeCreditLimit: '',
  pin: '',
  active: true,
};

function payloadOf(form: FormState): CustomerInput {
  return {
    ownerName: form.ownerName.trim(),
    zone: form.zone.trim() === '' ? null : form.zone.trim(),
    phone: form.phone.trim() === '' ? null : form.phone.trim(),
    carnet: form.carnet.trim() === '' ? null : form.carnet.trim(),
    informativeCreditLimit:
      form.informativeCreditLimit.trim() === ''
        ? 0
        : Number(form.informativeCreditLimit.replace(',', '.')),
    ...(form.pin.trim() === '' ? {} : { pin: form.pin.trim() }),
    active: form.active,
  };
}

/** ABM de clientes: ADMIN escribe; APPROVER solo lee y sin saldos. */
export default function Customers() {
  const isAdmin = currentRole() === 'ADMIN';
  const [items, setItems] = useState<CustomerResponse[]>([]);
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
    listCustomers(applied, active, page)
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

  function startEdit(customer: CustomerResponse): void {
    setEditingId(customer.id);
    setForm({
      ownerName: customer.ownerName,
      zone: customer.zone ?? '',
      phone: customer.phone ?? '',
      carnet: customer.carnet ?? '',
      informativeCreditLimit:
        customer.informativeCreditLimit === undefined
          ? ''
          : String(customer.informativeCreditLimit),
      pin: '',
      active: customer.active,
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
        await createCustomer(payloadOf(form));
        setNotice('Cliente creado.');
      } else {
        await updateCustomer(editingId, payloadOf(form));
        setNotice('Cliente actualizado.');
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
          <h1 className="text-3xl font-bold text-slate-900">Clientes</h1>
          <p className="mt-2 text-lg text-slate-600">
            {isAdmin
              ? 'Alta, edición y baja lógica de tiendas. El carnet es único.'
              : 'Consulta de clientes activos, sin saldos ni límites.'}
          </p>
        </div>
        {isAdmin && (
          <button
            type="button"
            onClick={startCreate}
            className="rounded-xl bg-slate-900 px-5 py-3 text-base font-semibold text-white"
          >
            Nuevo cliente
          </button>
        )}
      </div>

      <form onSubmit={handleSearch} className="mt-6 flex flex-wrap gap-3">
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Propietario, teléfono o carnet"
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
            {editingId === null ? 'Nuevo cliente' : 'Editar cliente'}
          </h2>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className="block text-sm font-medium text-slate-800">
              Propietario
              <input
                value={form.ownerName}
                onChange={(event) =>
                  setForm({ ...form, ownerName: event.target.value })
                }
                required
                minLength={2}
                maxLength={100}
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Zona (opcional)
              <input
                value={form.zone}
                onChange={(event) => setForm({ ...form, zone: event.target.value })}
                placeholder="Cochabamba"
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Teléfono (opcional)
              <input
                value={form.phone}
                onChange={(event) => setForm({ ...form, phone: event.target.value })}
                placeholder="+591 70000000"
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Carnet (opcional)
              <input
                value={form.carnet}
                onChange={(event) => setForm({ ...form, carnet: event.target.value })}
                placeholder="1234567-CB"
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Límite de crédito (Bs)
              <input
                inputMode="decimal"
                value={form.informativeCreditLimit}
                onChange={(event) =>
                  setForm({ ...form, informativeCreditLimit: event.target.value })
                }
                placeholder="0,00"
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              PIN {editingId === null ? '' : '(dejar vacío para no cambiar)'}
              <input
                inputMode="numeric"
                value={form.pin}
                onChange={(event) => setForm({ ...form, pin: event.target.value })}
                placeholder="4 a 6 dígitos"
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
        {busy ? 'Cargando…' : `${totalElements} cliente(s)`}
      </p>

      <div className="mt-2 overflow-x-auto rounded-2xl border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th className="px-3 py-2 font-medium">Propietario</th>
              <th className="px-3 py-2 font-medium">Teléfono</th>
              <th className="px-3 py-2 font-medium">Carnet</th>
              {isAdmin && <th className="px-3 py-2 font-medium">Límite</th>}
              {isAdmin && <th className="px-3 py-2 font-medium">Saldo</th>}
              <th className="px-3 py-2 font-medium">Estado</th>
              {isAdmin && <th className="px-3 py-2 font-medium" />}
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !busy && (
              <tr>
                <td colSpan={isAdmin ? 7 : 4} className="px-3 py-8 text-center text-slate-500">
                  Sin resultados.
                </td>
              </tr>
            )}
            {items.map((customer) => (
              <tr key={customer.id} className="border-t border-slate-100">
                <td className="px-3 py-2 text-slate-900">{customer.ownerName}</td>
                <td className="px-3 py-2 text-slate-600">{customer.phone ?? '—'}</td>
                <td className="px-3 py-2 text-slate-600">{customer.carnet ?? '—'}</td>
                {isAdmin && (
                  <td className="px-3 py-2 text-slate-600">
                    {formatBs(customer.informativeCreditLimit ?? null)}
                  </td>
                )}
                {isAdmin && (
                  <td className="px-3 py-2 font-medium text-slate-900">
                    {formatBs(customer.currentBalance ?? null)}
                  </td>
                )}
                <td className="px-3 py-2">
                  <span
                    className={
                      customer.active
                        ? 'rounded-lg bg-emerald-100 px-2 py-1 text-xs font-medium text-emerald-900'
                        : 'rounded-lg bg-slate-200 px-2 py-1 text-xs font-medium text-slate-700'
                    }
                  >
                    {customer.active ? 'Activo' : 'Inactivo'}
                  </span>
                </td>
                {isAdmin && (
                  <td className="px-3 py-2 text-right">
                    <div className="flex justify-end gap-1">
                      <Link
                        to={`/customers/${customer.id}`}
                        className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                      >
                        Ver ficha
                      </Link>
                      <button
                        type="button"
                        onClick={() => startEdit(customer)}
                        className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                      >
                        Editar
                      </button>
                    </div>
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
