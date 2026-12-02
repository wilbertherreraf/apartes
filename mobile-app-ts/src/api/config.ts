/**
 * URL del backend.
 *
 * - Emulador Android: 10.0.2.2 es "localhost" de la maquina anfitriona.
 * - Telefono fisico: usar la IP LAN de la PC, p. ej.
 *   EXPO_PUBLIC_API_BASE_URL=http://192.168.1.20:8080
 *
 * Se configura en .env (Expo inyecta las variables EXPO_PUBLIC_*).
 */
declare const process: { env: Record<string, string | undefined> };

export const API_BASE_URL =
  process.env.EXPO_PUBLIC_API_BASE_URL ?? 'http://10.0.2.2:8080';
