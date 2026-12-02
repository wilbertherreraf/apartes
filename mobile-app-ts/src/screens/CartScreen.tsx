import { Pressable, ScrollView, Text, View } from 'react-native';
import type { OrderType } from '@importadora/shared-types';
import { cartTotalCents, money, type CartLine } from '../cart';
import { colors, ui } from '../ui/theme';

interface Props {
  lines: CartLine[];
  orderType: OrderType;
  busy: boolean;
  error: string | null;
  onChangeType: (type: OrderType) => void;
  onChangeQuantity: (productId: number, delta: number) => void;
  onRemove: (productId: number) => void;
  onSubmit: () => void;
  onGoCatalog: () => void;
}

/** Opciones en el orden en que se usan: venta, credito, muestra. */
const TYPE_OPTIONS: { value: OrderType; label: string; hint: string }[] = [
  {
    value: 'SALE',
    label: 'Pedido',
    hint: 'Pedido normal: el importador lo recibe y después lo confirma.',
  },
  {
    value: 'CREDIT',
    label: 'A crédito',
    hint: 'Queda pendiente hasta que el importador apruebe el crédito.',
  },
  {
    value: 'SAMPLE',
    label: 'Muestra',
    hint: 'Pedido de muestras: el importador lo revisa y las entrega en consignación.',
  },
];

const CONFIRM_LABEL: Record<OrderType, string> = {
  SALE: 'Confirmar pedido',
  CREDIT: 'Pedir a crédito',
  SAMPLE: 'Pedir muestras',
};

export default function CartScreen({
  lines,
  orderType,
  busy,
  error,
  onChangeType,
  onChangeQuantity,
  onRemove,
  onSubmit,
  onGoCatalog,
}: Props) {
  const total = cartTotalCents(lines);
  const selected = TYPE_OPTIONS.find((option) => option.value === orderType);

  return (
    <ScrollView style={ui.screen} contentContainerStyle={ui.content}>
      <Text style={ui.title}>Pedido</Text>
      <Text style={ui.subtitle}>
        Se guarda en el teléfono aunque no haya internet. Se envía solo cuando hay conexión.
      </Text>

      <View style={ui.card}>
        <Text style={ui.label}>¿Qué querés pedir?</Text>
        <View style={[ui.row, { marginTop: 6 }]} accessibilityRole="radiogroup">
          {TYPE_OPTIONS.map((option) => {
            const active = option.value === orderType;
            return (
              <Pressable
                key={option.value}
                style={[
                  active ? ui.button : ui.buttonSecondary,
                  { flex: 1, paddingHorizontal: 6, paddingVertical: 10 },
                ]}
                onPress={() => onChangeType(option.value)}
                accessibilityRole="radio"
                accessibilityState={{ selected: active }}
                accessibilityLabel={`Pedido de tipo ${option.label}`}
              >
                <Text style={active ? ui.buttonText : ui.buttonSecondaryText}>
                  {option.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
        <Text style={{ marginTop: 6, fontSize: 13, color: colors.muted }}>
          {selected?.hint ?? ''}
        </Text>
      </View>

      {lines.length === 0 && (
        <View style={ui.card}>
          <Text style={ui.subtitle}>El pedido está vacío.</Text>
          <Pressable
            style={[ui.button, { marginTop: 12 }]}
            onPress={onGoCatalog}
            accessibilityRole="button"
          >
            <Text style={ui.buttonText}>Buscar repuestos</Text>
          </Pressable>
        </View>
      )}

      {lines.map((line) => (
        <View key={line.productId} style={ui.card}>
          <Text style={{ fontSize: 17, fontWeight: '600', color: colors.text }}>
            {line.description}
          </Text>
          <Text style={{ fontSize: 14, color: colors.muted }}>{line.internalCode}</Text>

          <View style={[ui.row, { marginTop: 10 }]}>
            <Pressable
              style={[ui.buttonSecondary, { paddingHorizontal: 18 }]}
              onPress={() => onChangeQuantity(line.productId, -1)}
              accessibilityRole="button"
              accessibilityLabel={`Quitar uno de ${line.description}`}
            >
              <Text style={ui.buttonSecondaryText}>−</Text>
            </Pressable>
            <Text style={{ fontSize: 18, fontWeight: '600', color: colors.text }}>
              {line.quantity}
            </Text>
            <Pressable
              style={[ui.buttonSecondary, { paddingHorizontal: 18 }]}
              onPress={() => onChangeQuantity(line.productId, 1)}
              accessibilityRole="button"
              accessibilityLabel={`Agregar uno de ${line.description}`}
            >
              <Text style={ui.buttonSecondaryText}>+</Text>
            </Pressable>
            <Text
              style={{
                flex: 1,
                textAlign: 'right',
                fontSize: 18,
                fontWeight: '700',
                color: colors.primary,
              }}
            >
              {money(line.unitPriceCents * line.quantity)}
            </Text>
          </View>

          <Pressable onPress={() => onRemove(line.productId)} accessibilityRole="button">
            <Text style={{ marginTop: 8, color: colors.danger, fontSize: 14 }}>Quitar</Text>
          </Pressable>
        </View>
      ))}

      {lines.length > 0 && (
        <View style={ui.card}>
          <Text style={{ fontSize: 18, fontWeight: '700', color: colors.text }}>
            Total: {money(total)}
          </Text>
          <Text style={{ fontSize: 13, color: colors.muted }}>
            Precio de referencia local. El importador confirma el precio vigente al recibir el
            pedido.
          </Text>
        </View>
      )}

      {error !== null && (
        <Text style={ui.error} accessibilityRole="alert">
          {error}
        </Text>
      )}

      <Pressable
        style={[
          ui.button,
          (lines.length === 0 || busy) && ui.buttonDisabled,
          { marginBottom: 24 },
        ]}
        disabled={lines.length === 0 || busy}
        onPress={onSubmit}
        accessibilityRole="button"
      >
        <Text style={ui.buttonText}>
          {busy ? 'Guardando…' : CONFIRM_LABEL[orderType]}
        </Text>
      </Pressable>
    </ScrollView>
  );
}
