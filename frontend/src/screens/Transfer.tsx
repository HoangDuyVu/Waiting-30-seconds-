import { ArrowLeft, CheckCircle2, MessageCircle } from 'lucide-react';
import { useEffect, useState } from 'react';
import { MyTofu } from '../components/Pet';
import { useApp, type TransferDemo } from '../store';

/**
 * Demo of a feature for later: Tofu inside the wallet's transfer screen. Sending to a number the user has never paid,
 * whose account was opened only days ago, makes Tofu step in: wait 30 seconds, or talk it over in the Tofu chat.
 * Everything here is made up on the device; no money moves and nothing is sent to the server.
 */
type Recipient = { id: string; name: string; phone: string; note: string; paidBefore: number; accountDays: number | null; color: string };

const PEOPLE: Recipient[] = [
  { id: 'mom', name: 'Mẹ', phone: '0903 ••• 123', note: 'Đã chuyển 12 lần', paidBefore: 12, accountDays: null, color: 'bg-[#fde2e7] text-[#d6336c]' },
  { id: 'friend', name: 'Minh (cùng phòng)', phone: '0938 ••• 456', note: 'Đã chuyển 4 lần', paidBefore: 4, accountDays: null, color: 'bg-[#dbeafe] text-[#1d6fd6]' },
  { id: 'stranger', name: 'NGUYEN VAN HUNG', phone: '0587 ••• 902', note: 'Chưa chuyển lần nào', paidBefore: 0, accountDays: 3, color: 'bg-[#fff1d6] text-[#b36b00]' },
];
const AMOUNTS = [200_000, 500_000, 2_000_000];
const WAIT = 30;
const initials = (name: string) => name.replace(/\(.*\)/, '').trim().split(/\s+/).slice(-2).map((w) => w[0]).join('').toUpperCase();
const vnd = (n: number) => n.toLocaleString('vi-VN') + 'đ';

/** Why Tofu steps in for this transfer; empty when it looks like an everyday payment. */
function risks(r: Recipient, amount: number): string[] {
  const out: string[] = [];
  if (r.paidBefore === 0) out.push('Số lạ: bạn chưa chuyển cho số này');
  if (r.accountDays != null && r.accountDays <= 30) out.push(`Tài khoản mới mở ${r.accountDays} ngày`);
  if (out.length && amount >= 1_000_000) out.push(`Số tiền lớn: ${vnd(amount)}`);
  return out;
}

export function Transfer() {
  const { go, notify, setChatIntent, setTransferDemo } = useApp();
  const [to, setTo] = useState<Recipient>(PEOPLE[2]!);
  const [amount, setAmount] = useState(2_000_000);
  const [stage, setStage] = useState<'form' | 'warn' | 'done'>('form');
  const why = risks(to, amount);

  const send = () => {
    if (!amount) { notify('Nhập số tiền'); return; }
    setStage(why.length ? 'warn' : 'done');
  };
  const chat = () => {
    const t: TransferDemo = { name: to.name, amount, reasons: why };
    setTransferDemo(t);
    setChatIntent('transfer');
    go('check');
  };

  if (stage === 'done') {
    return (
      <section className="view flow !pb-0">
        <div className="flex-1 flex flex-col items-center justify-center text-center gap-3 px-4">
          <CheckCircle2 size={72} className="text-done" strokeWidth={1.8} />
          <b className="text-[22px]">Đã chuyển {vnd(amount)}</b>
          <span className="text-ink-2 text-[15px]">đến {to.name}</span>
          <span className="tag tag-g">Mô phỏng · không có tiền thật</span>
        </div>
        <div className="actions">
          <button className="btn btn-primary" onClick={() => { setStage('form'); }}>Thử lại</button>
          <button className="btn btn-soft" onClick={() => go('home')}>Về trang chủ</button>
        </div>
      </section>
    );
  }

  return (
    <>
    <section className="view flow !pb-0">
      <div className="navbar">
        <button className="iconbtn" aria-label="Quay lại" onClick={() => go('home')}><ArrowLeft size={20} /></button>
        <h2>Chuyển tiền</h2>
        <span className="tag bg-brand-soft text-brand-ink">Demo · sắp có</span>
      </div>

      <div className="flex items-center gap-2.5 mb-4 bg-brand-soft rounded-2xl px-3 py-2.5">
        <MyTofu mood="calm" size={36} />
        <p className="text-[13.5px] text-brand-ink font-medium leading-snug">Tofu gắn vào màn hình chuyển tiền của ví, cảnh báo trước khi bạn bấm chuyển.</p>
      </div>

      <h3 className="text-[13px] font-bold text-ink-3 uppercase tracking-wide mx-1 mb-1.5">Chuyển đến</h3>
      <div className="list mb-4">
        {PEOPLE.map((p) => (
          <button key={p.id} className={`li w-full text-left ${to.id === p.id ? 'bg-brand-soft/60' : ''}`} onClick={() => setTo(p)}>
            <span className={`w-10 h-10 rounded-full grid place-items-center font-bold text-[15px] flex-none ${p.color}`}>{initials(p.name)}</span>
            <span className="flex-1 min-w-0">
              <h4 className="!mb-0 truncate">{p.name}</h4>
              <small className="text-[12.5px] text-ink-3">{p.phone} · {p.note}{p.accountDays != null ? ` · TK mở ${p.accountDays} ngày` : ''}</small>
            </span>
            <span className={`w-5 h-5 rounded-full flex-none ${to.id === p.id ? 'bg-brand shadow-[inset_0_0_0_5px_#fff,0_0_0_2px_var(--color-brand)]' : 'shadow-[inset_0_0_0_2px_var(--color-line)]'}`} />
          </button>
        ))}
      </div>

      <h3 className="text-[13px] font-bold text-ink-3 uppercase tracking-wide mx-1 mb-1.5">Số tiền</h3>
      <div className="card !py-3">
        <div className="flex items-baseline gap-1">
          <input
            className="flex-1 min-w-0 text-[28px] font-bold bg-transparent outline-none tabular"
            inputMode="numeric"
            aria-label="Số tiền"
            value={amount ? amount.toLocaleString('vi-VN') : ''}
            onChange={(e) => setAmount(Math.min(50_000_000, Number(e.target.value.replace(/\D/g, '')) || 0))}
          />
          <span className="text-[20px] font-bold text-ink-3">đ</span>
        </div>
        <div className="flex gap-2 mt-2">
          {AMOUNTS.map((a) => <button key={a} className={`qr !h-9 !px-3 !text-[13.5px] ${a === amount ? '!bg-brand-soft' : ''}`} onClick={() => setAmount(a)}>{vnd(a)}</button>)}
        </div>
      </div>

      <div className="actions">
        <button className="btn btn-primary" onClick={send}>Chuyển {amount ? vnd(amount) : ''}</button>
      </div>

    </section>
      {stage === 'warn' && <Warning to={to} amount={amount} reasons={why} onChat={chat} onCancel={() => { setStage('form'); notify('Đã huỷ. Tofu tự hào về bạn!'); }} onSendAnyway={() => setStage('done')} />}
    </>
  );
}

