import { AlarmClock, Captions, Keyboard, MessageSquare, Mic, MicOff, Phone, Plus, Send, User, Video, Volume2, X } from 'lucide-react';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { api, ApiError, type DrillView, type Scenario, type XpAward } from '../api';
import { CallDebrief } from '../components/Debrief';
import { MyTofu } from '../components/Pet';
import { endTone, listen, loadViVoices, pickVoice, ring, speak, sttSupported, unlockAudio, type Listening, type Speaking } from '../speech';
import { useApp } from '../store';

type Phase = 'ringing' | 'declined' | 'missed' | 'connecting' | 'live' | 'ended' | 'debrief';
/** Who has the line right now: the caller talking, the phone listening to the user, or waiting for the caller. */
type Turn = 'speaking' | 'listening' | 'thinking' | 'idle';

const RING_SECONDS = 30;
const QUICK = ['Dạ, đúng rồi ạ', 'Cụ thể là chuyện gì ạ?', 'Để tôi gọi lại số chính thức kiểm tra', 'Tôi không chuyển tiền, không đọc mã đâu'];

const mmss = (s: number) => `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;

/**
 * Diễn tập cuộc gọi: an incoming call that looks and sounds like the real thing. The phone rings, the user answers,
 * the "caller" (the drill agent) speaks with the browser's Vietnamese voice, and the user answers out loud; their
 * words are recognised in the browser and sent as the reply. The red button hangs up, which is the real-life way
 * to stop: the server judges it against the first scam signal, like a refusal in the chat drill.
 */
export function Call({ scenario, onExit, onAgain }: { scenario: Scenario; onExit: () => void; onAgain: () => void }) {
  const { notify, refreshMe, setPet } = useApp();
  const [phase, setPhase] = useState<Phase>('ringing');
  const [turn, setTurn] = useState<Turn>('idle');
  const [d, setD] = useState<DrillView | null>(null);
  const [xp, setXp] = useState<XpAward | null>(null);
  const [caption, setCaption] = useState<{ who: 'caller' | 'me'; text: string } | null>(null);
  const [heard, setHeard] = useState('');
  const [secs, setSecs] = useState(0);
  const [muted, setMuted] = useState(false);
  const [loud, setLoud] = useState(true);
  const [captions, setCaptions] = useState(true);
  const [keypad, setKeypad] = useState(false);
  const [typed, setTyped] = useState('');
  const [canHear, setCanHear] = useState(sttSupported());
  const [hasVoice, setHasVoice] = useState(true);
  const [endedBy, setEndedBy] = useState<'me' | 'caller'>('me');

  // The conversation runs as one async loop; these refs let buttons reach into it without stale state.
  const alive = useRef(true);
  const voice = useRef<SpeechSynthesisVoice | null>(null);
  const speaking = useRef<Speaking | null>(null);
  const listening = useRef<Listening | null>(null);
  const answer = useRef<((t: string | null) => void) | null>(null);
  const mutedRef = useRef(false);
  const loudRef = useRef(true);
  const canHearRef = useRef(canHear);
  const silence = useRef(0);
  const view = useRef<DrillView | null>(null);
  const stopRing = useRef<(() => void) | null>(null);

  const male = scenario.voice === 'male';

  // Ring until answered, declined, or missed.
  useEffect(() => {
    alive.current = true; // StrictMode runs this twice: the first cleanup must not end the call
    loadViVoices().then((vs) => {
      voice.current = pickVoice(vs, scenario.voice);
      setHasVoice(voice.current !== null);
      if (!voice.current) setCaptions(true);
    });
    stopRing.current = ring();
    const missed = setTimeout(() => { stopRing.current?.(); setPhase((p) => (p === 'ringing' ? 'missed' : p)); }, RING_SECONDS * 1000);
    return () => {
      clearTimeout(missed);
      stopRing.current?.();
      alive.current = false;
      speaking.current?.cancel();
      listening.current?.abort();
    };
  }, [scenario.voice]);

  // The call timer.
  useEffect(() => {
    if (phase !== 'live') return;
    const id = setInterval(() => setSecs((s) => s + 1), 1000);
    return () => clearInterval(id);
  }, [phase]);

  async function say(text: string) {
    setTurn('speaking');
    const s = speak(text, voice.current, { male, volume: loudRef.current ? 1 : 0.55 });
    speaking.current = s;
    await s.done;
    if (speaking.current === s) speaking.current = null;
  }

  /** Listens for the user's answer, again after a silence; after two silences the caller checks the line. */
  function hear() {
    if (!alive.current || !answer.current) return;
    if (!canHearRef.current || mutedRef.current) { setTurn('idle'); return; }
    setTurn('listening');
    setHeard('');
    const l = listen((t) => setHeard(t));
    listening.current = l;
    void l.result.then(async (r) => {
      if (listening.current !== l) return; // stopped by mute, typing or hang-up
      listening.current = null;
      if (!alive.current || !answer.current) return;
      if (r.error === 'denied' || r.error === 'nomic' || r.error === 'network') {
        canHearRef.current = false;
        setCanHear(false);
        setKeypad(true);
        setTurn('idle');
        notify(r.error === 'denied' ? 'Chưa có quyền micro: gõ câu trả lời nhé' : 'Không nghe được giọng nói: gõ câu trả lời nhé');
        return;
      }
      if (r.text) { answer.current(r.text); return; }
      silence.current += 1;
      if (silence.current % 2 === 0) {
        const line = male ? 'A lô, em còn nghe máy không?' : 'A lô, còn nghe máy không ạ?';
        setCaption({ who: 'caller', text: line });
        await say(line);
      }
      hear();
    });
  }

  /** The user's next answer: spoken, typed, or null when they hang up. */
  function nextAnswer() {
    return new Promise<string | null>((resolve) => {
      answer.current = (t) => {
        answer.current = null;
        const l = listening.current;
        listening.current = null;
        l?.abort();
        resolve(t);
      };
      silence.current = 0;
      hear();
    });
  }

  async function converse(first: DrillView) {
    let v = first;
    let said = 0;
    while (alive.current) {
      for (const l of v.lines.slice(said)) {
        if (!alive.current) return;
        if (l.from !== 'scammer') continue;
        setCaption({ who: 'caller', text: l.text });
        await say(l.text);
      }
      said = v.lines.length;
      if (!alive.current) return;
      if (v.done) { end(v, 'caller'); return; }
      const t = await nextAnswer();
      if (t === null || !alive.current) return;
      setCaption({ who: 'me', text: t });
      setHeard('');
      setTurn('thinking');
      try {
        v = await api.replyDrill(v.id, t);
        view.current = v;
        setD(v);
      } catch (e) {
        notify(e instanceof ApiError ? e.message : 'Mất kết nối, nói lại nhé');
        if (e instanceof ApiError && e.status === 404) { alive.current = false; onExit(); return; }
      }
    }
  }

  function end(v: DrillView, by: 'me' | 'caller') {
    alive.current = false;
    speaking.current?.cancel();
    listening.current?.abort();
    listening.current = null;
    setTurn('idle');
    setKeypad(false);
    setEndedBy(by);
    setD(v);
    if (v.xp) setXp(v.xp);
    if (v.pet) setPet(v.pet);
    setPhase('ended');
    endTone();
    setTimeout(() => setPhase('debrief'), 1700);
  }

  async function accept() {
    unlockAudio(); // the tap lets iOS Safari speak later
    stopRing.current?.();
    setPhase('connecting');
    try {
      const v = await api.startDrill(scenario.id);
      refreshMe();
      if (!alive.current) return;
      view.current = v;
      setD(v);
      setPhase('live');
      void converse(v);
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Không kết nối được, thử lại nhé');
      onExit();
    }
  }

  function decline() {
    stopRing.current?.();
    alive.current = false;
    setPhase('declined');
  }

  async function hangUp() {
    const v = view.current;
    answer.current?.(null);
    alive.current = false;
    speaking.current?.cancel();
    listening.current?.abort();
    listening.current = null;
    if (!v || v.done) { if (v) end(v, 'me'); else onExit(); return; }
    setTurn('idle');
    try {
      end(await api.hangUpDrill(v.id), 'me');
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé');
      onExit();
    }
  }

  function toggleMute() {
    const m = !mutedRef.current;
    mutedRef.current = m;
    setMuted(m);
    if (m) { const l = listening.current; listening.current = null; l?.abort(); setTurn((t) => (t === 'listening' ? 'idle' : t)); }
    else if (answer.current && !speaking.current) hear();
  }

  function sendTyped(t: string) {
    const s = t.trim();
    if (!s || !answer.current) return;
    setTyped('');
    answer.current(s);
  }

  /* ===== After the call: the debrief, with the transcript ===== */
  if (phase === 'debrief' && d?.debrief) {
    return (
      <section className="view over !z-[55] call-debrief">
        <div className="navbar">
          <h2>Nhận xét cuộc gọi</h2>
          <button className="iconbtn" aria-label="Đóng" onClick={onExit}><X size={20} /></button>
        </div>
        <div className="card flex gap-3 items-start">
          <MyTofu mood={d.debrief.won ? 'happy' : 'think'} size={40} />
          <div className="flex-1 min-w-0"><CallDebrief d={d.debrief} xp={xp} /></div>
        </div>
        <div className="card">
          <p className="src-h mb-2">Lời thoại cuộc gọi · {mmss(secs)}</p>
          <div className="call-log">
            {d.lines.map((l, k) =>
              l.from === 'user' && l.text === '(Cúp máy)' ? (
                <div key={k} className="call-log-ev">Bạn đã cúp máy</div>
              ) : (
                <div key={k} className={`call-log-l ${l.from === 'user' ? 'me' : ''}`}>
                  <small>{l.from === 'user' ? 'Bạn' : scenario.caller}</small>
                  <p>{l.text}</p>
                </div>
              ),
            )}
            {endedBy === 'caller' && <div className="call-log-ev">Người gọi đã kết thúc cuộc gọi</div>}
          </div>
        </div>
        <div className="actions duo">
          <button className="btn btn-line" onClick={onExit}>Về danh sách</button>
          <button className="btn btn-primary" onClick={onAgain}>Gọi lại</button>
        </div>
      </section>
    );
  }

  /* ===== Declined or missed: no drill was started ===== */
  if (phase === 'declined' || phase === 'missed') {
    return (
      <section className="view over !z-[55] call-debrief">
        <div className="flex flex-col items-center text-center mt-16 gap-3">
          <MyTofu mood="think" size={84} />
          <b className="text-[19px]">{phase === 'declined' ? 'Bạn đã từ chối cuộc gọi lạ' : 'Cuộc gọi nhỡ'}</b>
          <p className="text-[14.5px] text-ink-2 max-w-[300px]">
            Ngoài đời, không nghe số lạ cũng không sai: việc quan trọng thì người ta sẽ nhắn tin hoặc gọi lại. Nhưng để luyện dừng đúng lúc, hãy bắt máy và nghe thử xem họ nói gì.
          </p>
        </div>
        <div className="actions duo">
          <button className="btn btn-line" onClick={onExit}>Về danh sách</button>
          <button className="btn btn-primary" onClick={onAgain}>Cho gọi lại</button>
        </div>
      </section>
    );
  }

  /* ===== The phone screen: ringing, connecting, in call, ended ===== */
  const incoming = phase === 'ringing';
  const status =
    phase === 'connecting' ? 'Đang kết nối…'
    : phase === 'ended' ? `Cuộc gọi kết thúc · ${mmss(secs)}`
    : phase === 'live' ? mmss(secs)
    : 'Cuộc gọi di động';

  return (
    <section className={`call ${incoming ? 'ringing' : ''} ${phase === 'ended' ? 'ended' : ''}`} aria-label="Cuộc gọi mô phỏng">
      <div className="statusbar call-sb" aria-hidden="true"><span className="tabular">9:41</span><i /></div>
      <span className="call-sim">Diễn tập · cuộc gọi mô phỏng</span>

      <div className="call-who">
        <div className={`call-av ${turn === 'speaking' ? 'talk' : ''}`}><User size={50} strokeWidth={1.6} /></div>
        <h1 className="tabular">{scenario.caller}</h1>
        <p className="call-status tabular">{status}</p>
        {!incoming && phase !== 'ended' && <p className="call-label">{scenario.callerLabel}</p>}
        {incoming && <p className="call-label">{scenario.callerLabel}</p>}
      </div>

      {/* Live captions: what the caller says, and what the phone hears from the user. */}
      {phase === 'ended' && <div className="call-mid" />}
      {!incoming && phase !== 'ended' && (
        <div className="call-mid">
          {(captions || !hasVoice) && caption && (
            <div className={`call-cap ${caption.who}`} aria-live="polite">
              <small>{caption.who === 'caller' ? 'Người gọi' : 'Bạn'}</small>
              <p>{caption.text}</p>
            </div>
          )}
          {turn === 'listening' && (
            <div className="call-cap me live" aria-live="polite">
              <small className="flex items-center gap-1.5"><span className="call-wave"><i /><i /><i /><i /></span>Đang nghe bạn nói</small>
              <p>{heard || <span className="opacity-60">Hãy nói câu trả lời của bạn…</span>}</p>
            </div>
          )}
          {turn === 'thinking' && <div className="call-cap caller"><span className="dots light"><i /><i /><i /></span></div>}
          {turn === 'idle' && phase === 'live' && muted && <p className="call-hint">Micro đang tắt · bấm Tắt tiếng để nói tiếp, hoặc Gõ trả lời</p>}
          {!hasVoice && phase === 'live' && <p className="call-hint">Máy chưa có giọng đọc tiếng Việt: xem phụ đề</p>}
          {!canHear && phase === 'live' && !keypad && <p className="call-hint">Trình duyệt này chưa nghe được giọng nói: bấm Gõ trả lời</p>}
        </div>
      )}

      {incoming ? (
        <div className="call-in">
          <div className="call-in-mini">
            <span><AlarmClock size={22} />Nhắc tôi</span>
            <span><MessageSquare size={22} />Tin nhắn</span>
          </div>
          <div className="call-in-btns">
            <button className="call-btn end" aria-label="Từ chối" onClick={decline}><Phone size={30} fill="currentColor" strokeWidth={0} /></button>
            <button className="call-btn ok" aria-label="Trả lời" onClick={accept}><Phone size={30} fill="currentColor" strokeWidth={0} /></button>
          </div>
          <div className="call-in-btns lbl"><span>Từ chối</span><span>Trả lời</span></div>
        </div>
      ) : (
        <div className="call-ctl">
          {keypad && phase === 'live' ? (
            <div className="call-keypad">
              <div className="call-quick">{QUICK.map((q) => <button key={q} disabled={!answer.current} onClick={() => sendTyped(q)}>{q}</button>)}</div>
              <div className="call-type">
                <input
                  autoFocus value={typed} placeholder="Gõ câu trả lời…" maxLength={500}
                  onChange={(e) => setTyped(e.target.value)}
                  onKeyDown={(e) => { if (e.key === 'Enter') sendTyped(typed); }}
                />
                <button aria-label="Gửi" disabled={!typed.trim()} onClick={() => sendTyped(typed)}><Send size={18} /></button>
              </div>
              <button className="call-keypad-x" onClick={() => setKeypad(false)}>Ẩn bàn phím</button>
            </div>
          ) : (
            <div className="call-grid">
              <CallKey on={muted} label="Tắt tiếng" onClick={toggleMute} disabled={phase !== 'live' || !canHear}>{muted ? <MicOff /> : <Mic />}</CallKey>
              <CallKey label="Gõ trả lời" onClick={() => setKeypad(true)} disabled={phase !== 'live'}><Keyboard /></CallKey>
              <CallKey on={loud} label="Loa ngoài" onClick={() => { loudRef.current = !loud; setLoud(!loud); }} disabled={phase === 'ended'}><Volume2 /></CallKey>
              <CallKey label="Thêm cuộc gọi" disabled><Plus /></CallKey>
              <CallKey label="Gọi video" disabled><Video /></CallKey>
              <CallKey on={captions} label="Phụ đề" onClick={() => setCaptions(!captions)} disabled={phase === 'ended' || !hasVoice}><Captions /></CallKey>
            </div>
          )}
          <button className="call-btn end" aria-label="Kết thúc cuộc gọi" disabled={phase === 'ended'} onClick={hangUp}>
            <Phone size={30} fill="currentColor" strokeWidth={0} />
          </button>
        </div>
      )}
    </section>
  );
}

function CallKey({ children, label, on, disabled, onClick }: { children: ReactNode; label: string; on?: boolean; disabled?: boolean; onClick?: () => void }) {
  return (
    <button className={`call-key ${on ? 'on' : ''}`} disabled={disabled} onClick={onClick} aria-pressed={on}>
      <span>{children}</span>
      {label}
    </button>
  );
}
