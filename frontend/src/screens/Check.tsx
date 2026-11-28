import { ArrowLeft, ChevronDown, Lock, RotateCcw, Send } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { api, ApiError, readImage, type AgentStep, type CheckResult, type CheckStart, type ProbeQuestion, type ReactionResult, type ReactionTest, type ReportCandidate, type SavedReport } from '../api';
import { ReactionTests, SourceList } from '../components/Evidence';
import { MoIcon } from '../components/MoIcon';
import { MyTofu } from '../components/Pet';
import { ReportRows, ShareCase } from '../components/Report';
import { type Mood } from '../components/Tofu';
import { useApp } from '../store';

type Msg =
  | { id: number; from: 'sys'; text: string }
  | { id: number; from: 'me'; text?: string; image?: string }
  | { id: number; from: 'bot'; text: string; mood?: Mood; sub?: string }
  | { id: number; from: 'typing'; label: string }
  | { id: number; from: 'steps'; steps: AgentStep[]; mode: string }
  | { id: number; from: 'result'; result: CheckResult }
  | { id: number; from: 'report'; items: SavedReport[] }
  | { id: number; from: 'share'; text: string }
  | { id: number; from: 'tests'; tests: ReactionTest[]; note: string }
  | { id: number; from: 'reaction'; res: ReactionResult };

const SAMPLES = [
  { label: 'Giả danh công an', text: 'Tôi là cán bộ Công an quận 5. Tài khoản của em liên quan đến đường dây rửa tiền. Em phải chuyển 15.000.000đ vào tài khoản tạm giữ để xác minh trong 30 phút, nếu không sẽ bị khởi tố. Không được nói với gia đình vì đây là bí mật điều tra.' },
  { label: 'Việc nhẹ lương cao', text: 'Chị bên tuyển CTV sàn TMĐT nè, làm nhiệm vụ like đơn hưởng hoa hồng 300-500k/ngày. Em nạp 200k làm nhiệm vụ đầu tiên, hoàn lại 260k ngay. Thêm Telegram chị để nhận nhiệm vụ nha.' },
  { label: 'Bạn mượn tiền', text: 'Ê mày ơi cho tao mượn 500k tới thứ 6 tao trả nha, tháng này tao kẹt quá. Chuyển qua số cũ của tao là được.' },
];

const PTS: Record<string, string> = { A: 'Nặng', B: '+3', C: '+1' };
/** Omit that keeps each member of a union separate. */
type DistOmit<T, K extends PropertyKey> = T extends unknown ? Omit<T, K> : never;
let seq = 1;

/** Short chip text for a value found in a risky message: "Báo STK …7788", "Báo link abc.xyz". */
function chipFor(c: ReportCandidate): string {
  const d = c.value.replace(/\D/g, '');
  if (c.kind === 'LINK') return `Báo link ${c.value.replace(/^https?:\/\/(www\.)?/, '').split('/')[0]!.slice(0, 22)}`;
  return `Báo ${c.kind === 'PHONE' ? 'SĐT' : 'STK'} …${d.slice(-4)}`;
}

