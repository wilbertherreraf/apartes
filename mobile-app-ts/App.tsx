import { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  SafeAreaView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { StatusBar } from 'expo-status-bar';
import type { OrderType } from '@importadora/shared-types';
import { clearSession, loadSession } from './src/api/client';
import { type CartLine } from './src/cart';
import { migrateLocal } from './src/db/database';
import { createLocalOrder } from './src/db/orders';
import { type LocalProduct } from './src/db/products';
import CartScreen from './src/screens/CartScreen';
import CatalogScreen from './src/screens/CatalogScreen';
import LoginScreen from './src/screens/LoginScreen';
import OrdersScreen from './src/screens/OrdersScreen';
import SalesScreen from './src/screens/SalesScreen';
import { flushOutbox } from './src/sync/sync';
import { colors, ui } from './src/ui/theme';

type Tab = 'catalog' | 'cart' | 'sales' | 'orders';

export default function App() {
  const [boot, setBoot] = useState<'loading' | 'error' | 'ready'>('loading');
  const [bootError, setBootError] = useState('');
  const [session, setSession] = useState<{ email: string } | null>(null);
  const [tab, setTab] = useState<Tab>('catalog');
  const [cart, setCart] = useState<CartLine[]>([]);
  const [orderType, setOrderType] = useState<OrderType>('SALE');
  const [ordersRefresh, setOrdersRefresh] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        await migrateLocal();
        const saved = await loadSession();
        if (!cancelled) {
          if (saved !== null) {
            setSession({ email: saved.email });
          }
          setBoot('ready');
        }
      } catch (error) {
        if (!cancelled) {
          setBootError(error instanceof Error ? error.message : String(error));
          setBoot('error');
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const addToCart = useCallback((product: LocalProduct) => {
    setCart((current) => {
      const existing = current.find((line) => line.productId === product.productId);
      if (existing !== undefined) {
        return current.map((line) =>
          line.productId === product.productId
            ? { ...line, quantity: line.quantity + 1 }
            : line,
        );
      }
      return [
        ...current,
        {
          productId: product.productId,
          internalCode: product.internalCode,
          description: product.description,
          unitPriceCents: product.salePriceCents,
          quantity: 1,
        },
      ];
    });
  }, []);

  const changeQuantity = useCallback((productId: number, delta: number) => {
    setCart((current) =>
      current
        .map((line) =>
          line.productId === productId
            ? { ...line, quantity: Math.max(0, line.quantity + delta) }
            : line,
        )
        .filter((line) => line.quantity > 0),
    );
  }, []);

  const removeFromCart = useCallback((productId: number) => {
    setCart((current) => current.filter((line) => line.productId !== productId));
  }, []);

  async function submitOrder(): Promise<void> {
    setSubmitting(true);
    setSubmitError(null);
    try {
      await createLocalOrder(orderType, cart);
      setCart([]);
      setOrderType('SALE');
      // Best effort: si no hay red, el pedido queda en la cola local.
      await flushOutbox();
      setTab('orders');
      setOrdersRefresh((value) => value + 1);
    } catch (error) {
      setSubmitError(error instanceof Error ? error.message : String(error));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleLogout(): Promise<void> {
    await clearSession();
    setSession(null);
    setCart([]);
    setTab('catalog');
  }

  if (boot === 'loading') {
    return (
      <SafeAreaView style={styles.center}>
        <StatusBar style="dark" />
        <ActivityIndicator size="large" color={colors.primary} />
        <Text style={[ui.subtitle, { marginTop: 12 }]}>Abriendo tu catálogo…</Text>
      </SafeAreaView>
    );
  }

  if (boot === 'error') {
    return (
      <SafeAreaView style={styles.center}>
        <StatusBar style="dark" />
        <Text style={ui.title}>No se pudo abrir la base local</Text>
        <Text style={[ui.error, { marginTop: 12 }]}>{bootError}</Text>
      </SafeAreaView>
    );
  }

  if (session === null) {
    return <LoginScreen onLoggedIn={(email) => setSession({ email })} />;
  }

  return (
    <SafeAreaView style={styles.safe}>
      <StatusBar style="dark" />
      <View style={styles.sessionBar}>
        <Text style={styles.sessionEmail} numberOfLines={1}>
          {session.email}
        </Text>
        <Pressable onPress={() => void handleLogout()} accessibilityRole="button">
          <Text style={styles.logout}>Salir</Text>
        </Pressable>
      </View>

      <View style={{ flex: 1 }}>
        {tab === 'catalog' && (
          <CatalogScreen
            cartCount={cart.reduce((count, line) => count + line.quantity, 0)}
            onAdd={addToCart}
            onOpenCart={() => setTab('cart')}
          />
        )}

        {tab === 'cart' && (
          <CartScreen
            lines={cart}
            orderType={orderType}
            busy={submitting}
            error={submitError}
            onChangeType={setOrderType}
            onChangeQuantity={changeQuantity}
            onRemove={removeFromCart}
            onSubmit={() => void submitOrder()}
            onGoCatalog={() => setTab('catalog')}
          />
        )}

        {tab === 'sales' && <SalesScreen />}

        {tab === 'orders' && (
          <OrdersScreen refreshKey={ordersRefresh} onFlush={flushOutbox} />
        )}
      </View>

      <View style={styles.tabBar}>
        <TabButton label="Catálogo" active={tab === 'catalog'} onPress={() => setTab('catalog')} />
        <TabButton
          label={`Pedido${cart.length > 0 ? ` (${cart.length})` : ''}`}
          active={tab === 'cart'}
          onPress={() => setTab('cart')}
        />
        <TabButton label="Ventas" active={tab === 'sales'} onPress={() => setTab('sales')} />
        <TabButton label="Envíos" active={tab === 'orders'} onPress={() => setTab('orders')} />
      </View>
    </SafeAreaView>
  );
}

function TabButton({
  label,
  active,
  onPress,
}: {
  label: string;
  active: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      style={[styles.tab, active && styles.tabActive]}
      onPress={onPress}
      accessibilityRole="tab"
      accessibilityState={{ selected: active }}
    >
      <Text style={[styles.tabText, active && styles.tabTextActive]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: colors.background },
  center: {
    flex: 1,
    backgroundColor: colors.background,
    alignItems: 'center',
    justifyContent: 'center',
    padding: 24,
    gap: 8,
  },
  sessionBar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingHorizontal: 16,
    paddingVertical: 8,
    backgroundColor: colors.card,
    borderBottomWidth: 1,
    borderBottomColor: colors.border,
  },
  sessionEmail: { flex: 1, fontSize: 13, color: colors.muted },
  logout: { fontSize: 14, fontWeight: '600', color: colors.danger },
  tabBar: {
    flexDirection: 'row',
    borderTopWidth: 1,
    borderTopColor: colors.border,
    backgroundColor: colors.card,
    paddingBottom: 4,
  },
  tab: { flex: 1, paddingVertical: 14, alignItems: 'center' },
  tabActive: { borderTopWidth: 3, borderTopColor: colors.primary },
  tabText: { fontSize: 15, fontWeight: '600', color: colors.muted },
  tabTextActive: { color: colors.primary },
});
