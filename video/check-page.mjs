// check-page.mjs: open out/demo.html like the renderer; print its length, script errors, and (--lines) where each narration line lands.
import { chromium } from 'playwright';
import { pathToFileURL } from 'node:url';
const b = await chromium.launch({ args: ['--allow-file-access-from-files'] });
const p = await b.newPage({ viewport: { width: 1920, height: 1080 } });
const errs = []; p.on('pageerror', (e) => errs.push(e.message));
await p.goto(pathToFileURL('out/demo.html').href + '?render');
await p.waitForTimeout(800);
console.log('duration', await p.evaluate(() => window.VIDEO.duration), errs.length ? errs : 'ok');
if (process.argv.includes('--lines')) {
  const rows = await p.evaluate(() => (window.DATA.lines || []).map((l) => [l.id, l.seg || '', l.at, l.end - l.start]));
  for (const [id, seg, at, len] of rows) console.log(id.padEnd(8), seg.padEnd(8), at.toFixed(1).padStart(6), '+', len.toFixed(1), '=', (at + len).toFixed(1));
}
await b.close();
