import { CheckCircle2, ChevronLeft, MessageCircle, Search, Wallet } from 'lucide-react';
import { useEffect, useState } from 'react';
import { FeatureVideo } from '../components/FeatureVideo';
import { MyTofu } from '../components/Pet';
import { useApp, type TransferDemo } from '../store';

/**
 * Demo of a feature for later: Tofu built into the e-wallet's transfer flow, shown in a MoMo-style screen
 * (pick a contact, enter the amount, confirm). Confirming a transfer to a number the user has never paid, whose
 * account was opened days ago, brings up Tofu: wait 30 seconds, or talk it over in the Tofu chat.
 * Everything is made up on the device; no money moves and nothing is sent to the server.
 */
type Recipient = { id: string; name: string; phone: string; paidBefore: number; accountDays: number | null; color: string };

const pick = <T,>(xs: readonly T[]) => xs[Math.floor(Math.random() * xs.length)];
const digits = (n: number) => Array.from({ length: n }, () => Math.floor(Math.random() * 10)).join('');
/** A masked number the way wallets show it: prefix, dots, last three digits. */
const masked = (prefixes: readonly string[]) => `${pick(prefixes)} ••• ${digits(3)}`;

/** The stranger is made up on each visit: a name written like a bank account owner, a fresh number, a new account. */
function stranger(): Recipient {
  const name = [
    pick(['NGUYEN', 'TRAN', 'LE', 'PHAM', 'HOANG', 'VU', 'DANG', 'BUI', 'DO', 'NGO']),
    pick(['VAN', 'THI', 'MINH', 'THANH', 'NGOC', 'DUC', 'THU', 'HOANG']),
    pick(['HUNG', 'LINH', 'TUAN', 'HOA', 'NAM', 'TRANG', 'PHUONG', 'DUNG', 'QUAN', 'YEN', 'KHOA', 'VY']),
  ].join(' ');
  return { id: 'stranger', name, phone: masked(['0327', '0358', '0563', '0587', '0702', '0779', '0813', '0856', '0898', '0971']), paidBefore: 0, accountDays: 1 + Math.floor(Math.random() * 14), color: 'bg-[#fff1d6] text-[#b36b00]' };
}

const people = (): Recipient[] => [
  { id: 'mom', name: 'Mẹ', phone: '0903 ••• 123', paidBefore: 12, accountDays: null, color: 'bg-[#fde2e7] text-[#d6336c]' },
  { id: 'friend', name: 'Minh (cùng phòng)', phone: '0938 ••• 456', paidBefore: 4, accountDays: null, color: 'bg-[#dbeafe] text-[#1d6fd6]' },
  stranger(),
];
const AMOUNTS = [100_000, 200_000, 500_000, 1_000_000, 2_000_000];
const BALANCE = 5_230_000;
const WAIT = 30;
const vnd = (n: number) => n.toLocaleString('vi-VN') + 'đ';
const initials = (name: string) => name.replace(/\(.*\)/, '').trim().split(/\s+/).slice(-2).map((w) => w[0]).join('').toUpperCase();

/** Why Tofu steps in for this transfer; empty when it looks like an everyday payment. */
function risks(r: Recipient, amount: number): string[] {
  const out: string[] = [];
  if (r.paidBefore === 0) out.push('Số lạ: bạn chưa chuyển cho số này');
  if (r.accountDays != null && r.accountDays <= 30) out.push(`Tài khoản mới mở ${r.accountDays} ngày`);
  if (out.length && amount >= 1_000_000) out.push(`Số tiền lớn: ${vnd(amount)}`);
  return out;
}

type Stage = 'pick' | 'amount' | 'confirm' | 'done';

