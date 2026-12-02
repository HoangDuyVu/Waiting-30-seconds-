import { Pause, Play, RotateCcw, X } from 'lucide-react';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { MyTofu } from './Pet';

/**
 * "Sắp ra mắt": a short self-playing film of Tofu inside the wallet, drawn in code (no video file). A phone mock-up
 * plays each scene with a finger that taps; story-style bars on top, a caption below. Tap the left or right of the
 * screen to go back or forward. At the end: try the demo yourself.
 */
type Scene = { dur: number; caption: (t: number) => string; render: (t: number) => ReactNode };

const vnd = (n: number) => n.toLocaleString('vi-VN') + 'đ';
/** 0 → 1 between [a] and [b] ms. */
const prog = (t: number, a: number, b: number) => Math.min(1, Math.max(0, (t - a) / (b - a)));
/** Where the finger is at time t: the last point reached; [tap] marks a press. */
type Pt = { at: number; x: number; y: number; tap?: boolean };
function finger(t: number, pts: Pt[]) {
  const cur = [...pts].reverse().find((p) => t >= p.at);
  if (!cur) return null;
  const tapping = cur.tap && t - cur.at < 350;
  return <span className={`vid-finger ${tapping ? 'tap' : ''}`} style={{ left: `${cur.x}%`, top: `${cur.y}%` }} />;
}

/* ---------- Mini wallet screens (inside the mock-up) ---------- */
function Head({ title }: { title: string }) {
  return <div className="vm-h"><span className="text-[15px] leading-none">‹</span><b>{title}</b></div>;
}
function Contacts({ hl }: { hl?: boolean }) {
  const rows = [
    { n: 'Mẹ', p: '0903 ••• 123', c: 'bg-[#fde2e7] text-[#d6336c]', i: 'M' },
    { n: 'Minh (cùng phòng)', p: '0938 ••• 456', c: 'bg-[#dbeafe] text-[#1d6fd6]', i: 'M' },
    { n: 'TRAN THI MAI', p: '0563 ••• 271', c: 'bg-[#fff1d6] text-[#b36b00]', i: 'TM' },
  ];
  return (
    <>
      <Head title="Chuyển tiền" />
      <div className="vm-body">
        <div className="vm-card vm-search">Nhập tên hoặc số điện thoại</div>
        <div className="vm-card !p-0">
          <b className="block px-2.5 pt-2 pb-1 text-[10.5px]">Gần đây</b>
          {rows.map((r, k) => (
            <div key={r.n} className={`vm-row ${hl && k === 2 ? 'on' : ''}`}>
              <span className={`vm-av ${r.c}`}>{r.i}</span>
              <span className="flex-1 min-w-0"><b className="block truncate">{r.n}</b><small>{r.p}</small></span>
            </div>
          ))}
        </div>
      </div>
    </>
  );
}
function Amount({ name, value, who = 'TM' }: { name: string; value: number; who?: string }) {
  return (
    <>
      <Head title="Chuyển tiền" />
      <div className="vm-body">
        <div className="vm-card flex items-center gap-2"><span className="vm-av bg-[#fff1d6] text-[#b36b00]">{who}</span><b className="text-[11px]">{name}</b></div>
        <div className="vm-card">
          <small className="block text-[9.5px] text-ink-3">Số tiền</small>
          <b className="block text-[20px] tabular border-b-2 border-[var(--mm)] pb-0.5">{value.toLocaleString('vi-VN')}<span className="text-ink-3 text-[14px]"> đ</span></b>
        </div>
      </div>
      <div className="vm-foot"><span className="vm-btn">Tiếp tục</span></div>
    </>
  );
}
function Confirm({ name, value }: { name: string; value: number }) {
  return (
    <>
      <Head title="Xác nhận giao dịch" />
      <div className="vm-body">
        <div className="vm-card flex flex-col gap-1.5 text-[10.5px]">
          <div className="flex justify-between"><span className="text-ink-2">Chuyển đến</span><b>{name}</b></div>
          <div className="flex justify-between"><span className="text-ink-2">Phí</span><b>Miễn phí</b></div>
          <div className="flex justify-between items-baseline"><span className="text-ink-2">Tổng tiền</span><b className="text-[14px] text-[var(--mm)]">{vnd(value)}</b></div>
        </div>
      </div>
      <div className="vm-foot"><span className="vm-btn">Xác nhận</span></div>
    </>
  );
}

