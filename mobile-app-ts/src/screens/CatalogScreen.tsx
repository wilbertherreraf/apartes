import { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  Text,
  TextInput,
  View,
} from 'react-native';
import { money } from '../cart';
import { readLastCatalogSync } from '../db/database';
import {
  countLocalProducts,
  searchLocalProducts,
  type LocalProduct,
} from '../db/products';
import { syncCatalog } from '../sync/sync';
import { colors, ui } from '../ui/theme';

const PAGE_SIZE = 60;

interface Props {
  cartCount: number;
  onAdd: (product: LocalProduct) => void;
  onOpenCart: () => void;
}

export default function CatalogScreen({ cartCount, onAdd, onOpenCart }: Props) {
  const [query, setQuery] = useState('');
  const [products, setProducts] = useState<LocalProduct[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [syncing, setSyncing] = useState(false);
  const [progress, setProgress] = useState<string | null>(null);
  const [lastSync, setLastSync] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async (search: string) => {
    setLoading(true);
    try {
      const [items, count] = await Promise.all([
        searchLocalProducts(search, PAGE_SIZE, 0),
        countLocalProducts(search),
      ]);
      setProducts(items);
      setTotal(count);
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load(query);
  }, [load, query]);

  useEffect(() => {
    void readLastCatalogSync().then(setLastSync);
  }, []);

  async function handleSync(): Promise<void> {
    setSyncing(true);
    setError(null);
    setNotice(null);
    try {
      const count = await syncCatalog((loaded, expected) => {
        setProgress(`${loaded} de ${expected}`);
      });
      setLastSync(await readLastCatalogSync());
      setNotice(`Catálogo actualizado: ${count} productos.`);
      await load(query);
    } catch (err) {
      setError(
        `No se pudo actualizar el catálogo. Se sigue usando la copia local. (${
          err instanceof Error ? err.message : String(err)
        })`,
      );
    } finally {
      setProgress(null);
      setSyncing(false);
    }
  }

  return (
    <View style={ui.screen}>
      <FlatList
        data={products}
        keyExtractor={(item) => String(item.productId)}
        contentContainerStyle={ui.content}
        keyboardShouldPersistTaps="handled"
        ListHeaderComponent={
          <View style={{ gap: 10 }}>
            <View style={ui.row}>
              <Text style={[ui.title, { flex: 1 }]}>Catálogo</Text>
              <Pressable style={ui.buttonSecondary} onPress={onOpenCart}>
                <Text style={ui.buttonSecondaryText}>Pedido ({cartCount})</Text>
              </Pressable>
            </View>

            <TextInput
              style={ui.input}
              value={query}
              onChangeText={setQuery}
              placeholder="Buscar por nombre, código o marca"
              placeholderTextColor="#94a3b8"
              autoCorrect={false}
            />

            <View style={ui.row}>
              <Text style={[ui.subtitle, { flex: 1, fontSize: 14 }]}>
                {total} productos guardados
                {lastSync === null
                  ? ''
                  : ` · actualizado ${new Date(lastSync).toLocaleDateString()}`}
              </Text>
              <Pressable
                style={[ui.buttonSecondary, syncing && ui.buttonDisabled]}
                disabled={syncing}
                onPress={() => void handleSync()}
              >
                <Text style={ui.buttonSecondaryText}>
                  {syncing ? (progress ?? 'Actualizando…') : 'Actualizar'}
                </Text>
              </Pressable>
            </View>

            {notice !== null && <Text style={ui.ok}>{notice}</Text>}
            {error !== null && (
              <Text style={ui.error} accessibilityRole="alert">
                {error}
              </Text>
            )}
          </View>
        }
        ListEmptyComponent={
          loading ? (
            <ActivityIndicator size="large" color={colors.primary} style={{ marginTop: 32 }} />
          ) : (
            <View style={ui.card}>
              <Text style={ui.subtitle}>
                {total === 0 && query.trim() === ''
                  ? 'Todavía no bajaste el catálogo. Tocá "Actualizar" con internet.'
                  : 'No hay productos que coincidan con la búsqueda.'}
              </Text>
            </View>
          )
        }
        renderItem={({ item }) => (
          <View style={ui.card}>
            <Text style={{ fontSize: 17, fontWeight: '600', color: colors.text }}>
              {item.description}
            </Text>
            <Text style={{ fontSize: 14, color: colors.muted }}>
              {item.internalCode}
              {item.brand === null ? '' : ` · ${item.brand}`}
              {item.referenceOem === null ? '' : ` · Ref. ${item.referenceOem}`}
            </Text>
            <View style={[ui.row, { marginTop: 8 }]}>
              <Text style={{ flex: 1, fontSize: 20, fontWeight: '700', color: colors.primary }}>
                {money(item.salePriceCents)}
              </Text>
              <Pressable
                style={[ui.button, { paddingHorizontal: 20, paddingVertical: 10 }]}
                onPress={() => onAdd(item)}
                accessibilityRole="button"
                accessibilityLabel={`Agregar ${item.description} al pedido`}
              >
                <Text style={ui.buttonText}>Agregar</Text>
              </Pressable>
            </View>
          </View>
        )}
      />
    </View>
  );
}