/** Tofu steps in: the reasons, a 30-second countdown, and the ways out. "Vẫn chuyển" opens only when time is up. */
function Warning({ to, amount, reasons, onChat, onCancel, onSendAnyway }: {
  to: Recipient; amount: number; reasons: string[]; onChat: () => void; onCancel: () => void; onSendAnyway: () => void;
}) {
  const [left, setLeft] = useState(WAIT);
  useEffect(() => {
    const t = setInterval(() => setLeft((s) => { if (s <= 1) clearInterval(t); return Math.max(0, s - 1); }), 1000);
    return () => clearInterval(t);
  }, []);
  const R = 30;
  const C = 2 * Math.PI * R;
  return (
    <div className="absolute inset-0 z-30 bg-black/45 fade-in">
      <div className="sheet !max-h-[92%] text-center" role="alertdialog" aria-label="Tofu cảnh báo">
        <div className="w-10 h-1 rounded-full bg-line mx-auto mb-2" />
        <div className="relative w-[120px] h-[120px] mx-auto mb-1">
          <svg viewBox="0 0 72 72" className="absolute inset-0 -rotate-90" aria-hidden="true">
            <circle cx="36" cy="36" r={R} fill="none" stroke="var(--color-line)" strokeWidth="4" />
            <circle cx="36" cy="36" r={R} fill="none" stroke="var(--color-danger)" strokeWidth="4" strokeLinecap="round" strokeDasharray={C} strokeDashoffset={C * (1 - left / WAIT)} style={{ transition: 'stroke-dashoffset 1s linear' }} />
          </svg>
          <span className="absolute inset-0 grid place-items-center"><MyTofu mood="alert" size={78} /></span>
        </div>
        <b className="block text-[22px] leading-tight">Khoan! Dừng 30 giây</b>
        <p className="text-[14.5px] text-ink-2 mt-1 mb-3">Bạn sắp chuyển <b className="text-ink">{vnd(amount)}</b> cho <b className="text-ink">{to.name}</b></p>
        <ul className="flex flex-col gap-2 text-left mb-4">
          {reasons.map((r) => (
            <li key={r} className="flex items-center gap-2.5 bg-surface rounded-xl px-3 py-2.5 text-[14px] font-semibold shadow-[inset_0_0_0_1.5px_var(--color-line)]">
              <span className="w-2 h-2 rounded-full bg-danger flex-none" />{r}
            </li>
          ))}
        </ul>
        <div className="flex flex-col gap-2">
          <button className="btn btn-primary" onClick={onChat}><MessageCircle size={20} />Chat với Tofu</button>
          <button className="btn btn-soft" onClick={onCancel}>Huỷ giao dịch</button>
          <button className="h-11 text-[14px] font-semibold text-ink-3 disabled:opacity-60" disabled={left > 0} onClick={onSendAnyway}>
            {left > 0 ? `Vẫn chuyển (sau ${left}s)` : 'Vẫn chuyển'}
          </button>
        </div>
      </div>
    </div>
  );
}
