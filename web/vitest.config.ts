import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    globals: false,
    setupFiles: ['src/test/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
    coverage: {
      provider: 'v8',
      reporter: ['text', 'lcov'],
      include: ['src/**/*.{ts,tsx}'],
      // Only these are excluded from the 70 percent gate (D-15): generated client code, the entry file that
      // just mounts the app, test support and the tests themselves. Anything else counts.
      exclude: [
        'src/api/generated/**',
        'src/main.tsx',
        'src/test/**',
        '**/*.test.*',
        'e2e/**',
        '*.config.*',
      ],
      thresholds: { lines: 70, functions: 70, statements: 70, branches: 70 },
    },
  },
});
