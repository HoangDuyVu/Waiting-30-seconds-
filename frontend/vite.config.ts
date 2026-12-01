import { existsSync, readFileSync } from 'node:fs';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig(({ mode }) => {
  // API_TARGET (shell or .env.local) points the dev proxy at another backend.
  const apiTarget = loadEnv(mode, process.cwd(), '').API_TARGET || 'http://localhost:8787';
  // `npm run dev:https`: a phone on the same Wi-Fi can use the mic (Safari and Chrome allow it only over HTTPS).
  // The certificate is a local self-signed one in .cert/ (not committed).
  const pfx = '.cert/dev.pfx';
  const https = mode === 'https' && existsSync(pfx) ? { pfx: readFileSync(pfx), passphrase: 'dung30s-dev' } : undefined;
  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 5180,
      strictPort: true,
      host: true,
      // VS Code port forwarding (Dev Tunnels) serves the dev server on a *.devtunnels.ms address.
      allowedHosts: ['.devtunnels.ms'],
      https,
      proxy: { '/api': { target: apiTarget, changeOrigin: true } },
    },
  };
});
