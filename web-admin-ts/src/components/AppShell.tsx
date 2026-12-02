import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { logout } from '../api/auth';
import { modulesFor } from '../lib/modules';
import { currentRole } from '../lib/session';

function navClass(isActive: boolean): string {
  return isActive
    ? 'rounded-lg bg-slate-900 px-3 py-2 font-medium text-white'
    : 'rounded-lg px-3 py-2 font-medium text-slate-600 hover:bg-slate-100';
}

export default function AppShell() {
  const navigate = useNavigate();
  const modules = modulesFor(currentRole());

  async function handleLogout(): Promise<void> {
    await logout();
    navigate('/login', { replace: true });
  }

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-3 px-4 py-4">
          <span className="text-lg font-semibold text-slate-900">Repuestos · Panel</span>
          <nav className="flex flex-wrap items-center gap-1 text-base">
            <NavLink to="/" end className={({ isActive }) => navClass(isActive)}>
              Inicio
            </NavLink>
            {modules.map((module) => (
              <NavLink
                key={module.path}
                to={module.to}
                className={({ isActive }) => navClass(isActive)}
              >
                {module.label}
              </NavLink>
            ))}
            <button
              type="button"
              onClick={() => void handleLogout()}
              className="rounded-lg px-3 py-2 font-medium text-slate-600 hover:bg-slate-100"
            >
              Salir
            </button>
          </nav>
        </div>
      </header>
      <Outlet />
    </div>
  );
}
