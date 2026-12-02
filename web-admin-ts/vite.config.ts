import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    // El backend corre en 8080 (ver backend-java/src/main/resources/application.yml).
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
    },
    // Permite leer shared-types/ (fuera de la raiz de este paquete).
    fs: { allow: ['..'] },
  },
  // shared-types se consume como fuente TS, no como dependencia pre-empaquetada.
  optimizeDeps: { exclude: ['@importadora/shared-types'] },
});
