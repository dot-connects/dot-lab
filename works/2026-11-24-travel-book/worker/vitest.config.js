import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [{ name: 'text-md', transform(code, id) {
    if (id.endsWith('.md')) return { code: `export default ${JSON.stringify(code)};`, map: null };
  } }],
  test: { environment: 'node', maxWorkers: 1 },
});
