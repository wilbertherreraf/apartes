import { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  Switch,
  Text,
  TextInput,
  View,
} from 'react-native';
import { money } from '../cart';
import { searchLocalProducts, type LocalProduct } from '../db/products';
import {
  listLocalSales,
  registerLocalSale,
  type LocalSale,
} from '../db/sales';
import { exportSalesCsv } from '../sales/export';
import { colors, ui } from '../ui/theme';

interface SaleLine {
  productId: number;
  internalCode: string;
  description: string;
  unitPriceCents: number;
  quantity: number;
}

/**
 * POS local de la tienda: registra sus ventas propias en SQLite y exporta los
 * datos crudos. NO emite facturas ni envía nada al SIAT (AGENTS.md §4).
 */
export default function SalesScreen() {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<LocalProduct[]>([]);
  const [lines, setLines] = useState<SaleLine[]>([]);
  const [fiscal, setFiscal] = useState(false);
  const [sales, setSales] = useState<LocalSale[]>([]);
  const [searching, setSearching] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadSales = useCallback(async () => {
    setSales(await listLocalSales(14));
  }, []);

  useEffect(() => {
    void loadSales();
  }, [loadSales]);

  useEffect(() => {
    let cancelled = false;
    setSearching(true);
    searchLocalProducts(query, 20, 0)
      .then((rows) => {
        if (!cancelled) {
          setResults(rows);
        }
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(err instanceof Error ? err.message : String(err));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setSearching(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [query]);

  function addProduct(product: LocalProduct): void {
    setNotice(null);
    setLines((current) => {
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
  }

  function changeQuantity(productId: number, delta: number): void {
    setLines((current) =>
      current
        .map((line) =>
          line.productId === productId
            ? { ...line, quantity: Math.max(0, line.quantity + delta) }
            : line,
        )
        .filter((line) => line.quantity > 0),
    );
  }

  const totalCents = lines.reduce(
    (total, line) => total + line.unitPriceCents * line.quantity,
    0,
  );

  async function submit(): Promise<void> {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await registerLocalSale(
        lines.map((line) => ({
          productId: line.productId,
          quantity: line.quantity,
          unitPriceCents: line.unitPriceCents,
        })),
        fiscal,
      );
      setLines([]);
      setFiscal(false);
      await loadSales();
      setNotice('Venta registrada en el teléfono.');
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setBusy(false);
    }
  }

  async function exportCsv(): Promise<void> {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const count = await exportSalesCsv();
      setNotice(`Se prepararon ${count} línea(s) de venta para exportar.`);
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <ScrollView
      style={ui.screen}
      contentContainerStyle={ui.content}
      keyboardShouldPersistTaps="handled"
    >
      <Text style={ui.title}>Ventas</Text>
      <Text style={ui.subtitle}>
        Ventas propias de tu tienda. Quedan en el teléfono y no se envían al importador.
      </Text>

      <TextInput
        style={ui.input}
        value={query}
        onChangeText={setQuery}
        placeholder="Buscar repuesto para vender"
        placeholderTextColor="#94a3b8"
        autoCorrect={false}
      />

      {searching && (
        <ActivityIndicator size="small" color={colors.primary} style={{ marginTop: 8 }} />
      )}

      {!searching && results.length === 0 && (
        <Text style={ui.subtitle}>
          No hay productos con ese nombre. Actualizá el catálogo primero.
        </Text>
      )}

      {results.map((product) => (
        <Pressable
          key={product.productId}
          style={ui.card}
          onPress={() => addProduct(product)}
          accessibilityRole="button"
          accessibilityLabel={`Agregar ${product.description} a la venta`}
        >
          <Text style={{ fontSize: 17, fontWeight: '600', color: colors.text }}>
            {product.description}
          </Text>
          <View style={[ui.row, { justifyContent: 'space-between' }]}>
            <Text style={{ fontSize: 14, color: colors.muted }}>{product.internalCode}</Text>
            <Text style={{ fontSize: 16, fontWeight: '600', color: colors.text }}>
              {money(product.salePriceCents)}
            </Text>
          </View>
        </Pressable>
      ))}

      <View style={ui.card}>
        <Text style={ui.label}>Venta en curso</Text>
        {lines.length === 0 ? (
          <Text style={ui.subtitle}>Tocá un repuesto de arriba para agregarlo.</Text>
        ) : (
          lines.map((line) => (
            <View key={line.productId} style={[ui.card, { padding: 10 }]}>
              <Text style={{ fontSize: 16, fontWeight: '600', color: colors.text }}>
                {line.description}
              </Text>
              <Text style={{ fontSize: 13, color: colors.muted }}>{line.internalCode}</Text>
              <View style={[ui.row, { marginTop: 8, justifyContent: 'space-between' }]}>
                <View style={ui.row}>
                  <Pressable
                    style={[ui.buttonSecondary, { paddingHorizontal: 16 }]}
                    onPress={() => changeQuantity(line.productId, -1)}
                    accessibilityRole="button"
                    accessibilityLabel={`Quitar uno de ${line.description}`}
                  >
                    <Text style={ui.buttonSecondaryText}>−</Text>
                  </Pressable>
                  <Text style={{ fontSize: 17, fontWeight: '600', color: colors.text }}>
                    {line.quantity}
                  </Text>
                  <Pressable
                    style={[ui.buttonSecondary, { paddingHorizontal: 16 }]}
                    onPress={() => changeQuantity(line.productId, 1)}
                    accessibilityRole="button"
                    accessibilityLabel={`Agregar uno de ${line.description}`}
                  >
                    <Text style={ui.buttonSecondaryText}>+</Text>
                  </Pressable>
                </View>
                <Text style={{ fontSize: 16, fontWeight: '600', color: colors.text }}>
                  {money(line.unitPriceCents * line.quantity)}
                </Text>
              </View>
            </View>
          ))
        )}

        <View style={[ui.row, { marginTop: 8, justifyContent: 'space-between' }]}>
          <Text style={{ fontSize: 17, fontWeight: '700', color: colors.text }}>Total</Text>
          <Text style={{ fontSize: 17, fontWeight: '700', color: colors.text }}>
            {money(totalCents)}
          </Text>
        </View>

        <View style={[ui.row, { marginTop: 6, justifyContent: 'space-between' }]}>
          <Text style={{ flex: 1, fontSize: 14, color: colors.muted }}>
            Marcar como fiscal (solo control interno)
          </Text>
          <Switch
            value={fiscal}
            onValueChange={setFiscal}
            accessibilityLabel="Marcar la venta como fiscal, solo control interno"
          />
        </View>

        <Pressable
          style={[ui.button, (busy || lines.length === 0) && ui.buttonDisabled, { marginTop: 10 }]}
          disabled={busy || lines.length === 0}
          onPress={() => void submit()}
          accessibilityRole="button"
        >
          <Text style={ui.buttonText}>{busy ? 'Guardando…' : 'Registrar venta'}</Text>
        </Pressable>
      </View>

      {notice !== null && <Text style={ui.ok}>{notice}</Text>}
      {error !== null && (
        <Text style={ui.error} accessibilityRole="alert">
          {error}
        </Text>
      )}

      <View style={[ui.row, { justifyContent: 'space-between' }]}>
        <Text style={ui.label}>Últimas ventas</Text>
        <Pressable
          style={[ui.buttonSecondary, busy && ui.buttonDisabled]}
          disabled={busy}
          onPress={() => void exportCsv()}
          accessibilityRole="button"
        >
          <Text style={ui.buttonSecondaryText}>Exportar CSV</Text>
        </Pressable>
      </View>

      {sales.length === 0 ? (
        <Text style={ui.subtitle}>Todavía no registraste ventas.</Text>
      ) : (
        sales.map((sale) => (
          <View key={sale.id} style={ui.card}>
            <Text style={{ fontSize: 16, fontWeight: '600', color: colors.text }}>
              {sale.description ?? `Producto ${sale.productId}`}
            </Text>
            <Text style={{ fontSize: 13, color: colors.muted }}>
              {new Date(sale.createdAt).toLocaleString()}
              {sale.esFiscalSiat ? ' · fiscal (control interno)' : ''}
            </Text>
            <View style={[ui.row, { justifyContent: 'space-between' }]}>
              <Text style={{ fontSize: 14, color: colors.muted }}>
                {sale.quantity} × {money(sale.unitPriceCents)}
              </Text>
              <Text style={{ fontSize: 16, fontWeight: '600', color: colors.text }}>
                {money(sale.unitPriceCents * sale.quantity)}
              </Text>
            </View>
          </View>
        ))
      )}
    </ScrollView>
  );
}
