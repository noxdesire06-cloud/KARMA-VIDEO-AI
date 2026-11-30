import { readdir, readFile, mkdir, writeFile } from 'node:fs/promises';
import { extname, join } from 'node:path';

const web = process.argv[2] ?? 'docs/web';
const destination = process.argv[3] ?? 'dist/server';
const types = {
  '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.png': 'image/png', '.webmanifest': 'application/manifest+json', '.txt': 'text/plain; charset=utf-8',
};
const assets = {};
for (const name of (await readdir(web)).sort()) {
  const extension = extname(name);
  if (!types[extension]) throw new Error('Unsupported asset: ' + name);
  const data = await readFile(join(web, name));
  const binary = extension === '.png';
  assets['/' + name] = [types[extension], binary, data.toString(binary ? 'base64' : 'utf8')];
}

await mkdir(destination, { recursive: true });
const code = await readFile(new URL('./agnes-worker.mjs', import.meta.url), 'utf8');
await writeFile(join(destination, 'index.js'), 'const ASSETS = ' + JSON.stringify(assets) + ';\n' + code);
