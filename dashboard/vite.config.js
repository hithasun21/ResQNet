import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8000', changeOrigin: true },
      '/sendSOS': { target: 'http://localhost:8000', changeOrigin: true },
      '/getAcknowledgement': { target: 'http://localhost:8000', changeOrigin: true },
      '/uploadAnalytics': { target: 'http://localhost:8000', changeOrigin: true },
    },
  },
});
