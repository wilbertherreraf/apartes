import { Link } from 'react-router-dom';
import { modulesFor, type PanelModule } from '../lib/modules';
import { currentRole } from '../lib/session';

function ModuleCard({ module }: { module: PanelModule }) {
  return (
    <Link
      to={module.to}
      className="block rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition hover:border-slate-400"
    >
      <h2 className="text-xl font-semibold text-slate-900">{module.label}</h2>
      <p className="mt-2 text-base text-slate-600">{module.description}</p>
      <p className="mt-4 inline-block rounded-lg bg-slate-900 px-3 py-1 text-sm font-medium text-white">
        Abrir
      </p>
    </Link>
  );
}

/**
 * Pantalla inicial del panel. Botones grandes, sin menu anidado (AGENTS.md §2).
 * Las tarjetas salen de los modulos permitidos para el rol de la sesion.
 */
export default function Dashboard() {
  const modules = modulesFor(currentRole());

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <header className="mb-8">
        <h1 className="text-3xl font-bold text-slate-900">Panel de importación</h1>
        <p className="mt-2 text-lg text-slate-600">
          Repuestos · Bolivia · precios de venta en bolivianos.
        </p>
      </header>

      <div className="grid gap-5 sm:grid-cols-2">
        {modules.map((module) => (
          <ModuleCard key={module.path} module={module} />
        ))}
      </div>

      <p className="mt-10 text-sm text-slate-500">
        Backend: Spring Boot en <code className="font-mono">localhost:8080</code>. La app no emite
        facturas ni integra SIAT.
      </p>
    </main>
  );
}
