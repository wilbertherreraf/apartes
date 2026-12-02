import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { messageOf } from '../api/errors';
import { createImport, listProfiles, type ImportProfileSummary } from '../api/imports';

/** Acepta coma o punto decimal, como lo escribe un usuario boliviano. */
function numberOrNull(value: string): number | null {
  const parsed = Number(value.trim().replace(',', '.'));
  return Number.isFinite(parsed) ? parsed : null;
}

const inputClass =
  'mt-1 w-full rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-900';
const labelClass = 'block text-sm font-medium text-slate-700';

export default function ImportNew() {
  const navigate = useNavigate();
  const [profiles, setProfiles] = useState<ImportProfileSummary[]>([]);
  const [profileId, setProfileId] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [porcentaje, setPorcentaje] = useState('20');
  const [tasa, setTasa] = useState('6.96');
  const [flete, setFlete] = useState('0');
  const [aduana, setAduana] = useState('0');
  const [poliza, setPoliza] = useState('0');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const selectedProfile = profiles.find((profile) => String(profile.id) === profileId);

  useEffect(() => {
    let cancelled = false;
    listProfiles()
      .then((list) => {
        if (cancelled) {
          return;
        }
        setProfiles(list);
        setProfileId((current) => (current === '' ? String(list[0]?.id ?? '') : current));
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

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (file === null) {
      setError('Elegí un archivo Excel (.xlsx / .xls)');
      return;
    }
    const profile = Number(profileId);
    const porcentajeValue = numberOrNull(porcentaje);
    const tasaValue = numberOrNull(tasa);

    if (!Number.isInteger(profile) || profile <= 0) {
      setError('Elegí un perfil de importación');
      return;
    }
    if (porcentajeValue === null || porcentajeValue < 0) {
      setError('El porcentaje de adición debe ser un número mayor o igual a cero');
      return;
    }
    if (tasaValue === null || tasaValue <= 0) {
      setError('La tasa de cambio debe ser mayor a cero');
      return;
    }

    setBusy(true);
    setError(null);
    try {
      const preview = await createImport({
        file,
        profileId: profile,
        porcentajeAdicion: porcentajeValue,
        tasaCambioUsdBs: tasaValue,
        fleteTotal: numberOrNull(flete) ?? 0,
        aduanaTotal: numberOrNull(aduana) ?? 0,
        polizaTotal: numberOrNull(poliza) ?? 0,
      });
      navigate(`/imports/${preview.id}`);
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="mx-auto max-w-3xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Importar lista de precios</h1>
      <p className="mt-2 text-lg text-slate-600">
        Excel del proveedor. Primero se revisa; nada se publica hasta que confirmes.
      </p>

      <form
        onSubmit={(event) => void handleSubmit(event)}
        className="mt-8 space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm"
      >
        <div>
          <label className={labelClass} htmlFor="file">
            Archivo (.xlsx / .xls)
          </label>
          <input
            id="file"
            type="file"
            accept=".xlsx,.xls"
            onChange={(event) => setFile(event.target.files?.[0] ?? null)}
            className="mt-1 w-full rounded-xl border border-slate-300 px-4 py-3 text-base"
          />
        </div>

        <div>
          <label className={labelClass} htmlFor="profile">
            Perfil de importación
          </label>
          <select
            id="profile"
            value={profileId}
            onChange={(event) => setProfileId(event.target.value)}
            className={inputClass}
          >
            {profiles.length === 0 && <option value="">Sin perfiles disponibles</option>}
            {profiles.map((profile) => (
              <option key={profile.id} value={String(profile.id)}>
                {profile.name} · {profile.priceCurrency}
              </option>
            ))}
          </select>
          {selectedProfile !== undefined && (
            <p className="mt-2 text-sm text-slate-600">
              Cabecera en la fila {selectedProfile.headerRow}.{' '}
              {selectedProfile.priceCurrency === 'BOB'
                ? 'Este proveedor cotiza en Bs: la tasa de cambio no se usa.'
                : 'Este proveedor cotiza en USD: el costo se multiplica por la tasa.'}
            </p>
          )}
        </div>

        <div className="grid gap-5 sm:grid-cols-2">
          <div>
            <label className={labelClass} htmlFor="porcentaje">
              Porcentaje de adición (%)
            </label>
            <input
              id="porcentaje"
              inputMode="decimal"
              value={porcentaje}
              onChange={(event) => setPorcentaje(event.target.value)}
              className={inputClass}
            />
          </div>
          <div>
            <label className={labelClass} htmlFor="tasa">
              Tasa de cambio (Bs por USD)
            </label>
            <input
              id="tasa"
              inputMode="decimal"
              value={tasa}
              onChange={(event) => setTasa(event.target.value)}
              className={inputClass}
            />
          </div>
        </div>

        <fieldset className="rounded-xl bg-slate-50 p-4">
          <legend className="px-1 text-sm font-medium text-slate-700">
            Gastos informativos (no afectan el precio de venta)
          </legend>
          <div className="mt-3 grid gap-4 sm:grid-cols-3">
            <div>
              <label className={labelClass} htmlFor="flete">
                Flete
              </label>
              <input
                id="flete"
                inputMode="decimal"
                value={flete}
                onChange={(event) => setFlete(event.target.value)}
                className={inputClass}
              />
            </div>
            <div>
              <label className={labelClass} htmlFor="aduana">
                Aduana
              </label>
              <input
                id="aduana"
                inputMode="decimal"
                value={aduana}
                onChange={(event) => setAduana(event.target.value)}
                className={inputClass}
              />
            </div>
            <div>
              <label className={labelClass} htmlFor="poliza">
                Póliza
              </label>
              <input
                id="poliza"
                inputMode="decimal"
                value={poliza}
                onChange={(event) => setPoliza(event.target.value)}
                className={inputClass}
              />
            </div>
          </div>
        </fieldset>

        {error !== null && (
          <p role="alert" className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-800">
            {error}
          </p>
        )}

        <button
          type="submit"
          disabled={busy}
          className="w-full rounded-xl bg-slate-900 px-4 py-4 text-lg font-semibold text-white disabled:opacity-60"
        >
          {busy ? 'Subiendo…' : 'Subir y revisar'}
        </button>
      </form>
    </main>
  );
}
