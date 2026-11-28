import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Dev server on port 3000: the backend's CORS filter allows exactly
// http://localhost:3000 by default (see docs/ARCHITECTURE.md).
export default defineConfig({
  plugins: [react()],
  server: { port: 3000, strictPort: true },
  preview: { port: 3000, strictPort: true },
  build: {
    target: "es2020",
    rollupOptions: {
      output: {
        manualChunks: { vendor: ["react", "react-dom", "react-router-dom"] },
      },
    },
  },
});
