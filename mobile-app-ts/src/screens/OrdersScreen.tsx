import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, Text, View } from 'react-native';
import type { OrderType } from '@importadora/shared-types';
import { money } from '../cart';
import { countPendingSync, listLocalOrders, type LocalOrder } from '../db/orders';
import { refreshOrderStatuses, type FlushResult } from '../sync/sync';
import { colors, ui } from '../ui/theme';

interface Props {
  /** Cambia cuando se crea un pedido nuevo, para recargar la lista. */
  refreshKey: number;
  onFlush: () => Promise<FlushResult>;
}

function statusLabel(status: string, type: OrderType): string {
  switch (status) {
    case 'PENDING_SYNC':
      return 'Guardado en el teléfono';
    case 'PENDING':
      if (type === 'CREDIT') {
        return 'Esperando aprobación del crédito';
      }
      if (type === 'SAMPLE') {
        return 'Recibido: el importador revisa las muestras';
      }
      return 'Recibido por el importador';
    case 'CONFIRMED':
      return 'Confirmado';
    case 'DELIVERED':
      return 'Entregado';
    case 'CANCELLED':
      return 'Cancelado';
    default:
      return status;
  }
}

export default function OrdersScreen({ refreshKey, onFlush }: Props) {
  const [orders, setOrders] = useState<LocalOrder[]>([]);
  const [pending, setPending] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      // Best effort: con internet el estado del credito aprobado baja al telefono.
      try {
        await refreshOrderStatuses();
      } catch {
        // Sin conexion (o sesion vencida): se muestra el estado guardado local.
      }
      const [items, count] = await Promise.all([listLocalOrders(50), countPendingSync()]);
      setOrders(items);
      setPending(count);
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load, refreshKey]);

  async function handleFlush(): Promise<void> {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const result = await onFlush();
      if (result.error !== null) {
        setError(
          `No se pudo enviar (${result.error}). Los pedidos siguen guardados; reintentá con internet.`,
        );
      } else if (result.sent > 0) {
        setNotice(`${result.sent} pedido(s) enviados.`);
      } else {
        setNotice('No había pedidos pendientes.');
      }
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <ScrollView style={ui.screen} contentContainerStyle={ui.content}>
      <Text style={ui.title}>Mis pedidos</Text>
      <Text style={ui.subtitle}>
        {pending === 0
          ? 'Todo enviado.'
          : `${pending} pedido(s) esperando conexión.`}
      </Text>

      <Pressable
        style={[ui.button, busy && ui.buttonDisabled]}
        disabled={busy}
        onPress={() => void handleFlush()}
        accessibilityRole="button"
      >
        <Text style={ui.buttonText}>{busy ? 'Enviando…' : 'Enviar pendientes'}</Text>
      </Pressable>

      {notice !== null && <Text style={ui.ok}>{notice}</Text>}
      {error !== null && (
        <Text style={ui.error} accessibilityRole="alert">
          {error}
        </Text>
      )}

      {loading && <ActivityIndicator size="large" color={colors.primary} />}

      {!loading && orders.length === 0 && (
        <View style={ui.card}>
          <Text style={ui.subtitle}>Todavía no hiciste pedidos.</Text>
        </View>
      )}

      {orders.map((order) => (
        <View key={order.clientUuid} style={ui.card}>
          <View style={ui.row}>
            <Text style={{ flex: 1, fontSize: 17, fontWeight: '600', color: colors.text }}>
              {order.type === 'SALE'
                ? 'Pedido'
                : order.type === 'CREDIT'
                  ? 'Pedido a crédito'
                  : 'Muestra'}
            </Text>
            <Text style={{ fontSize: 18, fontWeight: '700', color: colors.primary }}>
              {money(order.totalCents)}
            </Text>
          </View>
          <Text style={{ fontSize: 14, color: colors.muted }}>
            {new Date(order.createdAt).toLocaleString()} · {order.itemCount} producto(s)
          </Text>
          <Text
            style={{
              marginTop: 4,
              fontSize: 14,
              fontWeight: '600',
              color:
                order.status === 'PENDING_SYNC' || order.status === 'CANCELLED'
                  ? colors.danger
                  : colors.success,
            }}
          >
            {statusLabel(order.status, order.type)}
          </Text>
        </View>
      ))}
    </ScrollView>
  );
}
