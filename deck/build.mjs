// build.mjs: deck.src.html + fonts + Tofu -> out/deck.html, then PDF (16:9, 1920x1080 px per page) and one PNG per slide.
//   cd deck; node build.mjs            (Playwright from ../video/node_modules)
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';
const { chromium } = createRequire(import.meta.url)('../video/node_modules/playwright');

const FE = '../frontend/node_modules/@fontsource-variable';
const VI = 'U+0102-0103,U+0110-0111,U+0128-0129,U+0168-0169,U+01A0-01A1,U+01AF-01B0,U+0300-0301,U+0303-0304,U+0308-0309,U+0323,U+0329,U+1EA0-1EF9,U+20AB';
const font = (family, file, range) => `@font-face{font-family:'${family}';font-weight:100 900;font-display:block;src:url(data:font/woff2;base64,${readFileSync(`${FE}/${file}`).toString('base64')}) format('woff2');${range ? `unicode-range:${range};` : ''}}`;
const fonts = [
  font('Inter', 'inter/files/inter-latin-wght-normal.woff2'),
  font('Inter', 'inter/files/inter-vietnamese-wght-normal.woff2', VI),
  font('Baloo', 'baloo-2/files/baloo-2-latin-wght-normal.woff2'),
  font('Baloo', 'baloo-2/files/baloo-2-vietnamese-wght-normal.woff2', VI),
].join('\n');

mkdirSync('out', { recursive: true });
const html = readFileSync('deck.src.html', 'utf8').replace('/*FONTS*/', fonts).replace('/*TOFU*/', readFileSync('../video/tofu.js', 'utf8'));
writeFileSync('deck.html', html);   // next to img/, so the screenshots load

const b = await chromium.launch();
// Slides are shot at 2x and the PDF is made of those images: a PDF with CSS shadows (soft masks) shows grey boxes in
// macOS Preview, an image PDF looks the same in every viewer.
const p = await b.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 2 });
const errs = []; p.on('pageerror', (e) => errs.push(e.message));
await p.goto(pathToFileURL('deck.html').href, { waitUntil: 'load' });
await p.evaluate(() => document.fonts.ready);
await p.waitForTimeout(500);
const n = await p.locator('section.slide').count();
const shots = [];
for (let i = 0; i < n; i++) {
  const f = `out/slide-${String(i + 1).padStart(2, '0')}.jpg`;
  await p.locator('section.slide').nth(i).screenshot({ path: f, type: 'jpeg', quality: 90 });
  shots.push(f);
}
const pages = `<!doctype html><style>@page{size:1920px 1080px;margin:0}*{margin:0}img{display:block;width:1920px;height:1080px;break-after:page}</style>`
  + shots.map((f) => `<img src="${f}">`).join('');
writeFileSync('out-pages.html', pages);
const q = await b.newPage();
await q.goto(pathToFileURL('out-pages.html').href, { waitUntil: 'load' });
await q.pdf({ path: 'out/Dung30Giay-MoMoTechContest2026.pdf', width: '1920px', height: '1080px', printBackground: true, preferCSSPageSize: true });
console.log(`${n} slides`, errs.length ? errs : 'ok');
await b.close();
