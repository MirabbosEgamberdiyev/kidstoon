// Verifies uz/ru/en dictionaries have identical, non-empty keys.
// Usage: node scripts/check-i18n-parity.mjs
import { buildSync } from 'esbuild';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const dir = mkdtempSync(join(tmpdir(), 'i18n-parity-'));
const outfile = join(dir, 'translations.mjs');
try {
  buildSync({
    entryPoints: [resolve('src/i18n/translations.ts')],
    bundle: true,
    format: 'esm',
    platform: 'node',
    outfile,
    logLevel: 'silent',
  });
  const { translations } = await import(pathToFileURL(outfile).href);
  const locales = ['uz', 'ru', 'en'];
  const all = new Set(locales.flatMap((l) => Object.keys(translations[l])));
  const problems = [];
  for (const key of all) {
    for (const l of locales) {
      const v = translations[l][key];
      if (v === undefined) problems.push(`missing ${l}: ${key}`);
      else if (typeof v !== 'string' || v.trim() === '') problems.push(`empty ${l}: ${key}`);
    }
    const ph = (s) => [...String(s ?? '').matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort().join(',');
    if (new Set(locales.map((l) => ph(translations[l][key]))).size > 1) problems.push(`placeholder mismatch: ${key}`);
  }
  if (problems.length) {
    console.error(problems.join('\n'));
    process.exit(1);
  }
  console.log(`i18n parity OK: ${all.size} keys x ${locales.length} locales`);
} finally {
  rmSync(dir, { recursive: true, force: true });
}
