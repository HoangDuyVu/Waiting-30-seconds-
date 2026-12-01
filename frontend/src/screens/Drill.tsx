import { ArrowLeft, Lock, PhoneIncoming, RotateCcw } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { api, ApiError, type DrillView, type Scenario, type XpAward } from '../api';
import { Chips, Composer, reserve, shrink, typeMs, Typewriter } from '../components/Chat';
import { MoIcon } from '../components/MoIcon';
import { MyTofu } from '../components/Pet';
import { Tofu } from '../components/Tofu';
import { NavBar } from '../components/ui';
import { unlockAudio } from '../speech';
import { useApp } from '../store';
import { Call } from './Call';

const QUICK = ['Cụ thể là sao ạ?', 'Mình hỏi bố mẹ đã', 'Thôi, mình không tham gia'];
const DEFAULT_MAX_CHARS = 1000;

/** Diễn tập: an AI plays a scammer from a publicly reported script; the user practises saying no. */
export function Drill() {
  const { notify, refreshMe, setPet, me } = useApp();
  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [d, setD] = useState<DrillView | null>(null);
  // Points arrive only on the reply that ended the drill; keep them for the debrief.
  const [xp, setXp] = useState<XpAward | null>(null);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  /** The user's reply, shown at once while the scammer "types" (the server returns it with the next line). */
  const [sent, setSent] = useState<string | null>(null);
  const ref = useRef<HTMLDivElement>(null);
  const taRef = useRef<HTMLTextAreaElement>(null);
  /** When each line may start to type (by index), booked once so earlier lines do not type again. */
  const slots = useRef<number[]>([]);
  // A phone-call drill in progress; the key restarts it for "Gọi lại".
  const [call, setCall] = useState<Scenario | null>(null);
  const [callKey, setCallKey] = useState(0);
  const maxChars = me?.limits?.maxChars ?? DEFAULT_MAX_CHARS;

  useEffect(() => { api.scenarios().then(setScenarios).catch(() => setScenarios([])); }, []);
  useEffect(() => { ref.current?.scrollTo({ top: ref.current.scrollHeight, behavior: 'smooth' }); }, [d, busy, sent]);

  async function run(fn: () => Promise<DrillView>) {
    setBusy(true);
    try {
      const v = await fn();
      // Book the new scammer lines one after another, each typed out like Tofu's replies.
      v.lines.forEach((l, k) => {
        if (slots.current[k] === undefined) slots.current[k] = l.from === 'scammer' ? Date.now() + reserve(typeMs(l.text) + 150) : 0;
      });
      setD(v);
      if (v.xp) setXp(v.xp);
      if (v.pet) setPet(v.pet);
    } catch (e) { notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé'); } finally { setBusy(false); setSent(null); }
  }

  const play = (id: string) => run(async () => { setXp(null); slots.current = []; const v = await api.startDrill(id); refreshMe(); return v; });

  if (call) return <Call key={callKey} scenario={call} onExit={() => setCall(null)} onAgain={() => { unlockAudio(); setCallKey((k) => k + 1); }} />;

  if (!d) {
    const calls = scenarios.filter((s) => s.channel === 'call');
    const chats = scenarios.filter((s) => s.channel !== 'call');
    return (
      <section className="view">
        <NavBar title="Diễn tập" />
        <div className="flex items-center gap-2.5 mb-3.5"><Tofu mood="happy" size={48} /><div className="bubble">Dừng đúng lúc: không sớm quá, không muộn quá</div></div>
        {calls.length > 0 && (
          <>
            <h3 className="drill-h">Cuộc gọi lạ</h3>
            <p className="drill-sub">Điện thoại sẽ đổ chuông. Bắt máy, nghe và trả lời bằng giọng nói như ngoài đời; nhớ bật loa và cho phép micro.</p>
            <div className="list mb-4">
              {calls.map((s) => (
                <div key={s.id} className="li">
                  <MoIcon name={s.icon} />
                  <span className="flex-1"><h4>{s.title}</h4><span className="tags"><span className="tag tag-call"><PhoneIncoming size={12} strokeWidth={2.6} className="mr-1" />Gọi thoại</span><span className="tag tag-g">Mô phỏng</span></span></span>
                  {/* The tap unlocks sound, so the ringtone and the caller's voice can play. */}
                  <button className="pill-out" onClick={() => { unlockAudio(); setCall(s); }}>Nghe máy</button>
                </div>
              ))}
            </div>
          </>
        )}
        {chats.length > 0 && <h3 className="drill-h">Tin nhắn lạ</h3>}
        <div className="list">
          {chats.map((s) => (
            <div key={s.id} className="li">
              <MoIcon name={s.icon} />
              <span className="flex-1"><h4>{s.title}</h4><span className="tag tag-g">Mô phỏng</span></span>
              <button className="pill-out" disabled={busy} onClick={() => play(s.id)}>Chơi</button>
            </div>
          ))}
        </div>
      </section>
    );
  }

  const reply = (t: string) => {
    if (!t.trim() || busy || d.done) return;
    setText('');
    shrink(taRef.current);
    setSent(t.trim());
    run(() => api.replyDrill(d.id, t.trim()));
  };
  const onChip = (c: string) => {
    if (c === 'Chơi lại') play(d.scenarioId);
    else if (c === 'Bài khác') setD(null);
    else reply(c);
  };

  return (
    // A focused chat: it covers the tab bar like the Tofu chat, so the reply box and quick replies stay visible.
    <section className="view flow over !p-0 overflow-hidden !z-40">
      <div className="chat-h">
        <button className="iconbtn flat" aria-label="Quay lại" onClick={() => setD(null)}><ArrowLeft size={20} /></button>
        <span className="w-10 h-10 rounded-full bg-lip grid place-items-center text-[16px] font-bold text-ink-2 flex-none">?</span>
        <div className="flex-1 min-w-0 leading-tight">
          <b className="block text-[16px] truncate">{d.title}</b>
          <small className="text-[12.5px] text-ink-2 flex items-center gap-1.5"><span className={`w-[7px] h-[7px] rounded-full ${d.done ? 'bg-ink-3' : 'bg-danger'}`} />{d.done ? 'Đã kết thúc' : 'Kẻ lừa giả lập'}</small>
        </div>
        <button className="iconbtn flat" aria-label="Chơi lại" disabled={busy} onClick={() => play(d.scenarioId)}><RotateCcw size={20} /></button>
      </div>

      <div className="thread" ref={ref}>
        <div className="self-center flex gap-1.5 items-center text-[12.5px] text-ink-3 px-2.5"><Lock size={13} />Mô phỏng · không phải người thật</div>
        <div className="msg bot">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="calm" size={30} /></span>
          <div className="bb">Trả lời như thật. Thấy dấu hiệu lừa thì dừng nhé!</div>
        </div>
        {d.lines.map((l, k) => (
          l.from === 'user' ? (
            <div key={k} className="msg me"><div className="bb">{l.text}</div></div>
          ) : (
            <Later key={`${d.id}-${k}`} at={slots.current[k] ?? 0} className="msg bot">
              {(delay) => (
                <>
                  <span className="w-8 h-8 rounded-full bg-lip grid place-items-center text-[13px] font-bold text-ink-2 flex-none">?</span>
                  <div className="bb"><Typewriter text={l.text} delay={delay} instant={!slots.current[k]} /></div>
                </>
              )}
            </Later>
          )
        ))}
        {sent && <div className="msg me"><div className="bb">{sent}</div></div>}
        {busy && (
          <div className="msg bot">
            <span className="w-8 h-8 rounded-full bg-lip grid place-items-center text-[13px] font-bold text-ink-2 flex-none">?</span>
            <div className="bb"><span className="dots"><i /><i /><i /></span><span className="ml-2 text-ink-2 text-[13.5px]">Đang nhập</span></div>
          </div>
        )}
        {d.debrief && ((b) => (
          <Later key={`${d.id}-debrief`} at={(slots.current[d.lines.length - 1] ?? 0) + typeMs(d.lines[d.lines.length - 1]?.text ?? '')} className="msg bot wide">
            {() => (<>
            <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood={b.won ? 'happy' : 'think'} size={30} /></span>
            <div className="bb">
              <div className={`rounded-[14px] px-3.5 py-3 mb-2.5 ${b.won ? 'bg-done text-white' : 'bg-warn text-[#3D2800]'}`}>
                <small className="block text-[12px] opacity-90">Kết quả diễn tập</small>
                <b className="block text-[20px] font-bold">{headline(b)}</b>
                {xp && xp.gained > 0 && <span className="text-[14px] font-semibold">+{xp.gained} KN{xp.grewTo ? ` · Tofu lớn thành ${xp.grewTo}!` : ''}</span>}
              </div>
              {xp && xp.gained === 0 && <p className="text-[12.5px] text-ink-3 mb-1 mx-0.5">{b.won ? 'Dừng sát dấu hiệu đầu tiên hơn để nhận thêm KN' : 'Dừng đúng lúc để nhận thêm KN'}</p>}
              <p className="text-[14.5px] leading-snug mb-2 mx-0.5 font-medium">{b.tip}</p>
              {b.signals.length > 0 && (
                <ul className="flex flex-col gap-2 mb-2.5 mx-0.5">
                  {b.signals.map((s) => (
                    <li key={s.code} className="flex gap-2 items-start text-[14px] leading-snug">
                      <span className="flex-none text-[11px] font-bold text-ink-2 bg-lip rounded-md px-1.5 py-0.5 mt-0.5 tabular">Tin {s.turn}</span>
                      <span className="min-w-0">{s.name}</span>
                    </li>
                  ))}
                </ul>
              )}
              {b.verify && <p className="text-[13px] bg-brand-soft text-brand-ink rounded-xl px-3 py-2">{b.verify}</p>}
            </div>
            </>)}
          </Later>
        ))(d.debrief)}
      </div>

      {!busy && <Chips key={`${d.lines.length}-${d.done}`} chips={d.done ? ['Chơi lại', 'Bài khác'] : QUICK} onChip={onChip} />}

      <Composer
        ref={taRef}
        value={text}
        onChange={setText}
        onSubmit={() => reply(text)}
        canSend={!!text.trim() && !busy && !d.done}
        maxChars={maxChars}
        disabled={d.done}
        placeholder={d.done ? 'Diễn tập đã xong' : 'Trả lời kẻ lừa…'}
      />
    </section>
  );
}

/** A message that pops in at time `at` (ms since epoch), with the wait fixed once so re-renders do not restart it. */
function Later({ at, className, children }: { at: number; className: string; children: (delay: number) => React.ReactNode }) {
  const [delay] = useState(() => Math.max(0, at - Date.now()));
  return <div className={`${className} live-in`} style={{ animationDelay: `${delay}ms` }}>{children(delay)}</div>;
}

function headline(b: NonNullable<DrillView['debrief']>) {
  if (b.outcome === 'early') return 'Dừng hơi sớm';
  if (b.outcome === 'missed') return 'Suýt nữa rồi';
  return b.delay ? 'Đã dừng, hơi muộn một chút' : 'Dừng đúng lúc!';
}