export function Transfer() {
  const { go, notify, setChatIntent, setTransferDemo } = useApp();
  // The demo opens on the "Sắp ra mắt" film; "Tự thử demo" goes on to the wallet screens.
  const [film, setFilm] = useState(true);
  const [stage, setStage] = useState<Stage>('pick');
  // Drawn once per visit, so the stranger keeps the same name and number through the flow.
  const [contacts] = useState(people);
  const [to, setTo] = useState<Recipient | null>(null);
  const [amount, setAmount] = useState(2_000_000);
  const [note, setNote] = useState('Chuyển tiền');
  const [query, setQuery] = useState('');
  const [warn, setWarn] = useState(false);
  const why = to ? risks(to, amount) : [];

  const back = () => {
    if (stage === 'amount') setStage('pick');
    else if (stage === 'confirm') setStage('amount');
    else go('home');
  };
  const confirm = () => (why.length ? setWarn(true) : setStage('done'));
  const chat = () => {
    if (!to) return;
    const t: TransferDemo = { name: to.name, amount, reasons: why };
    setTransferDemo(t);
    setChatIntent('transfer');
    go('check');
  };

  if (film) return <FeatureVideo onTry={() => setFilm(false)} onClose={() => go('home')} />;

  if (stage === 'done' && to) {
    return (
      <section className="view flow momo !p-0">
        <div className="flex-1 flex flex-col items-center justify-center text-center gap-2 px-6 pt-[calc(var(--safe-t)+24px)]">
          <CheckCircle2 size={76} className="text-[var(--mm)]" strokeWidth={1.8} />
          <b className="text-[20px] mt-1">Giao dịch thành công</b>
          <b className="text-[30px] tabular">{vnd(amount)}</b>
          <span className="text-[14.5px] text-ink-2">đến {to.name} · {to.phone}</span>
          <span className="tag bg-[var(--mm-soft)] text-[var(--mm)] mt-1">Mô phỏng · không có tiền thật</span>
        </div>
        <div className="momo-foot flex gap-2.5">
          <button className="momo-btn ghost" onClick={() => go('home')}>Về trang chủ</button>
          <button className="momo-btn" onClick={() => { setStage('pick'); setTo(null); }}>Chuyển thêm</button>
        </div>
      </section>
    );
  }

  const title = stage === 'confirm' ? 'Xác nhận giao dịch' : 'Chuyển tiền';
  const shown = contacts.filter((p) => !query.trim() || `${p.name} ${p.phone}`.toLowerCase().includes(query.trim().toLowerCase()));

  return (
    <>
      <section className="view flow momo !p-0">
        <div className="momo-h">
          <button className="w-10 h-10 grid place-items-center flex-none" aria-label="Quay lại" onClick={back}><ChevronLeft size={26} /></button>
          <b className="flex-1 text-[17px]">{title}</b>
          <span className="text-[11.5px] font-bold px-2 py-1 rounded-lg bg-white/20 mr-2">Demo</span>
        </div>

        <div className="flex-1 min-h-0 overflow-y-auto px-3.5 pt-3 pb-4 flex flex-col gap-3">
          {stage === 'pick' && (
            <>
              <label className="momo-card !py-2.5 flex items-center gap-2.5">
                <Search size={18} className="text-ink-3 flex-none" />
                <input className="flex-1 min-w-0 bg-transparent outline-none text-[15px]" placeholder="Nhập tên hoặc số điện thoại" value={query} onChange={(e) => setQuery(e.target.value)} />
              </label>
              <div className="flex items-center gap-2 px-1 text-[13px] text-ink-2">
                <MyTofu mood="calm" size={26} />
                <span>Tofu đang bảo vệ giao dịch của bạn</span>
              </div>
              <div className="momo-card !p-0 overflow-hidden">
                <b className="block text-[14px] px-3.5 pt-3 pb-1">Gần đây</b>
                {shown.map((p) => (
                  <button key={p.id} className="w-full flex items-center gap-3 px-3.5 py-3 text-left border-t border-[#f0f0f3] first-of-type:border-t-0 active:bg-[var(--mm-soft)]" onClick={() => { setTo(p); setStage('amount'); }}>
                    <span className={`w-11 h-11 rounded-full grid place-items-center font-bold text-[15px] flex-none ${p.color}`}>{initials(p.name)}</span>
                    <span className="flex-1 min-w-0">
                      <b className="block text-[15px] font-semibold truncate">{p.name}</b>
                      <small className="text-[13px] text-ink-3">{p.phone}</small>
                    </span>
                  </button>
                ))}
                {shown.length === 0 && <p className="px-3.5 py-4 text-[14px] text-ink-3">Không tìm thấy</p>}
              </div>
            </>
          )}

          {stage === 'amount' && to && (
            <>
              <div className="momo-card flex items-center gap-3">
                <span className={`w-11 h-11 rounded-full grid place-items-center font-bold text-[15px] flex-none ${to.color}`}>{initials(to.name)}</span>
                <span className="flex-1 min-w-0"><b className="block text-[15px] font-semibold truncate">{to.name}</b><small className="text-[13px] text-ink-3">{to.phone}</small></span>
                <button className="text-[14px] font-semibold text-[var(--mm)]" onClick={() => setStage('pick')}>Đổi</button>
              </div>
              <div className="momo-card">
                <small className="block text-[13px] text-ink-3 mb-1">Số tiền</small>
                <div className="flex items-baseline gap-1 border-b-2 border-[var(--mm)] pb-1">
                  <input
                    className="flex-1 min-w-0 text-[30px] font-bold bg-transparent outline-none tabular"
                    inputMode="numeric"
                    aria-label="Số tiền"
                    value={amount ? amount.toLocaleString('vi-VN') : ''}
                    onChange={(e) => setAmount(Math.min(50_000_000, Number(e.target.value.replace(/\D/g, '')) || 0))}
                  />
                  <span className="text-[22px] font-bold text-ink-3">đ</span>
                </div>
                <div className="flex gap-2 mt-3 overflow-x-auto no-scrollbar">
                  {AMOUNTS.map((a) => <button key={a} className={`momo-chip ${a === amount ? 'on' : ''}`} onClick={() => setAmount(a)}>{a.toLocaleString('vi-VN')}</button>)}
                </div>
                <small className="block text-[12.5px] text-ink-3 mt-3">Số dư ví: {vnd(BALANCE)}</small>
              </div>
              <label className="momo-card block">
                <small className="block text-[13px] text-ink-3 mb-1">Lời nhắn</small>
                <input className="w-full bg-transparent outline-none text-[15px]" maxLength={100} value={note} onChange={(e) => setNote(e.target.value)} />
              </label>
            </>
          )}

          {stage === 'confirm' && to && (
            <>
              <div className="momo-card flex flex-col gap-2.5 text-[14.5px]">
                <Row k="Chuyển đến" v={to.name} />
                <Row k="Số điện thoại" v={to.phone} />
                <Row k="Lời nhắn" v={note || '—'} />
              </div>
              <div className="momo-card flex flex-col gap-2.5 text-[14.5px]">
                <Row k="Số tiền" v={vnd(amount)} />
                <Row k="Phí giao dịch" v="Miễn phí" />
                <div className="border-t border-[#f0f0f3] pt-2.5 flex justify-between items-baseline"><span className="text-ink-2">Tổng tiền</span><b className="text-[20px] text-[var(--mm)] tabular">{vnd(amount)}</b></div>
              </div>
              <div className="momo-card flex items-center gap-3">
                <span className="w-10 h-10 rounded-xl bg-[var(--mm-soft)] text-[var(--mm)] grid place-items-center flex-none"><Wallet size={20} /></span>
                <span className="flex-1"><b className="block text-[15px] font-semibold">Ví của bạn</b><small className="text-[13px] text-ink-3">Số dư {vnd(BALANCE)}</small></span>
                <span className="w-5 h-5 rounded-full bg-[var(--mm)] shadow-[inset_0_0_0_5px_#fff,0_0_0_2px_var(--mm)] flex-none" />
              </div>
            </>
          )}
        </div>

        {stage === 'amount' && (
          <div className="momo-foot">
            <button className="momo-btn" disabled={!amount || amount > BALANCE} onClick={() => setStage('confirm')}>{amount > BALANCE ? 'Số dư không đủ' : 'Tiếp tục'}</button>
          </div>
        )}
        {stage === 'confirm' && (
          <div className="momo-foot">
            <button className="momo-btn" onClick={confirm}>Xác nhận</button>
          </div>
        )}
      </section>

      {warn && to && (
        <Warning
          to={to}
          amount={amount}
          reasons={why}
          onChat={chat}
          onCancel={() => { setWarn(false); setStage('pick'); setTo(null); notify('Đã huỷ. Tofu tự hào về bạn!'); }}
          onSendAnyway={() => { setWarn(false); setStage('done'); }}
        />
      )}
    </>
  );
}

function Row({ k, v }: { k: string; v: string }) {
  return <div className="flex justify-between gap-3"><span className="text-ink-2 flex-none">{k}</span><b className="font-semibold text-right min-w-0 truncate">{v}</b></div>;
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
