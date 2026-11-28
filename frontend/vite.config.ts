import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig(({ mode }) => {
  // API_TARGET (shell or .env.local) points the dev proxy at another backend.
  const apiTarget = loadEnv(mode, process.cwd(), '').API_TARGET || 'http://localhost:8787';
  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 5180,
      strictPort: true,
      host: true,
      proxy: { '/api': { target: apiTarget, changeOrigin: true } },
    },
  };
});
