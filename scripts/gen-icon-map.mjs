import fs from 'node:fs';

const source = process.argv[2] ?? '/tmp/symbols.codepoints';
const lines = fs.readFileSync(source, 'utf8').trim().split('\n');
const entries = lines
  .map((line) => line.trim().split(/\s+/))
  .filter((parts) => parts.length === 2)
  .sort((a, b) => a[0].localeCompare(b[0]));

const body = entries.map(([name, code]) => `  ${JSON.stringify(name)}: '${code}',`).join('\n');
const out = `// Generated from Google's Material Symbols codepoints file.\n// Run \`node scripts/gen-icon-map.mjs <codepoints>\` to refresh.\nexport const ICON_MAP: Record<string, string> = {\n${body}\n};\n`;
fs.writeFileSync(new URL('../src/components/iconMap.ts', import.meta.url), out);
console.log(`Wrote ${entries.length} icons`);
