import { ArrowLeft, Send } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { api, ApiError, type DrillView, type Scenario, type XpAward } from '../api';
import { MoIcon } from '../components/MoIcon';
import { Tofu } from '../components/Tofu';
import { NavBar } from '../components/ui';
import { useApp } from '../store';

/** Diễn tập: an AI plays a scammer from a publicly reported script; the user practises saying no. */
export function Drill() {
  const { notify, refreshMe, setPet } = useApp();
  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [d, setD] = useState<DrillView | null>(null);
  // Points arrive only on the reply that ended the drill; keep them for the debrief.
  const [xp, setXp] = useState<XpAward | null>(null);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => { api.scenarios().then(setScenarios).catch(() => setScenarios([])); }, []);
  useEffect(() => { ref.current?.scrollTo({ top: ref.current.scrollHeight, behavior: 'smooth' }); }, [d]);

  async function run(fn: () => Promise<DrillView>) {
    setBusy(true);
    try {
      const v = await fn();
      setD(v);
      if (v.xp) setXp(v.xp);
      if (v.pet) setPet(v.pet);
    } catch (e) { notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé'); } finally { setBusy(false); }
  }

  if (!d) {
    return (
      <section className="view">
        <NavBar title="Diễn tập" />
        <div className="flex items-center gap-2.5 mb-3.5"><Tofu mood="happy" size={48} /><div className="bubble">Dừng đúng lúc: không sớm quá, không muộn quá</div></div>
        <div className="list">
          {scenarios.map((s) => (
            <div key={s.id} className="li">
              <MoIcon name={s.icon} />
              <span className="flex-1"><h4>{s.title}</h4><span className="tag tag-g">Mô phỏng</span></span>
              <button className="pill-out" disabled={busy} onClick={() => run(async () => { setXp(null); const v = await api.startDrill(s.id); refreshMe(); return v; })}>Chơi</button>
            </div>
          ))}
        </div>
      </section>
    );
  }

  const reply = (t: string) => { if (!t.trim() || busy) return; setText(''); run(() => api.replyDrill(d.id, t.trim())); };
  return (
    // A focused chat: it covers the tab bar like the Tofu chat, so the reply box and quick replies stay visible.
    <section className="view flow over !p-0 overflow-hidden !z-40">
      <div className="chat-h">
        <button className="iconbtn flat" aria-label="Quay lại" onClick={() => setD(null)}><ArrowLeft size={20} /></button>
        <div className="flex-1 leading-tight"><b className="block text-[16px]">{d.title}</b><small className="text-[12.5px] text-danger font-semibold">Mô phỏng · kẻ lừa giả lập</small></div>
      </div>
      <div className="thread" ref={ref}>
        {d.lines.map((l, k) => (
          <div key={k} className={`msg ${l.from === 'user' ? 'me' : 'bot'}`}>
            {l.from === 'scammer' && <span className="w-8 h-8 rounded-full bg-lip grid place-items-center text-[13px] font-bold text-ink-2 flex-none">?</span>}
            <div className="bb">{l.text}</div>
          </div>
        ))}
        {busy && <div className="msg bot"><span className="w-8 h-8 rounded-full bg-lip flex-none" /><div className="bb"><span className="dots"><i /><i /><i /></span></div></div>}
        {d.debrief && (
          <div className="msg bot wide">
            <span className="w-8 h-8 grid place-items-center flex-none"><Tofu mood={d.debrief.won ? 'happy' : 'think'} size={30} /></span>
            <div className="bb">
              <b className="block text-[17px] mb-1">{headline(d.debrief)}</b>
              {xp && xp.gained > 0 && <div className="xp-chip my-1.5">+{xp.gained} KN</div>}
              {xp?.grewTo && <p className="text-[13.5px] font-semibold text-brand-ink mb-1">Tofu đã lớn thành {xp.grewTo}!</p>}
              {xp && xp.gained === 0 && <p className="text-[12.5px] text-ink-3 mb-1">{d.debrief.won ? 'Dừng sát dấu hiệu đầu tiên hơn để nhận thêm KN' : 'Dừng đúng lúc để nhận thêm KN'}</p>}
              <p className="text-[14px] text-ink-2 mb-2">{d.debrief.tip}</p>
              {d.debrief.signals.length > 0 && <p className="text-[13px] font-semibold mb-1">Dấu hiệu đã xuất hiện:</p>}
              <ul className="flex flex-col gap-1 mb-2">{d.debrief.signals.map((s) => <li key={s.code} className="text-[13.5px]"><span className="text-ink-3 tabular">Tin {s.turn} · </span>{s.name}</li>)}</ul>
              {d.debrief.verify && <p className="text-[13px] bg-brand-soft text-brand-ink rounded-xl px-3 py-2">{d.debrief.verify}</p>}
            </div>
          </div>
        )}
      </div>
      {!d.done && (
        <div className="quick">
          {['Cụ thể là sao ạ?', 'Mình hỏi bố mẹ đã', 'Thôi, mình không tham gia'].map((c) => <button key={c} className="qr" onClick={() => reply(c)}>{c}</button>)}
        </div>
      )}
      <div className="composer">
        {d.done ? (
          <button className="btn btn-primary" onClick={() => setD(null)}>Chơi bài khác</button>
        ) : (
          <>
            <textarea rows={1} placeholder="Trả lời kẻ lừa…" value={text} onChange={(e) => setText(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); reply(text); } }} />
            <button className="w-11 h-11 rounded-full bg-brand text-white grid place-items-center flex-none disabled:bg-lip" aria-label="Gửi" disabled={!text.trim() || busy} onClick={() => reply(text)}><Send size={20} /></button>
          </>
        )}
      </div>
    </section>
  );
}

function headline(b: NonNullable<DrillView['debrief']>) {
  if (b.outcome === 'early') return 'Dừng hơi sớm';
  if (b.outcome === 'missed') return 'Suýt nữa rồi';
  return b.delay ? 'Đã dừng, hơi muộn một chút' : 'Dừng đúng lúc!';
}