/* ---------- Scenes ---------- */
const SCENES: Scene[] = [
  {
    dur: 3600,
    caption: () => 'Sắp ra mắt: Tofu ngồi sẵn trong ví điện tử',
    render: (t) => (
      <div className="vm-intro">
        <span className="vid-pill" style={{ opacity: prog(t, 200, 700) }}>Sắp ra mắt</span>
        <div style={{ transform: `scale(${0.6 + 0.4 * prog(t, 0, 600)})` }}><MyTofu mood="happy" size={110} /></div>
        <b className="text-[19px] leading-tight text-center text-balance" style={{ opacity: prog(t, 600, 1100) }}>Tofu trong màn hình chuyển tiền</b>
        <span className="text-[11.5px] text-ink-2 text-center px-4" style={{ opacity: prog(t, 1300, 1800) }}>Cảnh báo ngay trước khi bạn bấm chuyển</span>
      </div>
    ),
  },
  {
    dur: 12500,
    caption: (t) => (t < 4800 ? '1. Chuyển 2 triệu cho một số lạ…' : t < 9000 ? 'Tofu hiện lên: dừng 30 giây, xem lý do' : 'Chat với Tofu trước khi quyết định'),
    render: (t) => {
      const sheet = prog(t, 4800, 5300);
      return (
        <>
          {t < 1500 ? <Contacts hl={t > 1250} /> : t < 3600 ? <Amount name="TRAN THI MAI" value={Math.round(2_000_000 * prog(t, 1700, 2800) / 100_000) * 100_000} /> : t < 9000 ? <Confirm name="TRAN THI MAI" value={2_000_000} /> : null}
          {t >= 4800 && t < 9000 && (
            <div className="vm-dim" style={{ opacity: sheet }}>
              <div className="vm-sheet" style={{ transform: `translateY(${(1 - sheet) * 100}%)` }}>
                <div className="relative w-[62px] h-[62px] mx-auto">
                  <svg viewBox="0 0 72 72" className="absolute inset-0 -rotate-90"><circle cx="36" cy="36" r="31" fill="none" stroke="var(--color-line)" strokeWidth="5" /><circle cx="36" cy="36" r="31" fill="none" stroke="var(--color-danger)" strokeWidth="5" strokeLinecap="round" strokeDasharray="195" strokeDashoffset={195 * prog(t, 5000, 9000) * 0.25} /></svg>
                  <span className="absolute inset-0 grid place-items-center"><MyTofu mood="alert" size={42} /></span>
                </div>
                <b className="block text-[13.5px] mt-1">Khoan! Dừng 30 giây</b>
                {['Số lạ, chưa chuyển bao giờ', 'Tài khoản mới mở 2 ngày', 'Số tiền lớn: 2.000.000đ'].map((r, k) => (
                  <div key={r} className="vm-reason" style={{ opacity: prog(t, 5500 + k * 450, 5800 + k * 450) }}><i />{r}</div>
                ))}
                <span className="vm-btn teal mt-1.5">Chat với Tofu</span>
                <span className="vm-btn soft mt-1">Huỷ giao dịch</span>
              </div>
            </div>
          )}
          {t >= 9000 && (
            <>
              <div className="vm-h teal"><MyTofu mood="calm" size={20} /><b>Tofu</b></div>
              <div className="vm-body gap-1.5">
                <div className="vm-msg bot" style={{ opacity: prog(t, 9100, 9400) }}>Ai nhờ bạn chuyển 2 triệu vậy?</div>
                <div className="vm-msg me" style={{ opacity: prog(t, 10000, 10300) }}>Một chị trên Zalo bảo nạp để nhận việc</div>
                <div className="vm-msg bot" style={{ opacity: prog(t, 11000, 11300) }}>Đó là chiêu &quot;việc nhẹ lương cao&quot;. Đừng chuyển nhé!</div>
              </div>
            </>
          )}
          {finger(t, [
            { at: 600, x: 55, y: 66 }, { at: 1150, x: 55, y: 66, tap: true },
            { at: 2900, x: 50, y: 92 }, { at: 3300, x: 50, y: 92, tap: true },
            { at: 3900, x: 50, y: 92 }, { at: 4500, x: 50, y: 92, tap: true },
            { at: 7300, x: 50, y: 83 }, { at: 8600, x: 50, y: 83, tap: true },
            { at: 9000, x: 110, y: 110 },
          ])}
        </>
      );
    },
  },
  {
    dur: 12000,
    caption: (t) => (t < 2800 ? '2. Hôm qua chuyển thử 50.000đ cho số lạ…' : t < 5600 ? 'Hôm nay chuyển tiếp 200.000đ cho cùng số đó' : 'Tofu nhận ra: chuyển nhỏ rồi lớn dần là hành vi đáng ngờ'),
    render: (t) => (
      <>
        {t < 2800 ? (
          <>
            <Head title="Lịch sử giao dịch" />
            <div className="vm-body">
              <small className="text-[9.5px] text-ink-3 px-1">Hôm qua</small>
              <div className="vm-card flex items-center gap-2" style={{ boxShadow: t > 900 ? '0 0 0 2px var(--mm)' : undefined }}>
                <span className="vm-av bg-[#e0f2fe] text-[#0369a1]">LK</span>
                <span className="flex-1 min-w-0"><b className="block text-[10.5px]">Chuyển đến LE VAN KHOA</b><small className="text-[9.5px] text-ink-3">0785 ••• 640 · lần đầu</small></span>
                <b className="text-[11px]">-50.000đ</b>
              </div>
              <div className="vm-card flex items-center gap-2 opacity-60">
                <span className="vm-av bg-[#fde2e7] text-[#d6336c]">M</span>
                <span className="flex-1"><b className="block text-[10.5px]">Chuyển đến Mẹ</b></span>
                <b className="text-[11px]">-300.000đ</b>
              </div>
            </div>
          </>
        ) : t < 5600 ? (
          <Amount name="LE VAN KHOA" who="LK" value={Math.round(200_000 * prog(t, 3000, 4200) / 10_000) * 10_000} />
        ) : (
          <>
            <Confirm name="LE VAN KHOA" value={200_000} />
            <div className="vm-dim" style={{ opacity: prog(t, 5700, 6100) }}>
              <div className="vm-alert" style={{ transform: `scale(${0.85 + 0.15 * prog(t, 5700, 6200)})` }}>
                <div className="flex items-center gap-2"><MyTofu mood="alert" size={38} /><b className="text-[13px] text-left leading-tight">Phát hiện hành vi<br />đáng ngờ</b></div>
                <div className="vm-bars">
                  <div><span style={{ height: `${18 * prog(t, 6300, 6800)}px` }} /><small>Hôm qua<br /><b>50k</b></small></div>
                  <div><span className="hot" style={{ height: `${72 * prog(t, 6800, 7600)}px` }} /><small>Hôm nay<br /><b>200k</b></small></div>
                </div>
                <p className="text-[10.5px] text-ink-2 leading-snug" style={{ opacity: prog(t, 7700, 8100) }}>Cùng một số lạ, số tiền tăng gấp 4. Kẻ lừa hay &quot;mồi nhỏ&quot; trước rồi đòi lớn dần.</p>
                <span className="vm-btn teal mt-1.5" style={{ opacity: prog(t, 8300, 8600) }}>Chat với Tofu</span>
                <span className="vm-btn soft mt-1" style={{ opacity: prog(t, 8300, 8600) }}>Huỷ giao dịch</span>
              </div>
            </div>
          </>
        )}
        {finger(t, [
          { at: 3600, x: 50, y: 92 }, { at: 4800, x: 50, y: 92, tap: true },
          { at: 5000, x: 50, y: 92 }, { at: 5400, x: 50, y: 92, tap: true },
          { at: 5600, x: 110, y: 110 },
        ])}
      </>
    ),
  },
  {
    dur: 4000,
    caption: () => 'Dừng 30 giây, đúng lúc cần nhất',
    render: (t) => (
      <div className="vm-intro">
        <div style={{ transform: `scale(${0.7 + 0.3 * prog(t, 0, 500)})` }}><MyTofu mood="happy" size={100} /></div>
        <b className="text-[18px] text-center leading-tight" style={{ opacity: prog(t, 400, 900) }}>Người lạ + tiền + gấp<br /><span className="text-brand">= dừng 30 giây</span></b>
      </div>
    ),
  },
];