export function Check() {
  const { me, go, setResult, notify, refreshMe, pet, loadPet } = useApp();
  useEffect(() => { if (!pet) loadPet(); }, [pet, loadPet]);
  const [msgs, setMsgs] = useState<Msg[]>([]);
  const [chips, setChips] = useState<string[]>([]);
  const [mode, setMode] = useState<'idle' | 'busy' | 'ask' | 'done' | 'limit'>('idle');
  const [text, setText] = useState('');
  const flow = useRef<{ start?: CheckStart; qi: number; answers: Record<string, string>; result?: CheckResult; text?: string }>({ qi: 0, answers: {} });
  /** True when the user came to report (the "Báo số lừa" shortcut): the next message is taken as a report. */
  const reportMode = useRef(false);
  /** Values found in the last risky message, offered as one-tap report chips. */
  const quick = useRef<ReportCandidate[]>([]);
  /** "Thử phản ứng": while on, the next message is the other person's reply to the test message copied last. */
  const [reacting, setReacting] = useState(false);
  const lastTest = useRef('');
  const threadRef = useRef<HTMLDivElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const taRef = useRef<HTMLTextAreaElement>(null);

  const push = (m: DistOmit<Msg, 'id'>) => setMsgs((ms) => [...ms, { ...m, id: seq++ } as Msg]);
  const replaceTyping = (label: string) => setMsgs((ms) => ms.map((m) => (m.from === 'typing' ? { ...m, label } : m)));
  const dropTyping = () => setMsgs((ms) => ms.filter((m) => m.from !== 'typing'));

  /** The intent this chat was opened with; kept for the whole mount (dev StrictMode runs the mount effect twice). */
  const openedFor = useRef(useApp.getState().chatIntent);

  function reset(asReport = false) {
    flow.current = { qi: 0, answers: {} };
    quick.current = [];
    if (asReport) {
      reportMode.current = true;
      setMsgs([
        { id: seq++, from: 'bot', mood: 'calm', text: 'Gửi Tofu số điện thoại, số tài khoản hoặc link của kẻ lừa nhé. Có thể dán cả đoạn chat.', sub: 'Mình lưu vào kho cảnh báo chung, bạn hoàn tác được' },
      ]);
      setChips([]);
      setMode('idle');
      return;
    }
    reportMode.current = false;
    const role = me?.profile?.answers.role?.[0];
    const city = me?.profile?.answers.city?.[0];
    setMsgs([
      { id: seq++, from: 'sys', text: 'Tofu không lưu tin nhắn của bạn' },
      ...(me?.aiMode === 'rules' ? [{ id: seq++, from: 'sys' as const, text: 'Đang chạy bộ dò dự phòng (chưa bật AI)' }] : []),
      { id: seq++, from: 'bot', mood: 'happy', text: role ? `Chào ${role.toLowerCase()}${city ? ' ở ' + city : ''}! Dán tin nhắn đáng ngờ hoặc gửi ảnh chụp, Tofu xem giúp nhé.` : 'Chào bạn! Dán tin nhắn đáng ngờ hoặc gửi ảnh chụp, Tofu xem giúp nhé.' },
    ]);
    setChips(SAMPLES.map((s) => s.label));
    setMode('idle');
  }
  useEffect(() => {
    reset(openedFor.current === 'report');
    useApp.getState().setChatIntent(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  useEffect(() => { threadRef.current?.scrollTo({ top: threadRef.current.scrollHeight, behavior: 'smooth' }); }, [msgs, chips]);

  async function send(payload: { text: string; imageBase64?: string; imageType?: string; preview?: string }) {
    if (mode === 'busy') return;
    setChips([]);
    setText('');
    push(payload.preview ? { from: 'me', image: payload.preview, text: payload.text || undefined } : { from: 'me', text: payload.text });
    setMode('busy');
    push({ from: 'typing', label: payload.preview ? 'Đang đọc ảnh chụp màn hình' : 'Đang đọc tin nhắn' });
    if (reacting && flow.current.start && !payload.imageBase64) {
      replaceTyping('Đang đọc phản ứng của họ');
      try {
        const res = await api.reaction(flow.current.start.checkId, lastTest.current, payload.text);
        dropTyping();
        push({ from: 'reaction', res });
        setChips(['Thử câu khác', 'Tin khác']);
      } catch (e) {
        dropTyping();
        push({ from: 'bot', mood: 'think', text: e instanceof ApiError ? e.message : 'Tofu chưa đọc được, thử lại nhé' });
      }
      setReacting(false);
      setMode('done');
      return;
    }
    // A message that reports a scammer ("báo giúp số này lừa mình...") is saved by the report agent, not checked.
    if (!payload.imageBase64 && payload.text) {
      try {
        const intake = await api.reportIntake(payload.text, reportMode.current);
        if (intake.isReport) {
          dropTyping();
          push({ from: 'bot', mood: intake.items.length ? 'happy' : 'calm', text: intake.reply });
          if (intake.items.length) {
            reportMode.current = false;
            push({ from: 'report', items: intake.items });
            setMode('done');
            setChips(['Tôi lỡ chuyển rồi', 'Tin khác']);
          } else {
            setMode('idle');
          }
          return;
        }
      } catch { /* not a report, or the intake failed: check the message as usual */ }
    }
    const steps: AgentStep[] = [];
    try {
      const start = await api.check({ text: payload.text, imageBase64: payload.imageBase64, imageType: payload.imageType }, (s) => {
        steps.push(s);
        replaceTyping(s.label);
      });
      dropTyping();
      flow.current = { start, qi: 0, answers: {}, text: payload.text };
      push({ from: 'steps', steps, mode: start.mode });
      const n = start.evidence.length;
      push({ from: 'bot', mood: n ? 'think' : 'calm', text: n ? `Mình thấy ${n} dấu hiệu đáng chú ý.${start.questions.length ? ' Hỏi thêm vài câu nhé.' : ''}` : start.questions.length ? 'Chưa thấy dấu hiệu rõ. Hỏi thêm vài câu nhé.' : 'Chưa thấy dấu hiệu rõ trong tin này.' });
      if (start.questions.length) ask(start.questions[0]!, 0, start.questions.length);
      else await finish();
      refreshMe();
    } catch (e) {
      dropTyping();
      const msg = e instanceof ApiError ? e.message : 'Tofu gặp lỗi, thử lại nhé';
      push({ from: 'bot', mood: 'think', text: msg });
      if (e instanceof ApiError && e.code === 'quota') {
        setMode('limit');
        setChips(me?.user.guest ? ['Tạo tài khoản'] : []);
      } else {
        setMode('idle');
        setChips(SAMPLES.map((s) => s.label));
      }
    }
  }

  function ask(q: ProbeQuestion, i: number, total: number) {
    setMode('ask');
    push({ from: 'bot', mood: 'calm', text: q.text, sub: `Câu ${i + 1}/${total} · ${q.why}` });
    setChips(q.options.map((o) => o.label));
  }

  async function finish() {
    setMode('busy');
    setChips([]);
    push({ from: 'typing', label: 'Đang tính điểm' });
    try {
      const r = await api.answer(flow.current.start!.checkId, flow.current.answers);
      flow.current.result = r;
      dropTyping();
      push({ from: 'result', result: r });
      if (r.tests.length) push({ from: 'tests', tests: r.tests, note: r.testNote });
      setMode('done');
      loadPet(); // a finished check gives Tofu a few points
      const base = r.level === 3 ? ['Báo người thân', 'Tôi lỡ chuyển rồi', 'Chia sẻ ẩn danh', 'Tin khác'] : ['Hỏi người thân', 'Chia sẻ ẩn danh', 'Tin khác'];
      setChips(base);
      // Risky message: offer to report the numbers and links in it with one tap (offline extraction, no tokens).
      if (r.level >= 2 && flow.current.text) {
        api.reportExtract(flow.current.text, false).then((x) => {
          quick.current = x.items.slice(0, 2);
          if (quick.current.length) setChips([...quick.current.map(chipFor), ...base]);
        }).catch(() => {});
      }
    } catch (e) {
      dropTyping();
      push({ from: 'bot', mood: 'think', text: e instanceof ApiError ? e.message : 'Tofu gặp lỗi, thử lại nhé' });
      setMode('idle');
    }
  }

  async function onChip(label: string) {
    if (mode === 'idle') {
      const s = SAMPLES.find((x) => x.label === label);
      if (s) send({ text: s.text });
      return;
    }
    if (mode === 'limit') { useApp.getState().signOut(); return; }
    if (mode === 'ask') {
      const f = flow.current;
      const q = f.start!.questions[f.qi]!;
      const opt = q.options.find((o) => o.label === label)!;
      f.answers[q.id] = opt.id;
      push({ from: 'me', text: label });
      setChips([]);
      f.qi++;
      if (f.qi < f.start!.questions.length) setTimeout(() => ask(f.start!.questions[f.qi]!, f.qi, f.start!.questions.length), 350);
      else setTimeout(finish, 300);
      return;
    }
    const qc = quick.current.find((c) => chipFor(c) === label);
    if (qc) {
      push({ from: 'me', text: label });
      setChips((cs) => cs.filter((c) => c !== label));
      try {
        const saved = await api.reportBatch([qc], 'check');
        push({ from: 'bot', mood: 'happy', text: saved[0]!.total > 1 ? `Đã lưu. ${saved[0]!.total} người đã báo giá trị này.` : 'Đã lưu, cảm ơn bạn! Ai kiểm tra trúng sẽ được cảnh báo.' });
        push({ from: 'report', items: saved });
      } catch (e) {
        push({ from: 'bot', mood: 'think', text: e instanceof ApiError ? e.message : 'Chưa lưu được, thử lại nhé' });
      }
      return;
    }
    if (label === 'Chia sẻ ẩn danh' && flow.current.text) {
      push({ from: 'me', text: label });
      setChips((cs) => cs.filter((c) => c !== label));
      push({ from: 'share', text: flow.current.text });
      return;
    }
    if (label === 'Thử câu khác') {
      const r = flow.current.result;
      if (r?.tests.length) push({ from: 'tests', tests: r.tests, note: 'Chọn một câu khác để thử tiếp.' });
      setChips((cs) => cs.filter((c) => c !== label));
      return;
    }
    if (label === 'Tin khác') { push({ from: 'me', text: label }); push({ from: 'bot', mood: 'happy', text: 'Dán tin tiếp theo nhé.' }); setMode('idle'); setChips(SAMPLES.map((s) => s.label)); return; }
    if (label === 'Tôi lỡ chuyển rồi') { go('golden'); return; }
    // Báo / Hỏi người thân: share a short summary through the phone's share sheet.
    const r = flow.current.result;
    const summary = r ? `Tofu (Dừng 30 Giây) đánh giá một tin nhắn mình nhận: ${r.label}. Dấu hiệu: ${r.signals.slice(0, 3).map((s) => s.name).join('; ')}. Mình hỏi ý bạn trước khi chuyển tiền nhé.` : '';
    try {
      if (navigator.share) await navigator.share({ title: 'Dừng 30 Giây', text: summary });
      else { await navigator.clipboard.writeText(summary); notify('Đã chép, dán gửi người thân nhé'); }
      push({ from: 'bot', mood: 'happy', text: 'Đợi người thân trả lời rồi hãy quyết định nhé.' });
    } catch { /* cancelled */ }
  }

  async function onFile(f: File | undefined) {
    if (!f) return;
    try {
      const img = await readImage(f);
      send({ text: text.trim(), imageBase64: img.base64, imageType: img.type, preview: img.preview });
    } catch {
      notify('Không đọc được ảnh');
    }
  }

  return (
    <section className="view flow !p-0 overflow-hidden">
      <div className="chat-h">
        <button className="iconbtn flat" aria-label="Quay lại" onClick={() => go('home')}><ArrowLeft size={20} /></button>
        <MyTofu mood={mode === 'busy' ? 'think' : 'calm'} size={40} />
        <div className="flex-1 leading-tight">
          <b className="block text-[16px]">Tofu{pet && <span className="font-semibold text-ink-3 text-[13px]"> · {pet.stageName}</span>}</b>
          <small className="text-[12.5px] text-ink-2 flex items-center gap-1.5"><span className="w-[7px] h-[7px] rounded-full bg-done" />{me ? `Còn ${Math.max(0, me.usage.limitToday - me.usage.usedToday)} lượt hôm nay` : 'Đang trực'}</small>
        </div>
        <button className="iconbtn flat" aria-label="Kiểm tra tin mới" onClick={() => reset()}><RotateCcw size={20} /></button>
      </div>

      <div className="thread" ref={threadRef}>
        {msgs.map((m) => (
          <Bubble
            key={m.id}
            m={m}
            onDetail={(r) => { setResult(r); go('result'); }}
            onTestCopied={(say) => { lastTest.current = say; }}
            onReplied={() => {
              setReacting(true);
              setChips([]);
              push({ from: 'bot', mood: 'calm', text: 'Dán nguyên văn câu trả lời của họ vào đây, Tofu xem phản ứng.' });
              setTimeout(() => taRef.current?.focus(), 50);
            }}
          />
        ))}
      </div>

      {chips.length > 0 && <div className="quick">{chips.map((c) => <button key={c} className="qr" onClick={() => onChip(c)}>{c}</button>)}</div>}

      <div className="composer">
        <button className="w-11 h-11 grid place-items-center flex-none" aria-label="Gửi ảnh chụp màn hình" onClick={() => fileRef.current?.click()} disabled={mode === 'busy'}>
          <MoIcon name="image" size={30} />
        </button>
        <input ref={fileRef} type="file" accept="image/*" hidden onChange={(e) => { onFile(e.target.files?.[0]); e.target.value = ''; }} />
        <textarea
          ref={taRef}
          rows={1}
          placeholder={reacting ? 'Dán câu trả lời của họ…' : reportMode.current ? 'Số, STK hoặc link của kẻ lừa…' : 'Dán tin nhắn hoặc báo số lừa…'}
          value={text}
          onChange={(e) => {
            setText(e.target.value);
            const ta = e.target;
            ta.style.height = 'auto';
            ta.style.height = Math.min(ta.scrollHeight, 120) + 'px';
          }}
          onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); if (text.trim() && mode !== 'busy' && mode !== 'ask') send({ text: text.trim() }); } }}
        />
        <button
          className="w-11 h-11 rounded-full bg-brand text-white grid place-items-center flex-none disabled:bg-lip transition-colors"
          aria-label="Gửi"
          disabled={!text.trim() || mode === 'busy' || mode === 'ask'}
          onClick={() => send({ text: text.trim() })}
        >
          <Send size={20} />
        </button>
      </div>
    </section>
  );
}

