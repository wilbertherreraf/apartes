import { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  Text,
  TextInput,
  View,
} from 'react-native';
import { login } from '../api/auth';
import { colors, ui } from '../ui/theme';

interface Props {
  onLoggedIn: (email: string) => void;
}

export default function LoginScreen({ onLoggedIn }: Props) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleLogin(): Promise<void> {
    if (email.trim() === '' || password === '') {
      setError('Escribí tu correo y tu contraseña');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await login(email, password);
      onLoggedIn(email.trim());
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <KeyboardAvoidingView
      style={ui.screen}
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
    >
      <ScrollView contentContainerStyle={[ui.content, { paddingTop: 48 }]}>
        <Text style={ui.title}>Mi tienda</Text>
        <Text style={ui.subtitle}>
          Ingresá una vez. Después el catálogo y los pedidos funcionan sin internet.
        </Text>

        <View style={[ui.card, { marginTop: 16 }]}>
          <Text style={ui.label}>Correo</Text>
          <TextInput
            style={ui.input}
            value={email}
            onChangeText={setEmail}
            autoCapitalize="none"
            autoCorrect={false}
            keyboardType="email-address"
            placeholder="tienda@demo.local"
            placeholderTextColor="#94a3b8"
          />

          <Text style={[ui.label, { marginTop: 12 }]}>Contraseña</Text>
          <TextInput
            style={ui.input}
            value={password}
            onChangeText={setPassword}
            secureTextEntry
            placeholder="••••••••"
            placeholderTextColor="#94a3b8"
          />

          {error !== null && (
            <Text style={[ui.error, { marginTop: 12 }]} accessibilityRole="alert">
              {error}
            </Text>
          )}

          <Pressable
            style={[ui.button, { marginTop: 16 }, busy && ui.buttonDisabled]}
            disabled={busy}
            onPress={() => void handleLogin()}
            accessibilityRole="button"
          >
            {busy ? (
              <ActivityIndicator color="#ffffff" />
            ) : (
              <Text style={ui.buttonText}>Ingresar</Text>
            )}
          </Pressable>
        </View>

        <Text style={[ui.subtitle, { fontSize: 13, color: colors.muted, marginTop: 8 }]}>
          El primer ingreso necesita conexión. Los datos quedan guardados en este teléfono.
        </Text>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
