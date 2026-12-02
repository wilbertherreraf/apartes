import { useEffect, useState, type FormEvent } from 'react';
import { messageOf } from '../api/errors';
import { searchProducts, type ProductSummary } from '../api/products';
import { formatBs } from '../lib/money';

export default function Products() {
  const [query, setQuery] = useState('');
  const [applied, setApplied] = useState('');
  const [page, setPage] = useState(0);
  const [items, setItems] = useState<ProductSummary[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let cancelled = false;
    setBusy(true);
    setError(null);
    searchProducts(applied, page)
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
  }, [applied, page]);

  function handleSearch(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    setPage(0);
    setApplied(query.trim());
  }

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Catálogo</h1>
      <p className="mt-2 text-lg text-slate-600">
        Buscar por código, descripción, marca, referencia o vehículo.
      </p>

      <form onSubmit={handleSearch} className="mt-6 flex flex-wrap gap-3">
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Ej.: filtro, Toyota, 90915"
          className="min-w-0 flex-1 rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900"
        />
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

      <p className="mt-4 text-sm text-slate-500">
        {busy ? 'Buscando…' : `${totalElements} producto(s)`}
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
              <th className="px-3 py-2 font-medium">Precio Bs</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !busy && (
              <tr>
                <td colSpan={6} className="px-3 py-8 text-center text-slate-500">
                  Sin resultados.
                </td>
              </tr>
            )}
            {items.map((product) => (
              <tr key={product.id} className="border-t border-slate-100">
                <td className="px-3 py-2 font-mono text-slate-900">{product.internalCode}</td>
                <td className="px-3 py-2 text-slate-900">{product.description}</td>
                <td className="px-3 py-2 text-slate-600">{product.brand ?? '—'}</td>
                <td className="px-3 py-2 text-slate-600">{product.compatibleVehicle ?? '—'}</td>
                <td className="px-3 py-2 text-slate-600">{product.referenceOem ?? '—'}</td>
                <td className="px-3 py-2 font-medium text-slate-900">
                  {formatBs(product.salePriceBs)}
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
