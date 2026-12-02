// build.mjs: join video.src.html with the narration, its timing, the recorded clips and the fonts
// into out/demo.html (a seek(t) page that render.mjs turns into the MP4).
//   node build.mjs
import { readFileSync, writeFileSync, existsSync } from 'node:fs';

const FE = '../frontend/node_modules/@fontsource-variable';
const VI = 'U+0102-0103,U+0110-0111,U+0128-0129,U+0168-0169,U+01A0-01A1,U+01AF-01B0,U+0300-0301,U+0303-0304,U+0308-0309,U+0323,U+0329,U+1EA0-1EF9,U+20AB';
const font = (family, file, range) => `@font-face{font-family:'${family}';font-weight:100 900;font-display:block;src:url(data:font/woff2;base64,${readFileSync(`${FE}/${file}`).toString('base64')}) format('woff2');${range ? `unicode-range:${range};` : ''}}`;
const fonts = [
  font('Inter', 'inter/files/inter-latin-wght-normal.woff2'),
  font('Inter', 'inter/files/inter-vietnamese-wght-normal.woff2', VI),
  font('Baloo', 'baloo-2/files/baloo-2-latin-wght-normal.woff2'),
  font('Baloo', 'baloo-2/files/baloo-2-vietnamese-wght-normal.woff2', VI),
].join('\n');

// node build.mjs --silent : the draft without narration
const SILENT = process.argv.includes('--silent');
const VDIR = process.env.VDIR || 'out/demo';
const clips = {};
for (const c of ['login', 'home', 'check', 'report', 'learn', 'library', 'reels', 'suggest', 'feedok', 'research', 'approve', 'tryit2', 'drill', 'call', 'golden', 'transfer']) {
  const p = `out/clips/${c}/clip.json`;
  if (!existsSync(p)) continue;
  const j = JSON.parse(readFileSync(p, 'utf8'));
  clips[c] = { frames: j.frames.map((f) => [f.t, f.f]), taps: j.taps, duration: j.duration };
}
let lines;
if (!SILENT) {
  const script = JSON.parse(readFileSync('script.json', 'utf8')), timing = JSON.parse(readFileSync(`${VDIR}/timing.json`, 'utf8'));
  lines = script.lines.map(({ id, seg, say }) => ({ id, seg, say, start: timing.lines[id].start, end: timing.lines[id].end }));
}
const data = { clips, lines };
const voice = SILENT ? '' : readFileSync(`${VDIR}/voice.wav`).toString('base64');

let html = readFileSync('video.src.html', 'utf8');
html = html.replace('/*FONTS*/', fonts).replace('/*DATA*/', `window.DATA=${JSON.stringify(data)};window.VOICE='${voice}';`).replace('/*TOFU*/', readFileSync('tofu.js', 'utf8'));
writeFileSync('out/demo.html', html);
console.log(`out/demo.html  ${SILENT ? 'silent' : 'with narration'}, ${Object.keys(clips).length} clips, ${(html.length / 1e6).toFixed(1)} MB`);
