// rec.mjs: record one clip of the live site as timestamped frames (CDP screencast) plus every tap.
//   node rec.mjs <clip> [--fresh] [--show]
// Clips are in clips.mjs. The browser profile (guest login, onboarding answers) is kept in out/profile,
// so clips can be recorded one by one; --fresh starts a new guest.
// Writes out/clips/<clip>/f00001.jpg... and out/clips/<clip>/clip.json:
//   { w, h, frames: [{ t, f }], taps: [{ t, x, y }], marks: [{ t, name }], duration }
import { chromium } from 'playwright';
import { mkdirSync, writeFileSync, rmSync, existsSync } from 'node:fs';
import { clips, SITE } from './clips.mjs';

const [, , name, ...flags] = process.argv;
if (!clips[name]) { console.log('clips:', Object.keys(clips).join(', ')); process.exit(1); }
const W = 430, H = 932, DSF = 2;
const profile = 'out/' + (flags.find((f) => f.startsWith('--profile='))?.slice(10) || 'profile');
if (flags.includes('--fresh')) rmSync(profile, { recursive: true, force: true });
const dir = `out/clips/${name}`;
rmSync(dir, { recursive: true, force: true }); mkdirSync(dir, { recursive: true });

const ctx = await chromium.launchPersistentContext(profile, {
  channel: 'msedge', headless: !flags.includes('--show'),
  viewport: { width: W, height: H }, deviceScaleFactor: DSF, isMobile: true, hasTouch: true, locale: 'vi-VN',
  timezoneId: 'Asia/Ho_Chi_Minh',
  userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1',
  permissions: ['microphone'],
});
const page = ctx.pages()[0] || await ctx.newPage();
const cdp = await ctx.newCDPSession(page);
const frames = [], taps = [], marks = [];
let n = 0, t0 = null;
const now = () => Date.now() / 1000;
cdp.on('Page.screencastFrame', async ({ data, metadata, sessionId }) => {
  const f = `f${String(++n).padStart(5, '0')}.jpg`;
  writeFileSync(`${dir}/${f}`, Buffer.from(data, 'base64'));
  frames.push({ t: metadata.timestamp ?? now(), f });
  cdp.send('Page.screencastFrameAck', { sessionId }).catch(() => {});
});

const h = {
  page,
  mark: (m) => { marks.push({ t: now(), name: m }); console.log('  mark', m); },
  wait: (ms) => page.waitForTimeout(ms),
  /** Tap the element (a locator, or text to find), log where. */
  async tap(target, { pause = 450 } = {}) {
    const loc = typeof target === 'string' ? page.getByText(target, { exact: false }).first() : target;
    await loc.waitFor({ state: 'visible', timeout: 60000 });
    await loc.scrollIntoViewIfNeeded({ timeout: 2500 }).catch(() => {});   // animated elements never settle
    const b = await loc.boundingBox();
    const x = b.x + b.width / 2, y = b.y + b.height / 2;
    taps.push({ t: now(), x, y });
    await page.touchscreen.tap(x, y);
    await page.waitForTimeout(pause);
  },
  async type(loc, text, delay = 35) {
    await loc.click();
    await loc.pressSequentially(text, { delay });
  },
  async swipe(dy, ms = 380) {      // finger swipe on the middle of the screen (dy < 0: up)
    const x = W / 2, y = H / 2 + 120;
    taps.push({ t: now(), x, y, dy, ms });
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] });
    const steps = 12;
    for (let i = 1; i <= steps; i++) {
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x, y: y + (dy * i) / steps }] });
      await page.waitForTimeout(ms / steps);
    }
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    await page.waitForTimeout(500);
  },
  async scroll(dy, ms = 700, y = H / 2) {     // eased scroll of the scroller under (W/2, y); dy > 0 reads down
    await page.evaluate(async ([dy, ms, x, y]) => {
      let el = document.elementFromPoint(x, y);
      while (el && !(el.scrollHeight > el.clientHeight + 2 && /(auto|scroll)/.test(getComputedStyle(el).overflowY))) el = el.parentElement;
      el = el || document.scrollingElement;
      const from = el.scrollTop, to = Math.max(0, Math.min(el.scrollHeight - el.clientHeight, from + dy)), t0 = performance.now();
      await new Promise((done) => {
        const step = (now) => {
          const k = Math.min(1, (now - t0) / ms), e = k < 0.5 ? 2 * k * k : 1 - (-2 * k + 2) ** 2 / 2;
          el.scrollTop = from + (to - from) * e;
          k < 1 ? requestAnimationFrame(step) : done();
        };
        requestAnimationFrame(step);
      });
    }, [dy, ms, W / 2, y]);
    await page.waitForTimeout(200);
  },
};

if (!page.url().startsWith(SITE)) await page.goto(SITE, { waitUntil: 'networkidle' });
await cdp.send('Page.startScreencast', { format: 'jpeg', quality: 88, maxWidth: W * DSF, maxHeight: H * DSF, everyNthFrame: 1 });
t0 = now();
console.log('recording', name);
try {
  await clips[name](h);
} catch (e) {
  console.error('clip failed:', e.message);
  await page.screenshot({ path: `${dir}/failed.png` });
  process.exitCode = 1;
}
await page.waitForTimeout(600);
await cdp.send('Page.stopScreencast');
await page.waitForTimeout(300);
const start = Math.min(t0, frames[0]?.t ?? t0);
const rel = (a) => a.map((x) => ({ ...x, t: +(x.t - start).toFixed(3) }));
const clip = { w: W * DSF, h: H * DSF, frames: rel(frames), taps: rel(taps), marks: rel(marks), duration: +(now() - start).toFixed(3) };
writeFileSync(`${dir}/clip.json`, JSON.stringify(clip));
console.log(`${name}: ${frames.length} frames, ${clip.duration}s, marks: ${marks.map((m) => m.name).join(', ')}`);
await ctx.close();
