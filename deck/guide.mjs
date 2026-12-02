// guide.mjs: guide.src.html -> out/HuongDanSuDung-Dung30Giay.pdf (one A4 page, text stays selectable).
//   cd deck; node guide.mjs
// The judges' password is never written by this script or kept in the repo: the page leaves a blank line for it,
// to be filled in by the team (or set GUIDE_PW in the shell for one build, the value is not saved anywhere).
import { readFileSync, writeFileSync, mkdirSync, rmSync } from 'node:fs';
import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';
const { chromium } = createRequire(import.meta.url)('../video/node_modules/playwright');

const FE = '../frontend/node_modules/@fontsource-variable';
const VI = 'U+0102-0103,U+0110-0111,U+0128-0129,U+0168-0169,U+01A0-01A1,U+01AF-01B0,U+0300-0301,U+0303-0304,U+0308-0309,U+0323,U+0329,U+1EA0-1EF9,U+20AB';
const font = (family, file, range) => `@font-face{font-family:'${family}';font-weight:100 900;src:url(data:font/woff2;base64,${readFileSync(`${FE}/${file}`).toString('base64')}) format('woff2');${range ? `unicode-range:${range};` : ''}}`;
const fonts = [
  font('Inter', 'inter/files/inter-latin-wght-normal.woff2'), font('Inter', 'inter/files/inter-vietnamese-wght-normal.woff2', VI),
  font('Baloo', 'baloo-2/files/baloo-2-latin-wght-normal.woff2'), font('Baloo', 'baloo-2/files/baloo-2-vietnamese-wght-normal.woff2', VI),
].join('\n');

// The mascot, drawn once in a browser from the same SVG code as the video.
const b = await chromium.launch();
const t = await b.newPage();
await t.setContent(`<script>${readFileSync('../video/tofu.js', 'utf8')}</script>`);
const svg = await t.evaluate(() => tofu({ mood: 'alert', size: 64 }));

const pw = process.env.GUIDE_PW ? process.env.GUIDE_PW.replace(/[<>&]/g, '') : '<span class="blank"></span>';
const html = readFileSync('guide.src.html', 'utf8').replace('/*FONTS*/', fonts).replace('/*TOFUSVG*/', svg).replace('/*PASSWORD*/', pw);
mkdirSync('out', { recursive: true });
writeFileSync('out-guide.html', html);
const p = await b.newPage();
await p.goto(pathToFileURL('out-guide.html').href, { waitUntil: 'load' });
await p.evaluate(() => document.fonts.ready);
// Content must end above the footer line (the footer is pinned, so scrollHeight alone misses an overlap).
const over = await p.evaluate(() => { const b = document.querySelector('.body').lastElementChild.getBoundingClientRect().bottom; return Math.ceil(b + 8 - document.querySelector('.foot').getBoundingClientRect().top); });
await p.pdf({ path: 'out/HuongDanSuDung-Dung30Giay.pdf', format: 'A4', printBackground: true, preferCSSPageSize: true });
await p.setViewportSize({ width: 794, height: 1123 });
await p.screenshot({ path: 'out/guide-preview.png', fullPage: false });
rmSync('out-guide.html');
console.log(over > 0 ? `OVERFLOW ${over}px` : 'fits on one page');
await b.close();
