// The clips recorded from the live site, in story order. Each gets the helpers from rec.mjs.
export const SITE = 'https://30s.tofulingo.com/';

const opt = (h, label) => h.page.locator('button.opt', { hasText: label }).first();
const tab = (h, label) => h.page.locator('nav.tabbar button, nav.tabbar a', { hasText: label }).first();

export const clips = {
  /** Fresh guest: start screen, "Dùng thử", the 5 onboarding questions, the profile. */
  async login(h) {
    await h.wait(1800);
    h.mark('start');
    await h.tap('Dùng thử không cần tài khoản', { pause: 1500 });
    h.mark('q1');
    await h.tap(opt(h, 'Đi làm'), { pause: 1100 });
    await h.tap(opt(h, 'TP.HCM'), { pause: 1100 });
    await h.tap(opt(h, 'Zalo'), { pause: 350 });
    await h.tap(opt(h, 'Telegram'), { pause: 350 });
    await h.tap(opt(h, 'TikTok'), { pause: 500 });
    await h.tap(h.page.getByRole('button', { name: 'Tiếp' }), { pause: 1000 });
    await h.tap(opt(h, 'Suýt bị lừa'), { pause: 1100 });
    await h.tap(opt(h, 'Đầu tư'), { pause: 350 });
    await h.tap(opt(h, 'Mua bán online'), { pause: 500 });
    await h.tap(h.page.getByRole('button', { name: 'Xem hồ sơ' }), { pause: 400 });
    h.mark('profile');
    await h.wait(3500);
    await h.scroll(500, 1400);
    await h.wait(2000);
    h.mark('enter');
    await h.tap(h.page.getByRole('button', { name: 'Vào app' }), { pause: 3000 });
    h.mark('home');
  },

  /** Home: Tofu with its bubble, pat it, scroll through today's lesson, shortcuts, "Lỡ bị lừa". */
  async home(h) {
    await h.page.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(2500);
    h.mark('pat');
    await h.tap(h.page.getByRole('button', { name: 'Vuốt ve Tofu' }), { pause: 1800 });
    h.mark('scroll');
    await h.scroll(700, 1600);
    await h.wait(1500);
    await h.scroll(900, 1600);
    await h.wait(1800);
    await h.scroll(-2000, 1200);
    await h.wait(800);
  },

  /** Chat with Tofu: paste a job scam, watch the agent's steps, answer the 3 probe questions, then test their reaction. */
  async check(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1200);
    await h.tap('Kiểm tra tin nhắn', { pause: 1500 });
    h.mark('compose');
    const box = p.locator('textarea').first();
    await h.type(box, 'Chào em, bên chị tuyển cộng tác viên làm nhiệm vụ online tại nhà, mỗi đơn hoa hồng 15%. Em nạp 200k kích hoạt tài khoản là làm được ngay, làm xong rút liền. Ưu đãi chỉ trong hôm nay thôi, em nhắn Telegram cho chị để nhận nhiệm vụ nha.', 12);
    await h.wait(600);
    h.mark('send');
    await h.tap(p.getByRole('button', { name: 'Gửi', exact: true }), { pause: 500 });
    h.mark('agent');
    for (let i = 0; i < 3; i++) {
      const live = p.locator('.choices:not(.done)').first();
      await live.waitFor({ state: 'visible', timeout: 180000 });
      await h.wait(1600);
      h.mark(`q${i + 1}`);
      if (i === 1) {
        await h.tap(live.locator('button.choice.other'), { pause: 500 });
        await h.type(live.locator('input, textarea').first(), 'Họ bảo nạp xong mới được rút', 30);
        await h.tap(live.getByRole('button', { name: 'Gửi câu trả lời' }), { pause: 800 });
      } else {
        await h.tap(live.locator('button.choice').first(), { pause: 800 });
      }
    }
    await p.getByText('Thử phản ứng').first().waitFor({ timeout: 180000 });
    h.mark('verdict');
    await h.wait(5000);
    await h.scroll(500, 1500);
    await h.wait(4000);
    await h.scroll(600, 1500);
    await h.wait(2500);
    h.mark('react');
    await h.tap(p.getByRole('button', { name: 'Họ trả lời rồi' }).first(), { pause: 900 });
    await h.type(box, 'Gặp trực tiếp thì không được đâu em, chị đang bận lắm. Em nạp nhanh trước 5h chiều nay nha, không là hết suất.', 14);
    await h.tap(p.getByRole('button', { name: 'Gửi', exact: true }), { pause: 500 });
    await p.locator('.msg.bot', { hasText: '→' }).or(p.locator('.msg.bot', { hasText: 'Vẫn:' })).first().waitFor({ timeout: 180000 });
    h.mark('reaction');
    await h.wait(1500);
    await h.scroll(800, 1200);
    await h.wait(5000);
  },

  /** "Báo số lừa" shortcut: report an obviously fake number in plain words, then undo it (keeps the shared list clean). */
  async report(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1200);
    await h.tap(p.locator('button', { hasText: 'Báo số lừa' }).first(), { pause: 1600 });
    h.mark('compose');
    const box = p.locator('textarea').first();
    await h.type(box, 'Số 0900 000 111 gọi xưng công an, bắt mình chuyển tiền vào tài khoản tạm giữ', 22);
    await h.tap(p.getByRole('button', { name: 'Gửi', exact: true }), { pause: 500 });
    await p.getByText('Đã lưu vào kho cảnh báo').first().waitFor({ timeout: 120000 });
    h.mark('saved');
    await h.wait(3500);
    const undo = p.getByRole('button', { name: /Hoàn tác/ }).first();
    if (await undo.count()) { h.mark('undo'); await h.tap(undo, { pause: 2500 }); }
  },

  /** Chiêu mới: today's lesson (x2 KN), read it, the 5-question quiz (one wrong on purpose, to show the explanation). */
  async learn(h) {
    const p = h.page;
    let quiz = null;
    p.on('response', async (r) => { if (/\/lessons\/.+\/quiz$/.test(r.url())) quiz = await r.json().catch(() => null); });
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(800);
    await h.wait(1500);
    h.mark('today');
    await h.tap(p.getByText('BÀI HÔM NAY', { exact: false }).first(), { pause: 1800 });
    h.mark('read');
    for (let i = 0; i < 4; i++) { await h.scroll(420, 1400); await h.wait(1300); }
    await h.tap(p.getByRole('button', { name: /Đã đọc xong/ }), { pause: 1500 });
    for (let t = 0; t < 60 && !quiz; t++) await h.wait(500);
    h.mark('quiz');
    const qs = quiz?.questions ?? [];
    for (let i = 0; i < 5; i++) {
      await p.locator('button.opt').first().waitFor({ timeout: 60000 });
      await h.wait(1300);
      const right = qs[i]?.answer ?? 0, k = i === 1 ? (right + 1) % 4 : right;
      await h.tap(p.locator('button.opt').nth(k), { pause: i === 1 ? 3800 : 1600 });
      await h.tap(p.getByRole('button', { name: i < 4 ? 'Câu tiếp' : 'Xem kết quả' }), { pause: 900 });
    }
    h.mark('score');
    await h.wait(4500);
    await h.tap(p.getByRole('button', { name: 'Xong', exact: true }).last(), { pause: 1500 });
  },

  /** Chiêu mới tab: the library, filters, one card with its official source and test messages. */
  async library(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1200);
    await h.tap(p.locator('nav.tabbar').getByText('Chiêu mới'), { pause: 1500 });
    h.mark('list');
    await h.tap(p.locator('button.chip', { hasText: 'Tất cả' }).first(), { pause: 1200 });
    await h.scroll(500, 1600);
    await h.wait(900);
    await h.scroll(-500, 900);
    h.mark('card');
    await h.tap(p.getByText('đòi chuyển vào', { exact: false }).locator('visible=true').first(), { pause: 2000 });
    for (let i = 0; i < 4; i++) { await h.scroll(430, 1400); await h.wait(1200); }
    h.mark('source');
    await h.wait(1500);
  },

  /** Lướt tin: the reel feed, swipe through two videos. */
  async reels(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.tap(p.locator('nav.tabbar').getByText('Chiêu mới'), { pause: 1200 });
    await h.tap(p.locator('button.reels-entry'), { pause: 6000 });
    h.mark('reel1');
    await h.swipe(-520);
    await h.wait(6000);
    h.mark('reel2');
    await h.swipe(-520);
    await h.wait(6000);
  },

  /** Diễn tập, chat: play along for two messages, stop at the first scam sign. */
  async drill(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.tap(p.locator('nav.tabbar').getByText('Diễn tập'), { pause: 1800 });
    h.mark('list');
    await h.scroll(400, 1200);
    await h.wait(800);
    await h.tap(p.getByRole('button', { name: 'Chơi' }).first(), { pause: 500 });
    const box = p.locator('textarea').first();
    const said = ['Ai vậy ạ?', 'Dạ, có chuyện gì không ạ?', 'Mình không chuyển tiền đâu. Mình sẽ gọi số tổng đài chính thức để kiểm tra.'];
    for (let i = 0; i < 3; i++) {
      await p.locator('.msg.bot .bb .dots').waitFor({ state: 'detached', timeout: 120000 }).catch(() => {});
      await h.wait(4500);
      h.mark(`turn${i + 1}`);
      await h.type(box, said[i], 30);
      await h.tap(p.getByRole('button', { name: 'Gửi', exact: true }), { pause: 1500 });
      if (await p.getByText('Kết quả diễn tập').count()) break;
    }
    await p.getByText('Kết quả diễn tập').first().waitFor({ timeout: 120000 });
    await h.wait(1500);
    h.mark('debrief');
    await h.scroll(600, 1400);
    await h.wait(5000);
  },

  /** Diễn tập, phone call: the incoming "police" call, answer, reply with the quick buttons, hang up. */
  async call(h) {
    const p = h.page;
    // A silent stand-in for the browser's Vietnamese voice: the app speaks as on a real phone, and every line is
    // logged with its time so the caller can be voiced in the edit.
    await p.exposeFunction('__said', (s, ms) => h.mark(`caller|${ms}|${s}`));
    await p.addInitScript(() => {
      const v = { lang: 'vi-VN', name: 'Tiếng Việt', voiceURI: 'vi-VN', localService: true, default: true };
      const synth = { speaking: false, pending: false, paused: false, getVoices: () => [v], addEventListener() {}, removeEventListener() {},
        cancel() { this.speaking = false; }, pause() {}, resume() {},
        speak(u) { const ms = Math.max(900, u.text.length * 68); this.speaking = true; window.__said(u.text, ms);
          setTimeout(() => { this.speaking = false; u.onend && u.onend(new Event('end')); }, ms); } };
      Object.defineProperty(window, 'speechSynthesis', { value: synth, configurable: true });
    });
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.tap(p.locator('nav.tabbar').getByText('Diễn tập'), { pause: 1500 });
    await h.tap(p.getByRole('button', { name: 'Nghe máy' }).first(), { pause: 3500 });
    h.mark('ring');
    await h.tap(p.getByRole('button', { name: 'Trả lời' }), { pause: 9000 });
    h.mark('talk');
    await h.wait(14000);
    h.mark('hangup');
    const end = p.getByRole('button', { name: 'Kết thúc cuộc gọi' });
    if (await end.isEnabled().catch(() => false)) await h.tap(end, { pause: 1500 });
    await h.wait(2000);
    await h.scroll(500, 1200);
    h.mark('result');
    await h.wait(6000);
  },

  /** Giờ vàng: tell what happened, Tofu builds the 6 steps, the bank script, the police report draft. */
  async golden(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1500);
    h.mark('home');
    await h.tap(p.locator('button', { hasText: 'Lỡ chuyển' }).first(), { pause: 1500 });
    h.mark('story');
    await h.type(p.locator('textarea').first(), '21h14 tối nay tôi chuyển 3 triệu qua MoMo cho người xưng công an, họ bảo chuyển vào tài khoản tạm giữ để chứng minh trong sạch.', 14);
    await h.wait(500);
    await p.locator('textarea').first().blur();
    await h.wait(400);
    await h.tap(p.getByRole('button', { name: 'Bắt đầu' }), { pause: 1500 });
    const err = await p.locator('.toast, [role=status], .text-danger').allInnerTexts().catch(() => []);
    if (err.length) console.log('  on screen:', err.join(' | '));
    if (await p.getByRole('button', { name: 'Bắt đầu' }).count()) await h.tap(p.getByRole('button', { name: 'Bắt đầu' }), { pause: 500 });
    await p.getByRole('button', { name: /Xong, bước tiếp/ }).waitFor({ timeout: 120000 });
    for (let i = 0; i < 6; i++) {
      h.mark(`step${i + 1}`);
      await h.wait(2600);
      const draft = p.getByRole('button', { name: 'Xem đơn soạn sẵn' });
      if (await draft.count()) { await h.tap(draft, { pause: 1500 }); await h.scroll(380, 1600); await h.wait(1500); await h.scroll(380, 1600); await h.wait(1200); }
      if (i < 5) await h.tap(p.getByRole('button', { name: /Xong, bước tiếp/ }), { pause: 900 });
    }
    h.mark('end');
    await h.wait(1500);
  },

  /** Tài khoản: AI quota today, tokens this month, history. */
  async account(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(800);
    await h.tap(p.locator('header button, .view button').filter({ has: p.locator('svg') }).first(), { pause: 1500 });
    h.mark('account');
    await h.scroll(500, 1500);
    await h.wait(2500);
  },

  /** The coming-soon MoMo transfer demo: the intro film, then the 30-second warning. */
  async transfer(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(800);
    await h.tap(p.locator('button', { hasText: 'Chuyển tiền' }).first(), { pause: 500 });
    h.mark('film');
    await h.wait(26000);
    h.mark('try');
    const t = p.getByRole('button', { name: /Tự thử demo/ });
    if (await t.count()) await h.tap(t, { pause: 2500 });
    await h.wait(3000);
  },
  /** Admin (profile "admin"): Quản trị › Nghiên cứu, "Chạy ngay", follow the run live, then read its steps top to bottom. */
  async research(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1500);
    h.mark('home');
    await h.tap(p.getByRole('button', { name: 'Tài khoản', exact: true }), { pause: 1200 });
    await h.tap(p.getByRole('button', { name: /Quản trị/ }), { pause: 1200 });
    await h.tap(p.locator('button.chip', { hasText: 'Nghiên cứu' }), { pause: 1500 });
    h.mark('tab');
    await h.wait(1500);
    if (process.env.DRY) { await p.screenshot({ path: 'out/dry-research.png' }); return; }   // check the way in without spending a run
    await h.tap(p.getByRole('button', { name: 'Chạy ngay' }), { pause: 1500 });
    h.mark('run');
    // Follow the live steps: keep the newest step in view until the run is no longer RUNNING (at most 6 min).
    const until = Date.now() + 6 * 60_000;
    while (Date.now() < until) {
      await h.wait(2500);
      await h.scroll(5000, 900);
      if (!(await p.locator('.tag', { hasText: 'RUNNING' }).count())) break;
    }
    h.mark('done');
    await h.wait(2500);
    // Read it back from the top of the run, slowly.
    await p.evaluate(() => document.querySelector('.tag')?.scrollIntoView({ block: 'start' }));
    await h.scroll(-120, 400);
    await h.wait(1500);
    h.mark('read');
    for (let i = 0; i < 14; i++) { await h.scroll(420, 1100); await h.wait(900); }
    h.mark('end');
    await h.wait(1500);
  },

  /** Admin: publish the new draft card (CARD = part of its title) and approve the new video (VIDEO = part of its title). */
  async approve(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1000);
    await h.tap(p.getByRole('button', { name: 'Tài khoản', exact: true }), { pause: 1000 });
    await h.tap(p.getByRole('button', { name: /Quản trị/ }), { pause: 1500 });
    h.mark('drafts');
    const card = p.locator('.li', { hasText: process.env.CARD || '' }).first();
    await card.scrollIntoViewIfNeeded();
    await h.wait(2500);
    await h.tap(card.getByRole('button', { name: 'Đăng' }), { pause: 2200 });
    h.mark('published');
    if (process.env.VIDEO) {
      await h.tap(p.locator('button.chip', { hasText: 'Lướt tin' }), { pause: 1500 });
      h.mark('feed');
      const row = p.locator('.li', { hasText: process.env.VIDEO }).first();
      await row.scrollIntoViewIfNeeded();
      await h.wait(2500);
      await h.tap(row.getByRole('button', { name: 'Duyệt' }), { pause: 2200 });
      h.mark('approved');
    }
    await h.wait(1000);
  },
  /** Try the card just published: paste a message of that trick into the check, Tofu should name the new card. */
  async tryit(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1200);
    await h.tap('Kiểm tra tin nhắn', { pause: 1500 });
    h.mark('compose');
    const box = p.locator('textarea').first();
    await h.type(box, process.env.MSG, 10);
    await h.wait(600);
    h.mark('send');
    await h.tap(p.getByRole('button', { name: 'Gửi', exact: true }), { pause: 500 });
    h.mark('agent');
    // Answer any probe question with its first choice until the verdict shows.
    const until = Date.now() + 240000;
    while (Date.now() < until) {
      if (await p.getByText('Thử phản ứng').count()) break;
      const live = p.locator('.choices:not(.done)').first();
      if (await live.count()) { await h.wait(1400); await h.tap(live.locator('button.choice').first(), { pause: 800 }); continue; }
      await h.wait(700);
    }
    h.mark('verdict');
    await h.wait(4000);
    for (let i = 0; i < 4; i++) { await h.scroll(380, 1100); await h.wait(1800); }
    h.mark('end');
  },
  /** Like tryit, with a number two other users reported: the verdict counts the reports; then the consent to share
   *  the case anonymously ("Chia sẻ ẩn danh"), and Undo (keeps the live data clean). */
  async tryit2(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1200);
    await h.tap('Kiểm tra tin nhắn', { pause: 1500 });
    h.mark('compose');
    await h.type(p.locator('textarea').first(), process.env.MSG, 9);
    await h.wait(500);
    h.mark('send');
    await h.tap(p.getByRole('button', { name: 'Gửi', exact: true }), { pause: 500 });
    h.mark('agent');
    const until = Date.now() + 240000;
    while (Date.now() < until) {
      if (await p.getByText('Thử phản ứng').count()) break;
      const live = p.locator('.choices:not(.done)').first();
      if (await live.count()) { await h.wait(1300); await h.tap(live.locator('button.choice').first(), { pause: 800 }); continue; }
      await h.wait(700);
    }
    h.mark('verdict');
    await h.wait(1500);
    // Bring the community lines (reports, people who met it) into view and hold.
    await p.getByText('người đã báo cáo').first().scrollIntoViewIfNeeded().catch(() => {});
    await h.scroll(-120, 500);
    h.mark('reports');
    await h.wait(4000);
    await h.tap(p.getByRole('button', { name: 'Chia sẻ ẩn danh' }).last(), { pause: 1800 });
    h.mark('consent');
    await h.wait(1500);
    await h.tap(p.locator('.share-case button', { hasText: 'Chia sẻ ẩn danh' }).first(), { pause: 600 });
    await p.getByText('Đã chia sẻ ẩn danh').first().waitFor({ timeout: 90000 });
    h.mark('shared');
    await h.scroll(300, 600);
    await h.wait(3500);
    await h.tap(p.locator('.share-case button', { hasText: 'Hoàn tác' }).first(), { pause: 1500 });
    h.mark('undone');
    await h.wait(1500);
  },
  /** A user suggests a warning video for Lướt tin (URL = the link): Tofu screens it, it waits for the team. */
  async suggest(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1200);
    await h.tap(tab(h, 'Chiêu mới'), { pause: 1500 });
    h.mark('feed');
    await h.tap(p.getByRole('button', { name: /Đề xuất tin, video/ }).first(), { pause: 1200 });
    h.mark('sheet');
    await h.type(p.locator('input[inputmode="url"]'), process.env.URL, 12);
    await h.type(p.locator('.sheet textarea'), 'Video công an cảnh báo 4 chiêu lừa công nghệ, nên đăng cho mọi người xem', 22);
    await h.wait(500);
    h.mark('send');
    await h.tap(p.getByRole('button', { name: /Gửi đề xuất/ }), { pause: 500 });
    await p.locator('.sheet .live-in').first().waitFor({ timeout: 90000 });
    h.mark('screened');
    await h.wait(5000);
  },

  /** Admin: Quản trị › Lướt tin, the suggestion with Tofu's screening, "Duyệt" (VIDEO = part of its title). */
  async feedok(h) {
    const p = h.page;
    await p.goto(SITE, { waitUntil: 'networkidle' });
    await h.wait(1000);
    await h.tap(p.getByRole('button', { name: 'Tài khoản', exact: true }), { pause: 1000 });
    await h.tap(p.getByRole('button', { name: /Quản trị/ }), { pause: 1500 });
    await h.tap(p.locator('button.chip', { hasText: 'Lướt tin' }), { pause: 2500 });
    h.mark('pending');
    const row = p.locator('.li', { hasText: process.env.VIDEO }).first();
    await row.scrollIntoViewIfNeeded().catch(() => {});
    await h.wait(3500);
    await h.tap(row.getByRole('button', { name: 'Duyệt' }), { pause: 2500 });
    h.mark('approved');
    await h.wait(1000);
  },
};
