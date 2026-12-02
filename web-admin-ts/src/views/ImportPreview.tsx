import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { messageOf } from '../api/errors';
import {
  getImport,
  publishImport,
  type ImportPreview as ImportPreviewData,
  type PublishSummary,
} from '../api/imports';
import { formatBs } from '../lib/money';

function cell(value: string | null): string {
  return value === null || value === '' ? '—' : value;
}

export default function ImportPreview() {
  const { id } = useParams();
  const documentId = Number(id);

  const [preview, setPreview] = useState<ImportPreviewData | null>(null);
  const [summary, setSummary] = useState<PublishSummary | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!Number.isInteger(documentId) || documentId <= 0) {
      setError('Documento de importación inválido');
      return;
    }
    let cancelled = false;
    setBusy(true);
    getImport(documentId)
      .then((data) => {
        if (!cancelled) {
          setPreview(data);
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
  }, [documentId]);

  async function handlePublish(): Promise<void> {
    if (preview === null) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const result = await publishImport(preview.id);
      setSummary(result);
      setPreview(await getImport(preview.id));
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (preview === null) {
    return (
      <main className="mx-auto max-w-5xl px-4 py-10">
        {error === null ? (
          <p className="text-lg text-slate-600">Cargando vista previa…</p>
        ) : (
          <>
            <p role="alert" className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
              {error}
            </p>
            <Link to="/imports/new" className="mt-4 inline-block font-medium text-slate-700 underline">
              Volver a importar
            </Link>
          </>
        )}
      </main>
    );
  }

  const validRows = preview.totalRows - preview.rowsWithErrors;
  const canPublish = preview.status === 'STAGING' && validRows > 0;

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-3xl font-bold text-slate-900">Vista previa</h1>
          <p className="mt-1 text-lg text-slate-600">{preview.fileName}</p>
        </div>
        <span className="rounded-lg bg-slate-100 px-3 py-1 text-sm font-medium text-slate-700">
          {preview.status}
        </span>
      </div>

      <dl className="mt-6 grid gap-3 text-base sm:grid-cols-3">
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <dt className="text-sm text-slate-500">Filas</dt>
          <dd className="text-xl font-semibold text-slate-900">{preview.totalRows}</dd>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <dt className="text-sm text-slate-500">Con errores (se omiten)</dt>
          <dd className="text-xl font-semibold text-red-700">{preview.rowsWithErrors}</dd>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <dt className="text-sm text-slate-500">Listas para publicar</dt>
          <dd className="text-xl font-semibold text-emerald-700">{validRows}</dd>
        </div>
      </dl>

      <p className="mt-3 text-sm text-slate-600">
        Adición {preview.porcentajeAdicion} % ·{' '}
        {preview.priceCurrency === 'BOB'
          ? 'Costo en Bs: precio = costo + adición (la tasa no se usa).'
          : `Tasa ${preview.tasaCambioUsdBs} Bs/USD.`}{' '}
        Los gastos (flete {formatBs(preview.fleteTotal)}, aduana {formatBs(preview.aduanaTotal)},
        póliza {formatBs(preview.polizaTotal)}) son informativos y no cambian el precio.
      </p>

      <div className="mt-6 overflow-x-auto rounded-2xl border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th className="px-3 py-2 font-medium">Fila</th>
              <th className="px-3 py-2 font-medium">Código</th>
              <th className="px-3 py-2 font-medium">Descripción</th>
              <th className="px-3 py-2 font-medium">Marca</th>
              <th className="px-3 py-2 font-medium">Costo ({preview.priceCurrency})</th>
              <th className="px-3 py-2 font-medium">Piezas</th>
              <th className="px-3 py-2 font-medium">Errores</th>
            </tr>
          </thead>
          <tbody>
            {preview.rows.map((row) => (
              <tr
                key={row.rowNumber}
                className={row.errorCodes.length > 0 ? 'bg-red-50/60' : 'border-t border-slate-100'}
              >
                <td className="px-3 py-2 text-slate-500">{row.rowNumber}</td>
                <td className="px-3 py-2 font-mono text-slate-900">{cell(row.supplierCode)}</td>
                <td className="px-3 py-2 text-slate-900">{cell(row.description)}</td>
                <td className="px-3 py-2 text-slate-600">{cell(row.brand)}</td>
                <td className="px-3 py-2 text-slate-900">
                  {row.costOriginal === null ? '—' : row.costOriginal.toFixed(4)}
                </td>
                <td className="px-3 py-2 text-slate-600">{row.piecesPerBundle ?? '—'}</td>
                <td className="px-3 py-2">
                  {row.errorCodes.length === 0 ? (
                    <span className="text-emerald-700">OK</span>
                  ) : (
                    <span className="flex flex-wrap gap-1">
                      {row.errorCodes.map((code) => (
                        <span
                          key={code}
                          className="rounded bg-red-100 px-2 py-0.5 text-xs font-medium text-red-800"
                        >
                          {code}
                        </span>
                      ))}
                    </span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {error !== null && (
        <p role="alert" className="mt-4 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
          {error}
        </p>
      )}

      {summary !== null && (
        <div className="mt-6 rounded-2xl border border-emerald-200 bg-emerald-50 p-5 text-emerald-900">
          <p className="text-lg font-semibold">Publicado</p>
          <p className="mt-1 text-base">
            {summary.published} publicadas · {summary.skipped} omitidas ·{' '}
            {summary.productsCreated} productos nuevos · {summary.productsUpdated} actualizados ·{' '}
            {summary.pricesChanged} precios cambiados.
          </p>
          <Link to="/products" className="mt-3 inline-block font-semibold underline">
            Ver catálogo
          </Link>
        </div>
      )}

      <div className="mt-6 flex flex-wrap gap-3">
        <button
          type="button"
          disabled={!canPublish || busy}
          onClick={() => void handlePublish()}
          className="rounded-xl bg-slate-900 px-6 py-4 text-lg font-semibold text-white disabled:opacity-50"
        >
          {busy ? 'Publicando…' : 'Publicar precios'}
        </button>
        <Link
          to="/imports/new"
          className="rounded-xl border border-slate-300 px-6 py-4 text-lg font-medium text-slate-700"
        >
          Importar otro archivo
        </Link>
      </div>
    </main>
  );
}
