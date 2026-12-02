// signin.mjs: open the live site in a visible phone-sized Edge window with its own profile (default out/admin), and wait
// until a person signs in there with an admin account. The recorder then reuses the profile (--profile=admin).
// Nothing is typed by this script: the person enters their own email and password.
//   node signin.mjs [profile]
import { chromium } from 'playwright';
import { SITE } from './clips.mjs';

const profile = 'out/' + (process.argv[2] || 'admin');
const ctx = await chromium.launchPersistentContext(profile, {
  channel: 'msedge', headless: false, viewport: { width: 430, height: 932 }, locale: 'vi-VN', timezoneId: 'Asia/Ho_Chi_Minh',
});
const page = ctx.pages()[0] || await ctx.newPage();
await page.goto(SITE, { waitUntil: 'networkidle' });
console.log('Waiting for an admin sign-in in the Edge window (up to 30 min)...');
const until = Date.now() + 30 * 60_000;
let role = '';
while (Date.now() < until) {
  role = await page.evaluate(async () => {
    const t = localStorage.getItem('dung30s.token');
    if (!t) return '';
    const r = await fetch('/api/me', { headers: { Authorization: `Bearer ${t}` } }).catch(() => null);
    return r && r.ok ? (await r.json()).user?.role ?? '' : '';
  }).catch(() => '');
  if (role === 'ADMIN') break;
  await page.waitForTimeout(2000);
}
console.log(role === 'ADMIN' ? 'Signed in as admin.' : `Gave up (role: ${role || 'none'}).`);
await page.waitForTimeout(1500);
await ctx.close();