export function FeatureVideo({ onTry, onClose }: { onTry: () => void; onClose: () => void }) {
  const [i, setI] = useState(0);
  const [t, setT] = useState(0);
  const [paused, setPaused] = useState(false);
  const last = useRef(performance.now());
  const scene = SCENES[i]!;
  const ended = i === SCENES.length - 1 && t >= scene.dur;

  useEffect(() => {
    if (paused || ended) return;
    last.current = performance.now();
    let raf = 0;
    const tick = (now: number) => {
      const dt = now - last.current;
      last.current = now;
      setT((x) => x + dt);
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [paused, ended, i]);
  useEffect(() => {
    if (t >= scene.dur && i < SCENES.length - 1) { setI(i + 1); setT(0); }
  }, [t, scene.dur, i]);

  const jump = (k: number) => { setI(Math.max(0, Math.min(SCENES.length - 1, k))); setT(0); };
  const st = Math.min(t, scene.dur);

  return (
    <section className="view flow vid !p-0">
      <div className="vid-top">
        <div className="vid-bars">
          {SCENES.map((s, k) => <span key={k}><i style={{ width: `${k < i ? 100 : k > i ? 0 : (st / s.dur) * 100}%` }} /></span>)}
        </div>
        <div className="flex items-center gap-2 mt-2.5">
          <span className="vid-pill">Sắp ra mắt</span>
          <b className="flex-1 text-[14px] text-white/90">Tofu trong ví</b>
          <button className="vid-icon" aria-label="Đóng" onClick={onClose}><X size={20} /></button>
        </div>
      </div>

      <div className="vid-stage">
        {/* Tap the left or right third to go back or forward, like a story. */}
        <button className="vid-tap left" aria-label="Cảnh trước" onClick={() => jump(t > 800 ? i : i - 1)} />
        <button className="vid-tap right" aria-label="Cảnh sau" onClick={() => jump(i + 1)} />
        <div className="vid-phone"><div className="vid-screen momo">{scene.render(st)}</div></div>
      </div>

      <div className="vid-bottom">
        <p key={`${i}-${scene.caption(st)}`} className="vid-caption">{scene.caption(st)}</p>
        <div className="flex items-center gap-2.5">
          <button className="vid-icon" aria-label={ended ? 'Xem lại' : paused ? 'Phát' : 'Tạm dừng'} onClick={() => (ended ? jump(0) : setPaused(!paused))}>
            {ended ? <RotateCcw size={20} /> : paused ? <Play size={20} /> : <Pause size={20} />}
          </button>
          <button className="vid-cta" onClick={onTry}>Tự thử demo</button>
        </div>
      </div>
    </section>
  );
}
