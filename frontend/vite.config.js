import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// The project keeps a single .env file in the repository root (see ../.env.example).
const projectRoot = fileURLToPath(new URL('..', import.meta.url));

// During development the browser talks only to the Vite dev server (port 5173).
// Requests to /api/* are forwarded to the Spring Boot backend, so the browser sees a
// single origin and no CORS configuration is needed on the backend.
export default defineConfig(({ mode }) => {
  // Load only variables starting with "API_" so database credentials in the same
  // .env file never reach the frontend tooling.
  const env = loadEnv(mode, projectRoot, 'API_');
  const apiProxyTarget = env.API_PROXY_TARGET || 'http://localhost:8080';

  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 5173,
      proxy: {
        '/api': apiProxyTarget,
      },
    },
  };
});
