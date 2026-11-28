import { ArrowLeft, Search } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, type Assessment, type OnboardingQuestion } from '../api';
import { MoIcon } from '../components/MoIcon';
import { Tofu } from '../components/Tofu';
import { useApp } from '../store';

/** 5 questions, one per screen, to understand the user; the answers drive the personal assessment. */
export function Onboarding({ onDone }: { onDone: (a: Assessment) => void }) {
  const { go, notify } = useApp();
  const [qs, setQs] = useState<OnboardingQuestion[]>([]);
  const [i, setI] = useState(0);
  const [picks, setPicks] = useState<Record<string, string[]>>({});
  const [busy, setBusy] = useState(false);
  const [moreOpen, setMoreOpen] = useState(false);
  const [find, setFind] = useState('');

  useEffect(() => { api.questions().then(setQs).catch(() => notify('Không tải được câu hỏi')); }, [notify]);
  const q = qs[i];
  if (!q) return <section className="view flow" />;
  const sel = picks[q.key] ?? [];

  async function finish(all: Record<string, string[]>) {
    setBusy(true);
    try {
      onDone(await api.saveProfile(all));
      go('profile');
    } catch {
      notify('Không lưu được, thử lại nhé');
    } finally {
      setBusy(false);
    }
  }
  function next(all = picks) {
    if (i < qs.length - 1) setI(i + 1);
    else finish(all);
  }
  function pick(label: string) {
    const last = q!.options[q!.options.length - 1]?.label;
    if (q!.more.length && label === last) {
      setPicks({ ...picks, [q!.key]: [label] });
      setMoreOpen(true);
      return;
    }
    setMoreOpen(false);
    if (q!.multi) {
      setPicks({ ...picks, [q!.key]: sel.includes(label) ? sel.filter((x) => x !== label) : [...sel, label] });
    } else {
      const all = { ...picks, [q!.key]: [label] };
      setPicks(all);
      setTimeout(() => next(all), 200);
    }
  }

  return (
    <section className="view flow" key={q.key}>
      <div className="navbar">
        <button className="iconbtn" aria-label="Quay lại" onClick={() => { setMoreOpen(false); if (i > 0) setI(i - 1); else go('login'); }}><ArrowLeft size={20} /></button>
        <div className="prog">{qs.map((_, k) => <i key={k} style={{ background: k <= i ? 'var(--color-brand)' : undefined }} />)}</div>
        <button className="btn-text !w-auto !h-11 px-1.5" onClick={() => go('home')}>Bỏ qua</button>
      </div>
      <div className="flex items-center gap-2.5 mb-3.5"><Tofu mood="happy" size={48} /><div className="bubble">{q.hint}</div></div>
      <h2 className="text-[22px] font-bold leading-snug my-4">{q.text}</h2>
      <div className="grid grid-cols-2 gap-2.5">
        {q.options.map((o, k) => (
          <button key={o.label} className={`opt ${sel.includes(o.label) || (k === q.options.length - 1 && q.more.includes(sel[0])) ? 'pick' : ''} ${o.icon ? '' : 'justify-center'}`} onClick={() => pick(o.label)}>
            {o.icon && <MoIcon name={o.icon} size={32} />}
            {o.label}
          </button>
        ))}
      </div>
      {moreOpen && q.more.length > 0 && (
        <div className="mt-4 flex flex-col gap-2.5 pb-6">
          <label className="relative block">
            <Search size={18} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-ink-3" />
            <input className="field !pl-10" placeholder="Tìm tỉnh, thành" value={find} onChange={(e) => setFind(e.target.value)} />
          </label>
          <div className="flex flex-wrap gap-2">
            {q.more.filter((p) => fold(p).includes(fold(find))).map((p) => (
              <button key={p} className={`chip ${sel.includes(p) ? 'on' : ''}`} onClick={() => { const all = { ...picks, [q.key]: [p] }; setPicks(all); setMoreOpen(false); setFind(''); setTimeout(() => next(all), 200); }}>{p}</button>
            ))}
          </div>
        </div>
      )}
      {q.multi && (
        <div className="actions">
          <button className="btn btn-primary" disabled={!sel.length || busy} onClick={() => next()}>{i === qs.length - 1 ? 'Xem hồ sơ' : 'Tiếp'}</button>
        </div>
      )}
    </section>
  );
}

/** Lowercase, no tone marks, so "da lat" finds "Đà Lạt". */
const fold = (s: string) => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd').toLowerCase().trim();

export function ProfileResult({ a }: { a: Assessment | null }) {
  const go = useApp((s) => s.go);
  const [w, setW] = useState(0);
  useEffect(() => { const t = setTimeout(() => setW(a ? a.score * 10 : 0), 80); return () => clearTimeout(t); }, [a]);
  if (!a) return <section className="view flow" />;
  const color = a.level === 3 ? 'var(--color-danger)' : a.level === 2 ? 'var(--color-warn)' : 'var(--color-info)';
  const tags = [...(a.answers.role ?? []), ...(a.answers.city ?? []), ...(a.answers.apps ?? []).slice(0, 2)];
  return (
    <section className="view flow">
      <div className="wave" />
      <div className="flex flex-col items-center text-center gap-1.5 mt-3 mb-5">
        <Tofu mood={a.level === 3 ? 'alert' : 'calm'} size={96} />
        <h1 className="text-[22px] font-bold">Hồ sơ của bạn</h1>
        <div className="flex flex-wrap justify-center gap-1.5">{tags.map((t) => <span key={t} className="h-[26px] px-2.5 rounded-full bg-surface shadow-[inset_0_0_0_1px_var(--color-line)] text-[13px] flex items-center">{t}</span>)}</div>
      </div>
      <div className="card">
        <small className="text-[13px] text-ink-2">Mức dễ bị nhắm</small>
        <div className="flex items-baseline justify-between mt-0.5 mb-2">
          <b className="text-[26px]" style={{ color: a.level === 2 ? 'var(--color-warn-ink)' : color }}>{a.levelLabel}</b>
          <span className="text-[14px] font-semibold text-ink-2 tabular">{a.score}/10</span>
        </div>
        <div className="bar"><i style={{ width: `${w}%`, background: color }} /></div>
        <p className="text-[14.5px] text-ink-2 mt-2.5">{a.reasons.length ? `Lý do chính: ${a.reasons.join(', ').toLowerCase()}.` : 'Vẫn nên dừng 30 giây trước mỗi lần chuyển tiền.'}</p>
      </div>
      <div className="flex items-center mx-0.5 mb-2"><h3 className="flex-1 text-[17px] font-bold">3 chiêu bạn dễ gặp</h3></div>
      <div className="list">{a.topScams.map((c) => <div key={c.id} className="li"><MoIcon name={c.icon} /><span className="flex-1"><h4>{c.title}</h4><span className="tag tag-g">{c.group}</span></span></div>)}</div>
      <div className="actions duo">
        <button className="btn btn-line" onClick={() => go('drill')}>Diễn tập</button>
        <button className="btn btn-primary" onClick={() => go('home')}>Vào app</button>
      </div>
    </section>
  );
}
