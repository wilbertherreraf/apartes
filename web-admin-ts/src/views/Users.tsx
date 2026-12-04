import { useEffect, useState, type FormEvent } from 'react';
import type { Role, UserInput, UserResponse } from '@importadora/shared-types';
import { listRegionalDistributors } from '../api/admin';
import { searchCustomers, type CustomerSummary } from '../api/customers';
import { createUser, listUsers, updateUser } from '../api/admin';
import { messageOf } from '../api/errors';

const ROLES: { value: Role; label: string }[] = [
  { value: 'ADMIN', label: 'Administrador' },
  { value: 'APPROVER', label: 'Aprobador de crédito' },
  { value: 'DISTRIBUTOR', label: 'Distribuidor regional' },
  { value: 'CUSTOMER', label: 'Tienda cliente' },
];

const inputClass =
  'mt-1 w-full rounded-xl border border-slate-300 px-4 py-2.5 text-base outline-none focus:border-slate-700';

interface FormState {
  email: string;
  role: Role;
  active: boolean;
  password: string;
  customerId: string;
  distributorId: string;
}

const EMPTY_FORM: FormState = {
  email: '',
  role: 'ADMIN',
  active: true,
  password: '',
  customerId: '',
  distributorId: '',
};

function payloadOf(form: FormState): UserInput {
  const role = form.role;
  return {
    email: form.email.trim(),
    role,
    active: form.active,
    ...(form.password.trim() === '' ? {} : { password: form.password }),
    customerId:
      role === 'CUSTOMER' && form.customerId !== '' ? Number(form.customerId) : null,
    distributorId:
      role === 'DISTRIBUTOR' && form.distributorId !== ''
        ? Number(form.distributorId)
        : null,
  };
}

/** ABM de usuarios: solo ADMIN. Nunca devuelve el hash de la contraseña. */
export default function Users() {
  const [items, setItems] = useState<UserResponse[]>([]);
  const [customers, setCustomers] = useState<CustomerSummary[]>([]);
  const [distributors, setDistributors] = useState<
    { id: number; name: string; zone: string }[]
  >([]);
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
    searchCustomers('', 0, 100)
      .then((result) => {
        if (!cancelled) {
          setCustomers(result.content);
        }
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(messageOf(err));
        }
      });
    listRegionalDistributors('', true, 0, 100)
      .then((result) => {
        if (!cancelled) {
          setDistributors(result.content);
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
    let cancelled = false;
    setBusy(true);
    setError(null);
    listUsers(applied, active, page)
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

  function startEdit(user: UserResponse): void {
    setEditingId(user.id);
    setForm({
      email: user.email,
      role: user.role,
      active: user.active,
      password: '',
      customerId: user.customerId === null ? '' : String(user.customerId),
      distributorId: user.distributorId === null ? '' : String(user.distributorId),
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
        await createUser(payloadOf(form));
        setNotice('Usuario creado.');
      } else {
        await updateUser(editingId, payloadOf(form));
        setNotice('Usuario actualizado.');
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
          <h1 className="text-3xl font-bold text-slate-900">Usuarios</h1>
          <p className="mt-2 text-lg text-slate-600">
            Alta, edición y baja lógica. El rol define a qué módulos accede cada usuario.
          </p>
        </div>
        <button
          type="button"
          onClick={startCreate}
          className="rounded-xl bg-slate-900 px-5 py-3 text-base font-semibold text-white"
        >
          Nuevo usuario
        </button>
      </div>

      <form onSubmit={handleSearch} className="mt-6 flex flex-wrap gap-3">
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Email del usuario"
          className="min-w-0 flex-1 rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900"
        />
        <select
          value={active ? 'true' : 'false'}
          onChange={(event) => {
            setPage(0);
            setActive(event.target.value === 'true');
          }}
          className="rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900"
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
            {editingId === null ? 'Nuevo usuario' : 'Editar usuario'}
          </h2>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className="block text-sm font-medium text-slate-800">
              Email
              <input
                type="email"
                value={form.email}
                onChange={(event) => setForm({ ...form, email: event.target.value })}
                required
                className={inputClass}
              />
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Rol
              <select
                value={form.role}
                onChange={(event) =>
                  setForm({ ...form, role: event.target.value as Role })
                }
                className={inputClass}
              >
                {ROLES.map((role) => (
                  <option key={role.value} value={role.value}>
                    {role.label}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm font-medium text-slate-800">
              Contraseña {editingId === null ? '' : '(dejar vacío para no cambiar)'}
              <input
                type="password"
                value={form.password}
                onChange={(event) => setForm({ ...form, password: event.target.value })}
                placeholder="Mínimo 8 caracteres"
                className={inputClass}
              />
            </label>
            {form.role === 'CUSTOMER' && (
              <label className="block text-sm font-medium text-slate-800">
                Tienda cliente
                <select
                  value={form.customerId}
                  onChange={(event) =>
                    setForm({ ...form, customerId: event.target.value })
                  }
                  className={inputClass}
                >
                  <option value="">Elegí una tienda</option>
                  {customers.map((customer) => (
                    <option key={customer.id} value={customer.id}>
                      {customer.ownerName}
                    </option>
                  ))}
                </select>
              </label>
            )}
            {form.role === 'DISTRIBUTOR' && (
              <label className="block text-sm font-medium text-slate-800">
                Distribuidor
                <select
                  value={form.distributorId}
                  onChange={(event) =>
                    setForm({ ...form, distributorId: event.target.value })
                  }
                  className={inputClass}
                >
                  <option value="">Elegí un distribuidor</option>
                  {distributors.map((distributor) => (
                    <option key={distributor.id} value={distributor.id}>
                      {distributor.name} · {distributor.zone}
                    </option>
                  ))}
                </select>
              </label>
            )}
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
        {busy ? 'Cargando…' : `${totalElements} usuario(s)`}
      </p>

      <div className="mt-2 overflow-x-auto rounded-2xl border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th className="px-3 py-2 font-medium">Email</th>
              <th className="px-3 py-2 font-medium">Rol</th>
              <th className="px-3 py-2 font-medium">Referencia</th>
              <th className="px-3 py-2 font-medium">Estado</th>
              <th className="px-3 py-2 font-medium" />
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !busy && (
              <tr>
                <td colSpan={5} className="px-3 py-8 text-center text-slate-500">
                  Sin resultados.
                </td>
              </tr>
            )}
            {items.map((user) => (
              <tr key={user.id} className="border-t border-slate-100">
                <td className="px-3 py-2 text-slate-900">{user.email}</td>
                <td className="px-3 py-2 text-slate-600">
                  {ROLES.find((role) => role.value === user.role)?.label ?? user.role}
                </td>
                <td className="px-3 py-2 text-slate-600">
                  {user.customerId !== null
                    ? `Cliente #${user.customerId}`
                    : user.distributorId !== null
                      ? `Distribuidor #${user.distributorId}`
                      : '—'}
                </td>
                <td className="px-3 py-2">
                  <span
                    className={
                      user.active
                        ? 'rounded-lg bg-emerald-100 px-2 py-1 text-xs font-medium text-emerald-900'
                        : 'rounded-lg bg-slate-200 px-2 py-1 text-xs font-medium text-slate-700'
                    }
                  >
                    {user.active ? 'Activo' : 'Inactivo'}
                  </span>
                </td>
                <td className="px-3 py-2 text-right">
                  <button
                    type="button"
                    onClick={() => startEdit(user)}
                    className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                  >
                    Editar
                  </button>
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
    </main>
  );
}