function Bubble({ m, onDetail, onTestCopied, onReplied }: { m: Msg; onDetail: (r: CheckResult) => void; onTestCopied: (say: string) => void; onReplied: () => void }) {
  const [open, setOpen] = useState(false);
  switch (m.from) {
    case 'sys':
      return <div className="self-center flex gap-1.5 items-center text-[12.5px] text-ink-3 px-2.5"><Lock size={13} />{m.text}</div>;
    case 'me':
      return <div className="msg me">{m.image && <img src={m.image} alt="Ảnh bạn gửi" />}{m.text && <div className="bb">{m.text}</div>}</div>;
    case 'bot':
      return (
        <div className="msg bot">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood={m.mood ?? 'calm'} size={30} /></span>
          <div className="bb">{m.text}{m.sub && <span className="block text-[12px] text-ink-3 mt-1">{m.sub}</span>}</div>
        </div>
      );
    case 'typing':
      return (
        <div className="msg bot">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="think" size={30} /></span>
          <div className="bb"><span className="dots"><i /><i /><i /></span><span className="ml-2 text-ink-2 text-[13.5px]">{m.label}</span></div>
        </div>
      );
    case 'steps':
      // Transparency: what the agent actually did, step by step.
      return (
        <button className="self-start ml-10 text-[12.5px] text-ink-2 bg-surface/70 rounded-xl px-3 py-1.5 text-left" onClick={() => setOpen(!open)}>
          <span className="inline-flex items-center gap-1">Tofu đã làm {m.steps.length} bước {m.mode === 'ai' ? '· AI' : '· bộ dò'}<ChevronDown size={14} className={open ? 'rotate-180' : ''} /></span>
          {open && <ol className="mt-1.5 flex flex-col gap-1 list-decimal pl-4">{m.steps.map((s, i) => <li key={i}>{s.label}{s.detail ? <span className="text-ink-3">: {s.detail.slice(0, 70)}</span> : null}</li>)}</ol>}
        </button>
      );
    case 'report':
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="happy" size={30} /></span>
          <div className="bb">
            <small className="block text-[12.5px] font-bold text-brand-ink mb-1">Đã lưu vào kho cảnh báo</small>
            <ReportRows items={m.items} />
          </div>
        </div>
      );
    case 'tests':
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="think" size={30} /></span>
          <div className="bb">
            <b className="block text-[14.5px] mb-1">Thử phản ứng trước khi kết luận</b>
            <ReactionTests tests={m.tests} note={m.note} onCopied={onTestCopied} onReplied={onReplied} />
          </div>
        </div>
      );
    case 'reaction': {
      const x = m.res;
      const bg = (l: number) => (l === 3 ? 'bg-danger text-white' : l === 2 ? 'bg-warn text-[#3D2800]' : 'bg-info text-white');
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood={x.level === 3 ? 'alert' : x.kind === 'COOPERATIVE' ? 'calm' : 'think'} size={30} /></span>
          <div className="bb">
            <div className="flex items-center gap-1.5 mb-2 text-[13px] font-bold">
              <span className={`px-2 py-0.5 rounded-lg ${bg(x.previousLevel)}`}>{['', 'Chưa rõ', 'Đáng ngờ', 'Rất nguy hiểm'][x.previousLevel]}</span>
              <span className="text-ink-3">→</span>
              <span className={`px-2 py-0.5 rounded-lg ${bg(x.level)}`}>{x.label}</span>
            </div>
            <p className="text-[14.5px] leading-snug">{x.verdict}</p>
            {x.newSignals.length > 0 && (
              <ul className="flex flex-col gap-1.5 mt-2">
                {/* Several signals often rest on the same sentence: show each quote once with every signal it supports. */}
                {[...new Set(x.newSignals.map((s) => s.quote))].map((q) => (
                  <li key={q} className="text-[13.5px]">
                    <q className="block text-ink-2"><mark>{q}</mark></q>
                    <span className="block text-[12.5px] font-semibold mt-0.5">{x.newSignals.filter((s) => s.quote === q).map((s) => s.name).join(' · ')}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      );
    }
    case 'share':
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="happy" size={30} /></span>
          <div className="bb">
            <p className="mb-2">Tofu sẽ viết lại tin này thành ca ẩn danh (bỏ tên, số, link) để cảnh báo người khác. Bạn đồng ý chứ?</p>
            <ShareCase text={m.text} source="check" compact />
          </div>
        </div>
      );
    case 'result': {
      const r = m.result;
      const bg = r.level === 3 ? 'bg-danger text-white' : r.level === 2 ? 'bg-warn text-[#3D2800]' : 'bg-info text-white';
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood={r.level === 3 ? 'alert' : r.level === 2 ? 'think' : 'calm'} size={30} /></span>
          <div className="bb">
            <div className={`rounded-[14px] px-3.5 py-3 mb-2.5 ${bg}`}>
              <small className="block text-[12px] opacity-90">Mức rủi ro</small>
              <b className="block text-[20px] font-bold">{r.label}</b>
              <span className="text-[14px] font-semibold">{r.advice.headline}</span>
            </div>
            {r.verdict && <p className="text-[14.5px] leading-snug mb-2.5 mx-0.5 font-medium">{r.verdict}</p>}
            {r.signals.length > 0 && (
              <ul className="flex flex-col gap-2 mb-3 mx-0.5">
                {r.signals.slice(0, 3).map((s) => (
                  <li key={s.code} className="flex gap-2 items-start text-[14px] leading-snug">
                    <span className={`pts ${s.group} !min-w-10 !h-[22px] !text-[11px] mt-0.5`}>{PTS[s.group]}</span>
                    <span className="min-w-0">{s.name}{s.quote && s.source !== 'rule' && <q className="block text-[13px] text-ink-2 mt-0.5"><mark>{s.quote.length > 90 ? s.quote.slice(0, 90) + '…' : s.quote}</mark></q>}</span>
                  </li>
                ))}
              </ul>
            )}
            {r.sources.length > 0 && <div className="mb-2.5"><SourceList sources={r.sources} compact /></div>}
            {r.seen > 0 && <p className="text-[12.5px] text-ink-2 mb-2">{r.seen} người dùng đã kể gặp chiêu này trong 30 ngày qua</p>}
            <button className="h-10 rounded-xl bg-brand-soft text-brand-ink font-semibold text-[14px] w-full" onClick={() => onDetail(r)}>Xem chi tiết</button>
          </div>
        </div>
      );
    }
  }
}
