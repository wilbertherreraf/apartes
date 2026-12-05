import { useEffect, useState, type FormEvent } from 'react';
import { PAYMENT_METHODS, type PaymentMethod } from '@importadora/shared-types';
import { searchCustomers, type CustomerSummary } from '../api/customers';
import { messageOf } from '../api/errors';
import { createPayment, listAdminPayments, listPayments, updatePayment, voidPayment, type PaymentSummary } from '../api/payments';
import { searchProducts, type ProductSummary } from '../api/products';
import {
  createSample,
  listSamples,
  returnSample,
  sellSample,
  type SampleSummary,
} from '../api/samples';
import ConfirmDialog from '../components/ConfirmDialog';
import {
  formatDateTime,
  formatMoney,
  paymentMethodLabel,
  sampleStatusLabel,
} from '../lib/format';
import { currentRole } from '../lib/session';

const inputClass =
  'mt-2 w-full rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-700';

function numberOrNull(raw: string): number | null {
  const normalized = raw.replace(',', '.').trim();
  if (normalized === '') {
    return null;
  }
  const value = Number(normalized);
  return Number.isFinite(value) ? value : null;
}

/** Cobros recibidos y muestras en consignación: dos flujos lineales, sin submenús. */
export default function Payments() {
  const isAdmin = currentRole() === 'ADMIN';
  const [tab, setTab] = useState<'payments' | 'samples'>('payments');
  const [customers, setCustomers] = useState<CustomerSummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [payments, setPayments] = useState<PaymentSummary[]>([]);
  const [paymentTotal, setPaymentTotal] = useState(0);
  const [paymentCustomer, setPaymentCustomer] = useState('');
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState<PaymentMethod>('CASH');
  const [reference, setReference] = useState('');
  const [savingPayment, setSavingPayment] = useState(false);
  const [showVoided, setShowVoided] = useState(false);
  const [editingPayment, setEditingPayment] = useState<PaymentSummary | null>(null);
  const [voidTarget, setVoidTarget] = useState<PaymentSummary | null>(null);
  const [editAmount, setEditAmount] = useState('');
  const [editMethod, setEditMethod] = useState<PaymentMethod>('CASH');
  const [editReference, setEditReference] = useState('');
  const [savingEdit, setSavingEdit] = useState(false);

  const [samples, setSamples] = useState<SampleSummary[]>([]);
  const [sampleTotal, setSampleTotal] = useState(0);
  const [sampleCustomer, setSampleCustomer] = useState('');
  const [productQuery, setProductQuery] = useState('');
  const [productResults, setProductResults] = useState<ProductSummary[]>([]);
  const [product, setProduct] = useState<ProductSummary | null>(null);
  const [quantity, setQuantity] = useState('1');
  const [savingSample, setSavingSample] = useState(false);
  const [actionId, setActionId] = useState<number | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isAdmin) {
      return;
    }
    searchCustomers()
      .then((result) => setCustomers(result.content))
      .catch((err: unknown) => setError(messageOf(err)));
  }, [isAdmin]);

  useEffect(() => {
    let cancelled = false;
    const request = isAdmin
      ? listAdminPayments('', showVoided, 0, 20)
      : listPayments();
    request
      .then((result) => {
        if (cancelled) {
          return;
        }
        setPayments(result.content);
        setPaymentTotal(result.totalElements);
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(messageOf(err));
        }
      });
    if (!isAdmin) {
      return () => {
        cancelled = true;
      };
    }
    listSamples()
      .then((result) => {
        if (cancelled) {
          return;
        }
        setSamples(result.content);
        setSampleTotal(result.totalElements);
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(messageOf(err));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [reloadKey, isAdmin, showVoided]);

  function refresh(message: string): void {
    setNotice(message);
    setReloadKey((current) => current + 1);
  }

  async function handlePayment(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const customerId = Number(paymentCustomer);
    const value = numberOrNull(amount);
    if (!Number.isInteger(customerId) || customerId <= 0) {
      setError('Elegí el cliente que pagó');
      return;
    }
    if (value === null || value <= 0) {
      setError('El monto debe ser mayor a cero');
      return;
    }

    setSavingPayment(true);
    setError(null);
    try {
      await createPayment({
        customerId,
        amountBs: value,
        method,
        reference: reference.trim() === '' ? null : reference.trim(),
      });
      setAmount('');
      setReference('');
      refresh('Cobro registrado. El saldo informativo no cambia.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setSavingPayment(false);
    }
  }

  async function handleProductSearch(): Promise<void> {
    setError(null);
    try {
      const result = await searchProducts(productQuery, 0, 8);
      setProductResults(result.content);
      if (result.content.length === 0) {
        setError('No se encontró ningún producto con ese texto.');
      }
    } catch (err: unknown) {
      setError(messageOf(err));
    }
  }

  async function handleSample(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const customerId = Number(sampleCustomer);
    const qty = Number(quantity);
    if (!Number.isInteger(customerId) || customerId <= 0) {
      setError('Elegí el cliente que recibe la muestra');
      return;
    }
    if (product === null) {
      setError('Buscá y elegí un producto');
      return;
    }
    if (!Number.isInteger(qty) || qty <= 0) {
      setError('La cantidad debe ser mayor a cero');
      return;
    }

    setSavingSample(true);
    setError(null);
    try {
      await createSample({ customerId, productId: product.id, quantity: qty });
      setProduct(null);
      setProductQuery('');
      setProductResults([]);
      setQuantity('1');
      refresh('Muestra entregada en consignación.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setSavingSample(false);
    }
  }

  async function decideSample(id: number, action: 'sell' | 'return'): Promise<void> {
    setActionId(id);
    setError(null);
    try {
      if (action === 'sell') {
        await sellSample(id);
        refresh('Muestra marcada como vendida.');
      } else {
        await returnSample(id);
        refresh('Muestra marcada como devuelta.');
      }
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setActionId(null);
    }
  }

  function startEditPayment(payment: PaymentSummary): void {
    setEditingPayment(payment);
    setEditAmount(String(payment.amountBs));
    setEditMethod(payment.method);
    setEditReference(payment.reference ?? '');
    setNotice(null);
  }

  async function handleEditPayment(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (editingPayment === null) {
      return;
    }
    const value = numberOrNull(editAmount);
    if (value === null || value <= 0) {
      setError('El monto debe ser mayor a cero');
      return;
    }
    setSavingEdit(true);
    setError(null);
    try {
      await updatePayment(editingPayment.id, {
        orderId: editingPayment.orderId,
        amountBs: value,
        method: editMethod,
        reference: editReference.trim() === '' ? null : editReference.trim(),
        paymentDate: editingPayment.paymentDate,
      });
      setEditingPayment(null);
      refresh('Cobro actualizado. Se recalculó el saldo del cliente.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setSavingEdit(false);
    }
  }

  async function handleVoidPayment(): Promise<void> {
    const payment = voidTarget;
    if (payment === null) {
      return;
    }
    setActionId(payment.id);
    setError(null);
    try {
      await voidPayment(payment.id);
      setVoidTarget(null);
      refresh('Cobro anulado. Se recalculó el saldo del cliente.');
    } catch (err: unknown) {
      setError(messageOf(err));
    } finally {
      setActionId(null);
    }
  }

  return (
    <main className="mx-auto max-w-5xl px-4 py-10">
      <h1 className="text-3xl font-bold text-slate-900">Cobros y muestras</h1>
      <p className="mt-2 text-lg text-slate-600">
        {isAdmin
          ? 'Registrar pagos recibidos y seguir las muestras entregadas en consignación.'
          : 'Los cobros registrados en tus pedidos asignados.'}
      </p>

      <div className="mt-6 flex gap-2">
        <button
          type="button"
          onClick={() => setTab('payments')}
          className={
            tab === 'payments'
              ? 'rounded-xl bg-slate-900 px-5 py-3 text-base font-semibold text-white'
              : 'rounded-xl border border-slate-300 px-5 py-3 text-base font-medium text-slate-700'
          }
        >
          Cobros
        </button>
        {isAdmin && (
          <button
            type="button"
            onClick={() => setTab('samples')}
            className={
              tab === 'samples'
                ? 'rounded-xl bg-slate-900 px-5 py-3 text-base font-semibold text-white'
                : 'rounded-xl border border-slate-300 px-5 py-3 text-base font-medium text-slate-700'
            }
          >
            Muestras
          </button>
        )}
      </div>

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

      {tab === 'payments' ? (
        <section className="mt-6 grid gap-6 lg:grid-cols-2">
          {isAdmin && (
            <form onSubmit={(event) => void handlePayment(event)} className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-xl font-semibold text-slate-900">Registrar cobro</h2>
            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="payment-customer">
              Cliente
            </label>
            <select
              id="payment-customer"
              value={paymentCustomer}
              onChange={(event) => setPaymentCustomer(event.target.value)}
              className={inputClass}
            >
              <option value="">Elegí un cliente</option>
              {customers.map((customer) => (
                <option key={customer.id} value={customer.id}>
                  {customer.ownerName}
                </option>
              ))}
            </select>

            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="payment-amount">
              Monto (Bs)
            </label>
            <input
              id="payment-amount"
              inputMode="decimal"
              value={amount}
              onChange={(event) => setAmount(event.target.value)}
              placeholder="0,00"
              className={inputClass}
            />

            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="payment-method">
              Forma de pago
            </label>
            <select
              id="payment-method"
              value={method}
              onChange={(event) => setMethod(event.target.value as PaymentMethod)}
              className={inputClass}
            >
              {PAYMENT_METHODS.map((item) => (
                <option key={item} value={item}>
                  {paymentMethodLabel(item)}
                </option>
              ))}
            </select>

            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="payment-reference">
              Referencia (opcional)
            </label>
            <input
              id="payment-reference"
              value={reference}
              onChange={(event) => setReference(event.target.value)}
              placeholder="Nº de recibo o transferencia"
              className={inputClass}
            />

            <button
              type="submit"
              disabled={savingPayment}
              className="mt-5 w-full rounded-xl bg-slate-900 px-6 py-3 text-base font-semibold text-white disabled:opacity-50"
            >
              {savingPayment ? 'Guardando…' : 'Registrar cobro'}
            </button>
            </form>
          )}

          <div>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-xl font-semibold text-slate-900">Últimos cobros</h2>
                <p className="mt-1 text-sm text-slate-500">
                  {paymentTotal} cobro(s) {isAdmin && showVoided ? 'anulados' : 'vigentes'}
                </p>
              </div>
              {isAdmin && (
                <label className="flex items-center gap-2 text-sm font-medium text-slate-700">
                  <input
                    type="checkbox"
                    checked={showVoided}
                    onChange={(event) => setShowVoided(event.target.checked)}
                    className="h-4 w-4"
                  />
                  Ver anulados
                </label>
              )}
            </div>

            {editingPayment !== null && (
              <form
                onSubmit={(event) => void handleEditPayment(event)}
                className="mt-4 rounded-2xl border border-slate-300 bg-white p-4"
              >
                <h3 className="text-base font-semibold text-slate-900">
                  Editar cobro #{editingPayment.id}
                </h3>
                <div className="mt-3 grid gap-3 sm:grid-cols-2">
                  <label className="block text-sm font-medium text-slate-800">
                    Monto (Bs)
                    <input
                      inputMode="decimal"
                      value={editAmount}
                      onChange={(event) => setEditAmount(event.target.value)}
                      className={inputClass}
                    />
                  </label>
                  <label className="block text-sm font-medium text-slate-800">
                    Forma de pago
                    <select
                      value={editMethod}
                      onChange={(event) =>
                        setEditMethod(event.target.value as PaymentMethod)
                      }
                      className={inputClass}
                    >
                      {PAYMENT_METHODS.map((item) => (
                        <option key={item} value={item}>
                          {paymentMethodLabel(item)}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="block text-sm font-medium text-slate-800 sm:col-span-2">
                    Referencia
                    <input
                      value={editReference}
                      onChange={(event) => setEditReference(event.target.value)}
                      className={inputClass}
                    />
                  </label>
                </div>
                <div className="mt-3 flex gap-2">
                  <button
                    type="submit"
                    disabled={savingEdit}
                    className="rounded-xl bg-slate-900 px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-50"
                  >
                    {savingEdit ? 'Guardando…' : 'Guardar'}
                  </button>
                  <button
                    type="button"
                    onClick={() => setEditingPayment(null)}
                    className="rounded-xl border border-slate-300 px-5 py-2.5 text-sm font-medium text-slate-700"
                  >
                    Cancelar
                  </button>
                </div>
              </form>
            )}

            {payments.length === 0 && (
              <p className="mt-4 rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
                Todavía no hay cobros.
              </p>
            )}
            <ul className="mt-4 divide-y divide-slate-100 rounded-2xl border border-slate-200 bg-white">
              {payments.map((payment) => (
                <li key={payment.id} className="flex flex-wrap items-center justify-between gap-2 px-4 py-3">
                  <div>
                    <p className="text-base font-medium text-slate-900">
                      {payment.customerName ?? `Cliente #${payment.customerId}`}
                      {payment.voided && (
                        <span className="ml-2 rounded-lg bg-red-100 px-2 py-0.5 text-xs font-medium text-red-900">
                          Anulado
                        </span>
                      )}
                    </p>
                    <p className="text-sm text-slate-500">
                      {formatDateTime(payment.paymentDate)} · {paymentMethodLabel(payment.method)}
                      {payment.reference !== null ? ` · ${payment.reference}` : ''}
                    </p>
                  </div>
                  <div className="flex items-center gap-3">
                    <p
                      className={
                        payment.voided
                          ? 'text-lg font-semibold text-slate-400 line-through'
                          : 'text-lg font-semibold text-slate-900'
                      }
                    >
                      {formatMoney(payment.amountBs)}
                    </p>
                    {isAdmin && !payment.voided && (
                      <div className="flex gap-1">
                        <button
                          type="button"
                          onClick={() => startEditPayment(payment)}
                          className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium text-slate-700"
                        >
                          Editar
                        </button>
                        <button
                          type="button"
                          disabled={actionId !== null}
                          onClick={() => setVoidTarget(payment)}
                          className="rounded-lg border border-red-300 px-3 py-1.5 text-sm font-medium text-red-700 disabled:opacity-50"
                        >
                          Anular
                        </button>
                      </div>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          </div>
        </section>
      ) : (
        <section className="mt-6 grid gap-6 lg:grid-cols-2">
          <form onSubmit={(event) => void handleSample(event)} className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-xl font-semibold text-slate-900">Entregar muestra</h2>
            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="sample-customer">
              Cliente
            </label>
            <select
              id="sample-customer"
              value={sampleCustomer}
              onChange={(event) => setSampleCustomer(event.target.value)}
              className={inputClass}
            >
              <option value="">Elegí un cliente</option>
              {customers.map((customer) => (
                <option key={customer.id} value={customer.id}>
                  {customer.ownerName}
                </option>
              ))}
            </select>

            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="sample-product-search">
              Producto
            </label>
            <div className="mt-2 flex gap-2">
              <input
                id="sample-product-search"
                value={productQuery}
                onChange={(event) => setProductQuery(event.target.value)}
                placeholder="Referencia, marca o descripción"
                className="w-full rounded-xl border border-slate-300 px-4 py-3 text-base outline-none focus:border-slate-700"
              />
              <button
                type="button"
                onClick={() => void handleProductSearch()}
                className="rounded-xl border border-slate-300 px-4 py-3 text-base font-medium text-slate-700"
              >
                Buscar
              </button>
            </div>

            {product !== null && (
              <div className="mt-3 flex items-center justify-between gap-2 rounded-xl bg-slate-100 px-4 py-3">
                <span className="text-sm text-slate-800">
                  {product.internalCode} — {product.description}
                </span>
                <button
                  type="button"
                  onClick={() => setProduct(null)}
                  className="text-sm font-medium text-slate-600"
                >
                  Quitar
                </button>
              </div>
            )}

            {product === null && productResults.length > 0 && (
              <ul className="mt-3 divide-y divide-slate-100 rounded-xl border border-slate-200">
                {productResults.map((item) => (
                  <li key={item.id}>
                    <button
                      type="button"
                      onClick={() => {
                        setProduct(item);
                        setProductResults([]);
                      }}
                      className="block w-full px-4 py-3 text-left text-sm text-slate-800 hover:bg-slate-50"
                    >
                      {item.internalCode} — {item.description}
                    </button>
                  </li>
                ))}
              </ul>
            )}

            <label className="mt-4 block text-base font-medium text-slate-800" htmlFor="sample-quantity">
              Cantidad
            </label>
            <input
              id="sample-quantity"
              inputMode="numeric"
              value={quantity}
              onChange={(event) => setQuantity(event.target.value)}
              className={inputClass}
            />

            <button
              type="submit"
              disabled={savingSample}
              className="mt-5 w-full rounded-xl bg-slate-900 px-6 py-3 text-base font-semibold text-white disabled:opacity-50"
            >
              {savingSample ? 'Guardando…' : 'Entregar en consignación'}
            </button>
          </form>

          <div>
            <h2 className="text-xl font-semibold text-slate-900">Muestras</h2>
            <p className="mt-1 text-sm text-slate-500">{sampleTotal} muestra(s) registradas</p>
            {samples.length === 0 && (
              <p className="mt-4 rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center text-slate-500">
                Todavía no hay muestras.
              </p>
            )}
            <ul className="mt-4 space-y-3">
              {samples.map((sample) => (
                <li key={sample.id} className="rounded-2xl border border-slate-200 bg-white p-4">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <p className="text-base font-medium text-slate-900">
                        {sample.quantity} × {sample.internalCode ?? sample.productId}
                        {sample.description !== null ? ` — ${sample.description}` : ''}
                      </p>
                      <p className="text-sm text-slate-500">
                        {sample.customerName ?? `Cliente #${sample.customerId}`} · entregada{' '}
                        {sample.deliveredAt !== null ? formatDateTime(sample.deliveredAt) : '—'}
                      </p>
                    </div>
                    <span className="rounded-lg bg-slate-100 px-3 py-1 text-sm font-medium text-slate-700">
                      {sampleStatusLabel(sample.status)}
                    </span>
                  </div>
                  {sample.status === 'CONSIGNMENT' && isAdmin && (
                    <div className="mt-3 flex flex-wrap gap-2">
                      <button
                        type="button"
                        disabled={actionId !== null}
                        onClick={() => void decideSample(sample.id, 'sell')}
                        className="rounded-lg bg-emerald-700 px-4 py-2 text-sm font-semibold text-white disabled:opacity-50"
                      >
                        Vender
                      </button>
                      <button
                        type="button"
                        disabled={actionId !== null}
                        onClick={() => void decideSample(sample.id, 'return')}
                        className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-semibold text-slate-700 disabled:opacity-50"
                      >
                        Devolver
                      </button>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          </div>
        </section>
      )}

      {voidTarget !== null && (
        <ConfirmDialog
          title="Anular cobro"
          message={`¿Anular el cobro #${voidTarget.id} de ${formatMoney(voidTarget.amountBs)}? No se puede revertir.`}
          confirmLabel="Anular cobro"
          busy={actionId !== null}
          onConfirm={() => void handleVoidPayment()}
          onCancel={() => setVoidTarget(null)}
        />
      )}
    </main>
  );
}
