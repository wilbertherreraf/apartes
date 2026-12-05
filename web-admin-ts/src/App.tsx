import type { ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { hasToken } from './api/client';
import AppShell from './components/AppShell';
import { canOpen } from './lib/modules';
import { currentRole } from './lib/session';
import CreditRequests from './views/CreditRequests';
import CustomerDetail from './views/CustomerDetail';
import Customers from './views/Customers';
import Dashboard from './views/Dashboard';
import ImportNew from './views/ImportNew';
import ImportPreview from './views/ImportPreview';
import Login from './views/Login';
import Orders from './views/Orders';
import Payments from './views/Payments';
import Products from './views/Products';
import RegionalDistributors from './views/RegionalDistributors';
import Reports from './views/Reports';
import Stock from './views/Stock';
import Suppliers from './views/Suppliers';
import Users from './views/Users';

function RequireAuth({ children }: { children: ReactNode }) {
  return hasToken() ? <>{children}</> : <Navigate to="/login" replace />;
}

/** Mismo alcance por rol que el backend: si no alcanza, vuelve al inicio. */
function RequireRole({ children }: { children: ReactNode }) {
  const location = useLocation();
  return canOpen(location.pathname, currentRole()) ? (
    <>{children}</>
  ) : (
    <Navigate to="/" replace />
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route
        path="/"
        element={
          <RequireAuth>
            <AppShell />
          </RequireAuth>
        }
      >
        <Route index element={<Dashboard />} />
        <Route
          path="imports/new"
          element={
            <RequireRole>
              <ImportNew />
            </RequireRole>
          }
        />
        <Route
          path="imports/:id"
          element={
            <RequireRole>
              <ImportPreview />
            </RequireRole>
          }
        />
        <Route
          path="products"
          element={
            <RequireRole>
              <Products />
            </RequireRole>
          }
        />
        <Route
          path="customers"
          element={
            <RequireRole>
              <Customers />
            </RequireRole>
          }
        />
        <Route
          path="customers/:id"
          element={
            <RequireRole>
              <CustomerDetail />
            </RequireRole>
          }
        />
        <Route
          path="suppliers"
          element={
            <RequireRole>
              <Suppliers />
            </RequireRole>
          }
        />
        <Route
          path="distributors"
          element={
            <RequireRole>
              <RegionalDistributors />
            </RequireRole>
          }
        />
        <Route
          path="users"
          element={
            <RequireRole>
              <Users />
            </RequireRole>
          }
        />
        <Route
          path="orders"
          element={
            <RequireRole>
              <Orders />
            </RequireRole>
          }
        />
        <Route
          path="stock"
          element={
            <RequireRole>
              <Stock />
            </RequireRole>
          }
        />
        <Route
          path="reports"
          element={
            <RequireRole>
              <Reports />
            </RequireRole>
          }
        />
        <Route
          path="credits"
          element={
            <RequireRole>
              <CreditRequests />
            </RequireRole>
          }
        />
        <Route
          path="payments"
          element={
            <RequireRole>
              <Payments />
            </RequireRole>
          }
        />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
