import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react()],
  // The Spring Boot app, so the UI and the API share one origin.
  server: { proxy: { "/api": "http://localhost:8080" } },
  // The one the browser tests start.
  preview: { proxy: { "/api": "http://localhost:18080" } },
  test: {
    environment: "jsdom",
    include: ["src/**/*.test.{ts,tsx}"],
    setupFiles: ["./test/setup.ts"],
    coverage: {
      provider: "v8",
      include: ["src/**/*.{ts,tsx}"],
      reporter: ["text", "html"],
      // The same limits as JaCoCo in pom.xml.
      thresholds: { lines: 80, branches: 70 },
    },
  },
});
