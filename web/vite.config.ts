import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// One origin for the browser: the dev server forwards /api to the backend, so there is no CORS.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:8081',
    },
  },
});
