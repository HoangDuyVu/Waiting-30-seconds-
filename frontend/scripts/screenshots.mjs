// Captures the README use-case screenshots at iPhone 16 Pro Max size (440x956 CSS px, 2x) with a locally installed
// Edge or Chrome (no browser download). Needs the backend (8787) and the web dev server (5180) running.
//   npm run screenshots                       -> writes ../docs/screenshots
//   BROWSER=path/to/chrome.exe npm run screenshots
// The admin screenshot is taken only when ADMIN_EMAIL and ADMIN_PASSWORD are set (a local test admin account).
import puppeteer from 'puppeteer-core';
import fs from 'node:fs';

const OUT = process.argv[2] ?? new URL('../../docs/screenshots', import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1');
const BASE = 'http://localhost:5180';
const API = 'http://localhost:8787/api';
fs.mkdirSync(OUT, { recursive: true });

const browser = await puppeteer.launch({
  executablePath: process.env.BROWSER ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true,
  args: ['--lang=vi-VN', '--hide-scrollbars'],
});
const page = await browser.newPage();
await page.emulate({
  viewport: { width: 440, height: 956, deviceScaleFactor: 2, isMobile: true, hasTouch: true },
  userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1',
});
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const done = [];

async function shot(name) {
  await wait(700); // let entry animations finish
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: `${OUT}/${name}.png` });
  done.push(name);
  console.log('shot', name);
}
async function click(text, sel = 'button') {
  const ok = await page.evaluate((t, s) => {
    const el = [...document.querySelectorAll(s)].reverse().find((b) => b.textContent.trim() === t || b.textContent.trim().startsWith(t));
    if (el) { el.scrollIntoView({ block: 'center' }); el.click(); return true; }
    return false;
  }, text, sel);
  if (!ok) throw new Error('No button: ' + text);
  await wait(450);
}
async function typeIn(selector, text) {
  await page.$eval(selector, (el, v) => {
    const setter = Object.getOwnPropertyDescriptor(el.constructor.prototype, 'value').set;
    setter.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  }, text);
  await wait(150);
}
async function scrollChatTo(selector, block = 'start') {
  await page.evaluate((s, b) => { const els = document.querySelectorAll(s); els[els.length - 1]?.scrollIntoView({ block: b }); }, selector, block);
  await wait(500);
}
async function api(method, path, body, token) {
  const r = await fetch(API + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  return r.json();
}

// 1. Login
await page.goto(BASE, { waitUntil: 'networkidle0' });
await page.evaluate(() => localStorage.clear());
await page.reload({ waitUntil: 'networkidle0' });
await shot('01-dang-nhap');

// 2. Onboarding and profile
await click('Dùng thử không cần tài khoản');
await wait(800);
await shot('02-lam-quen');
await click('Sinh viên'); await wait(400);
await click('TP.HCM'); await wait(400);
await click('Zalo'); await click('Messenger'); await click('Tiếp'); await wait(300);
await click('Suýt bị lừa'); await wait(400);
await click('Việc làm thêm'); await click('Mua bán online'); await click('Xem hồ sơ');
await wait(1200);
await shot('03-ho-so');

// Give this guest some progress so the home screen shows Tofu's growth and a finished lesson.
const token = await page.evaluate(() => localStorage.getItem('dung30s.token'));
for (const id of ['g-gio-vang', 'viec-nhe-luong-cao-nhiem-vu']) {
  const q = await api('GET', `/lessons/${id}/quiz`, null, token);
  await api('POST', `/lessons/${id}/score`, { answers: q.questions.map((x) => x.answer) }, token);
}

// 3. Home with the pet
await click('Vào app');
await wait(1500);
await shot('04-trang-chu');

// 4. Check a message: agent steps and probe questions
await page.click('.tabbar .tab-center');
await wait(900);
await typeIn('.composer textarea', 'Chị bên tuyển CTV sàn TMĐT nè, làm nhiệm vụ like đơn hưởng hoa hồng 300-500k/ngày. Em nạp 200k làm nhiệm vụ đầu tiên, hoàn lại 260k ngay. Thêm Telegram chị để nhận nhiệm vụ nha.');
await page.click('.composer button[aria-label="Gửi"]');
await page.waitForSelector('.qr', { timeout: 30000 });
await wait(600);
await shot('05-kiem-tra-hoi-do');
for (const a of ['Chưa từng gặp', 'Không khớp, tên người lạ', 'Không']) {
  const has = await page.evaluate((t) => [...document.querySelectorAll('.qr')].some((b) => b.textContent.trim() === t), a);
  if (has) await click(a, '.qr'); else await page.evaluate(() => document.querySelector('.qr')?.click());
  await wait(1200);
  if (await page.$('.rx')) break;
}
for (let i = 0; i < 4 && !(await page.$('.rx')); i++) { await page.evaluate(() => document.querySelector('.qr')?.click()); await wait(1200); }
await page.waitForSelector('.rx', { timeout: 30000 });
await scrollChatTo('.msg.bot.wide .bb .rounded-\\[14px\\]');
await shot('06-ket-qua');
await scrollChatTo('.rx', 'center');
await shot('07-thu-phan-ung');

// 5. Reaction test
await page.evaluate(() => document.querySelector('.rx-copy')?.click());
await wait(300);
await click('Họ trả lời rồi');
await typeIn('.composer textarea', 'Em cứ nạp trước đi, chị bận không gọi được đâu. Nhiệm vụ này hết hạn trong 30 phút đó.');
await page.click('.composer button[aria-label="Gửi"]');
await wait(2500);
await scrollChatTo('.msg.bot.wide', 'end');
await shot('08-phan-ung');

// 6. Report a scam number in chat, with Undo
await page.click('.chat-h button[aria-label="Quay lại"]');
await wait(900);
await click('Báo số lừa');
await wait(800);
await typeIn('.composer textarea', 'Số 0909 123 456 gọi mình xưng shipper, bắt chuyển phí vào STK 0451000123456 Vietcombank, link giaohang-nhanh.top');
await page.click('.composer button[aria-label="Gửi"]');
await page.waitForSelector('.rk-list', { timeout: 30000 });
await scrollChatTo('.rk-list', 'center');
await shot('09-bao-so-lua');

// 7. Scam feed and card detail
await page.click('.chat-h button[aria-label="Quay lại"]');
await wait(900);
await click('Chiêu mới', '.tabbar button');
await wait(1200);
await shot('10-chieu-moi');
await page.evaluate(() => [...document.querySelectorAll('.view .list .li')].find((l) => /công an/i.test(l.textContent))?.click());
await wait(900);
await shot('11-chi-tiet-the');
await page.evaluate(() => { const v = [...document.querySelectorAll('.view.over')].pop(); v.querySelector('.rx')?.scrollIntoView({ block: 'start' }); });
await wait(500);
await shot('12-nguon-va-cau-thu');

// 8. Quiz
const cardId = 'gia-danh-cong-an-tai-khoan-tam-giu';
const quiz = await api('GET', `/lessons/${cardId}/quiz`, null, token);
await click('Đã đọc xong');
await page.waitForSelector('.opt', { timeout: 20000 });
await wait(500);
const wrong = (quiz.questions[0].answer + 1) % 4;
await page.evaluate((k) => { const v = [...document.querySelectorAll('.view.over')].pop(); v.querySelectorAll('.opt')[k].click(); }, wrong);
await wait(600);
await shot('13-trac-nghiem');
await click('Câu tiếp');
for (let i = 1; i < quiz.questions.length; i++) {
  await page.evaluate((k) => { const v = [...document.querySelectorAll('.view.over')].pop(); v.querySelectorAll('.opt')[k].click(); }, quiz.questions[i].answer);
  await wait(350);
  await click(i < quiz.questions.length - 1 ? 'Câu tiếp' : 'Xem kết quả');
}
await wait(1500);
await shot('14-ket-qua-trac-nghiem');
await click('Xong');
await page.evaluate(() => [...document.querySelectorAll('.view.over')].pop()?.querySelector('.iconbtn')?.click());
await wait(800);

// 9. Golden hour
await click('Giờ vàng', '.tabbar button');
await wait(900);
await typeIn('textarea', 'Lúc 21h14 tôi chuyển 15.000.000đ vào STK 1903 5566 7788 Techcombank tên NGUYEN VAN A theo lời người xưng công an, nói tài khoản tôi liên quan rửa tiền.');
await click('Bắt đầu');
await wait(2500);
await click('Xong, bước tiếp');
await wait(700);
await shot('15-gio-vang');

// 10. Drill
await click('Diễn tập', '.tabbar button');
await wait(900);
await click('Chơi');
await wait(2000);
await click('Cụ thể là sao ạ?', '.qr');
await wait(2000);
await shot('16-dien-tap');

// 11. Admin audit log (local test admin account)
const admin = process.env.ADMIN_EMAIL && process.env.ADMIN_PASSWORD
  ? await api('POST', '/auth/login', { email: process.env.ADMIN_EMAIL, password: process.env.ADMIN_PASSWORD })
  : {};
if (admin.token) {
  await page.evaluate((t) => localStorage.setItem('dung30s.token', t), admin.token);
  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await wait(1200);
  const skip = await page.evaluate(() => { const b = [...document.querySelectorAll('button')].find((x) => x.textContent.trim() === 'Bỏ qua'); b?.click(); return !!b; });
  if (skip) await wait(800);
  await page.click('button[aria-label="Tài khoản"]');
  await wait(1200);
  await click('Quản trị');
  await wait(1200);
  await click('Nhật ký', '.chip');
  await wait(800);
  await shot('17-quan-tri-nhat-ky');
}

await browser.close();
console.log('DONE', done.length);
