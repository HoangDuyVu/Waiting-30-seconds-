import { ArrowLeft, Check as CheckIcon, ChevronDown, ChevronRight, Landmark, Link2, Lock, Loader2, MoreHorizontal, Phone, Plus, RotateCcw, Users, Wrench, X } from 'lucide-react';
import { cloneElement, useEffect, useRef, useState } from 'react';
import { api, ApiError, readImage, type AgentStep, type CheckResult, type HistoryItem, type CheckStart, type ProbeQuestion, type ReactionResult, type ReactionTest, type ReportCandidate, type ReportLookup, type SavedReport } from '../api';
import { ago, loadChats, saveChat, type SavedChat } from '../chats';
import { Chips, Choices, Composer, reserve, shrink, typeMs, Typewriter } from '../components/Chat';
import { ReactionTests, SourceLine } from '../components/Evidence';
import { MoIcon } from '../components/MoIcon';
import { MyTofu } from '../components/Pet';
import { ReportOffer, ReportRows, ShareCase } from '../components/Report';
import { type Mood } from '../components/Tofu';
import { useApp } from '../store';

type Msg =
  | { id: number; from: 'sys'; text: string }
  /** "Rule-based fallback" note: reads the live AI mode, so it disappears once the server has AI. */
  | { id: number; from: 'aiNote' }
  /** What Tofu is doing right now, step by step, while a check runs. */
  | { id: number; from: 'live'; steps: AgentStep[]; current: AgentStep; startedAt: number }
  /** The saved recent chats, offered in a new chat to pick one up again. */
  | { id: number; from: 'recent'; chats: SavedChat[] }
  | { id: number; from: 'me'; text?: string; images?: string[] }
  | { id: number; from: 'bot'; text: string; mood?: Mood; sub?: string }
  /** The answers to a question of Tofu, right under it; `picked` once answered (a tapped option or typed words). */
  | { id: number; from: 'choices'; qid: string; options: string[]; picked?: string; typed?: boolean }
  | { id: number; from: 'typing'; label: string }
  | { id: number; from: 'steps'; steps: AgentStep[]; mode: string }
  | { id: number; from: 'result'; result: CheckResult }
  | { id: number; from: 'report'; items: SavedReport[] }
  | { id: number; from: 'lookup'; items: ReportLookup[] }
  | { id: number; from: 'offer'; items: ReportCandidate[] }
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

type Img = { base64: string; type: string; preview: string };
/** One check in progress: the agent's start, which question is open, and the answers so far (tapped or typed). */
type Flow = { start?: CheckStart; qi: number; answers: Record<string, string>; typed: Record<string, string>; result?: CheckResult; text?: string };
const DEFAULT_LIMITS = { maxChars: 1000, maxImages: 3, maxImageKb: 2048, maxTurns: 20 };
/** A chat session id (crypto.randomUUID needs https, so a plain fallback for phones on the LAN). */
const newChatId = () => (globalThis.crypto?.randomUUID?.() ?? `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`);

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
  /** Screenshots picked for the next message (at most `limits.maxImages`). */
  const [pending, setPending] = useState<Img[]>([]);
  const lim = me?.limits ?? DEFAULT_LIMITS;
  /** This chat session: Tofu remembers earlier messages of it, compressed; ↻ starts a new one. */
  const chatId = useRef<string>(newChatId());
  const flow = useRef<Flow>({ qi: 0, answers: {}, typed: {} });
  /** The question waiting for an answer: tap an option, or write one's own in the box. */
  const [askQ, setAskQ] = useState<ProbeQuestion | null>(null);
  /** True when the user came to report (the "Báo số lừa" shortcut): the next message is taken as a report. */
  const reportMode = useRef(false);
  /** Values found in the last risky message, offered as one-tap report chips. */
  const quick = useRef<ReportCandidate[]>([]);
  /** "Thử phản ứng": while on, the next message is the other person's reply to the test message copied last. */
  const [reacting, setReacting] = useState(false);
  /** The ⋯ menu: recent chats to continue and the check history. */
  const [menu, setMenu] = useState(false);
  const lastTest = useRef('');
  const threadRef = useRef<HTMLDivElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const taRef = useRef<HTMLTextAreaElement>(null);

  const push = (m: DistOmit<Msg, 'id'>) => setMsgs((ms) => [...ms, { ...m, id: seq++ } as Msg]);
  const dropTyping = () => setMsgs((ms) => ms.filter((m) => m.from !== 'typing' && m.from !== 'live'));
  /** Starts the live step list (in place of the typing bubble). */
  const startLive = (first: AgentStep) => setMsgs((ms) => [...ms.filter((m) => m.from !== 'typing' && m.from !== 'live'), { id: seq++, from: 'live', steps: [], current: first, startedAt: Date.now() }]);
  /** A new step arrived: the current one is done (unless it was only "thinking"), the new one becomes current. */
  const advanceLive = (s: AgentStep) => setMsgs((ms) => ms.map((m) => {
    if (m.from !== 'live') return m;
    const keep = m.current.tool !== 'think' && m.current.tool !== 'intake' && !(m.current.tool === 'start' && s.tool === 'start');
    return { ...m, steps: keep ? [...m.steps, m.current] : m.steps, current: s };
  }));

  /** The intent this chat was opened with; kept for the whole mount (dev StrictMode runs the mount effect twice). */
  const openedFor = useRef(useApp.getState().chatIntent);
  /** The saved chat to reopen (back from a result), read once per mount like [openedFor]. */
  const resumeFor = useRef(useApp.getState().chatResume);
  /** The demo transfer Tofu stepped in on, read once per mount like [openedFor]. */
  const transferFor = useRef(useApp.getState().transferDemo);

  function reset(intent: 'report' | 'transfer' | null = null) {
    const asReport = intent === 'report';
    flow.current = { qi: 0, answers: {}, typed: {} };
    chatId.current = newChatId();
    setPending([]);
    setReacting(false);
    quick.current = [];
    if (asReport) {
      reportMode.current = true;
      setMsgs([
        { id: seq++, from: 'bot', mood: 'calm', text: 'Gửi số, STK hoặc link của kẻ lừa. Dán cả đoạn chat cũng được.', sub: 'Lưu vào kho chung · hoàn tác được' },
      ]);
      setChips([]);
      setMode('idle');
      return;
    }
    reportMode.current = false;
    // From the transfer demo: Tofu stepped in on a transfer and asks who wants the money.
    const t = intent === 'transfer' ? transferFor.current : null;
    if (t) {
      setMsgs([
        { id: seq++, from: 'sys', text: 'Từ màn hình chuyển tiền · bản demo' },
        { id: seq++, from: 'bot', mood: 'alert', text: `Bạn sắp chuyển ${t.amount.toLocaleString('vi-VN')}đ cho ${t.name}.`, sub: t.reasons.join(' · ') },
        { id: seq++, from: 'bot', mood: 'calm', text: 'Ai nhờ bạn chuyển? Dán tin nhắn hoặc gửi ảnh chụp, Tofu xem giúp.' },
      ]);
      setChips(SAMPLES.map((s) => s.label));
      setMode('idle');
      return;
    }
    const name = me && !me.user.guest ? me.user.name.trim() : '';
    const recent = me ? loadChats(me.user.id) : [];
    setMsgs([
      { id: seq++, from: 'sys', text: 'Chat chỉ lưu trên máy bạn' },
      { id: seq++, from: 'aiNote' },
      { id: seq++, from: 'bot', mood: 'happy', text: `Chào ${name || 'bạn'}! Dán tin nhắn đáng ngờ hoặc gửi ảnh chụp, Tofu xem giúp nhé.` },
      ...(recent.length ? [{ id: seq++, from: 'recent' as const, chats: recent }] : []),
    ]);
    setChips(SAMPLES.map((s) => s.label));
    setMode('idle');
  }
  /** Reopens a saved chat as it was (no typing effect) and continues the same session, so Tofu keeps its notes. */
  function resume(c: SavedChat) {
    flow.current = { qi: 0, answers: {}, typed: {} };
    chatId.current = c.id;
    setPending([]);
    setReacting(false);
    quick.current = [];
    reportMode.current = false;
    const restored = (c.msgs as Msg[]).map((m) => { const id = seq++; restoredIds.add(id); return { ...m, id } as Msg; });
    setMsgs([...restored, { id: seq++, from: 'sys', text: RESUMED }]);
    // A check that was waiting for an answer: offer the same question's answers again.
    const f = c.flow as Flow | undefined;
    const q = f?.start?.questions[f.qi];
    if (f && q) {
      flow.current = { ...f, typed: f.typed ?? {} };
      if (!restored.some((m) => m.from === 'choices' && m.qid === q.id && !m.picked)) setMsgs((ms) => [...ms, { id: seq++, from: 'choices', qid: q.id, options: q.options.map((o) => o.label) }]);
      setMode('ask');
      setAskQ(q);
      setChips([]);
      return;
    }
    setChips([]);
    setMode('idle');
    setTimeout(() => taRef.current?.focus(), 50);
  }

  // Keep this chat on the device (the two latest), once the user has said something. Not while Tofu is working.
  useEffect(() => {
    if (!me || !msgs.some((m) => m.from === 'me') || msgs.some((m) => m.from === 'live' || m.from === 'typing')) return;
    const kept = msgs
      .filter((m) => m.from !== 'recent' && !(m.from === 'sys' && m.text === RESUMED))
      .map((m) => (m.from === 'me' && m.images ? { ...m, images: undefined, text: `[${m.images.length} ảnh]${m.text ? ' ' + m.text : ''}` } : m));
    const results = msgs.flatMap((m) => (m.from === 'result' ? [m.result] : []));
    const last = results[results.length - 1];
    const first = msgs.find((m) => m.from === 'me');
    const title = last?.cards[0]?.title ?? (first?.from === 'me' && first.text ? first.text.slice(0, 60) : 'Ảnh chụp màn hình');
    saveChat(me.user.id, { id: chatId.current, title, level: last?.level ?? 0, at: Date.now(), msgs: kept, flow: mode === 'ask' ? flow.current : undefined });
  }, [msgs, me, mode]);

  useEffect(() => {
    const saved = resumeFor.current && me ? loadChats(me.user.id).find((c) => c.id === resumeFor.current) : undefined;
    useApp.getState().setChatResume(null);
    if (saved) resume(saved);
    else reset(openedFor.current);
    refreshMe(); // the AI mode may have changed since the app loaded
    useApp.getState().setChatIntent(null);
    useApp.getState().setTransferDemo(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  useEffect(() => { threadRef.current?.scrollTo({ top: threadRef.current.scrollHeight, behavior: 'smooth' }); }, [msgs, chips]);

  async function send(payload: { text: string; images?: Img[] }) {
    if (mode === 'busy') return;
    if (mode === 'ask') { answer(null, payload.text); return; }
    const imgs = payload.images ?? [];
    setChips([]);
    setText('');
    setPending([]);
    shrink(taRef.current); // back to one line after a long paste
    push(imgs.length ? { from: 'me', images: imgs.map((i) => i.preview), text: payload.text || undefined } : { from: 'me', text: payload.text });
    setMode('busy');
    if (reacting && flow.current.start && !imgs.length) push({ from: 'typing', label: 'Đang đọc phản ứng của họ' });
    else startLive(imgs.length ? { tool: 'start', label: imgs.length > 1 ? `Đang đọc ${imgs.length} ảnh` : 'Đang đọc ảnh chụp màn hình', detail: null } : { tool: 'intake', label: 'Đang hiểu bạn muốn kiểm tra hay báo số', detail: null });
    if (reacting && flow.current.start && !imgs.length) {
      try {
        const res = await api.reaction(flow.current.start.checkId, lastTest.current, payload.text);
        dropTyping();
        push({ from: 'reaction', res });
        setChips(['Thử câu khác', 'Tin khác']);
      } catch (e) {
        dropTyping();
        push({ from: 'bot', mood: 'think', text: e instanceof ApiError ? e.message : 'Tofu chưa đọc được, thử lại nhé' });
        if (e instanceof ApiError && e.code === 'session_full') setChips(['Phiên mới']);
      }
      setReacting(false);
      setMode('done');
      return;
    }
    // A message that reports a scammer ("báo giúp số này lừa mình...") is saved by the report agent, not checked.
    if (!imgs.length && payload.text) {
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
      const start = await api.check({ text: payload.text, images: imgs.map((i) => ({ data: i.base64, type: i.type })), sessionId: chatId.current }, (s) => {
        if (s.tool !== 'think') steps.push(s);
        advanceLive(s);
      });
      dropTyping();
      // "Is this number a scam?": the community reports, at once. No probe questions: there is no message to read.
      if (start.lookups?.length) {
        const hit = start.lookups.some((l) => l.reports > 0);
        push({ from: 'bot', mood: hit ? 'alert' : 'calm', text: hit ? 'Cẩn thận! Cộng đồng đã báo cáo lừa đảo.' : 'Chưa ai báo cáo trong kho cộng đồng.' });
        push({ from: 'lookup', items: start.lookups });
        quick.current = start.lookups.filter((l) => l.kind !== 'LINK').map((l) => ({ kind: l.kind as ReportCandidate['kind'], value: l.value, bank: null, total: l.reports }));
        setMode('done');
        setChips([...quick.current.map(chipFor), 'Tin khác']);
        return;
      }
      // A greeting, a random photo, spam: Tofu says so and asks for a message, with nothing to answer.
      if (start.offTopic) {
        if (steps.length) push({ from: 'steps', steps, mode: start.mode });
        push({ from: 'bot', mood: 'think', text: start.offTopic.reply });
        setMode('idle');
        setChips(SAMPLES.map((s) => s.label));
        refreshMe();
        return;
      }
      flow.current = { start, qi: 0, answers: {}, typed: {}, text: payload.text };
      push({ from: 'steps', steps, mode: start.mode });
      const ss = start.session;
      // Earlier messages of this session reach the AI only as a short compressed note.
      if (ss && ss.remembered > 0) push({ from: 'sys', text: `Tofu nhớ ${ss.remembered} tin trước${ss.compressed ? `, đã nén ${ss.compressed}` : ''} · còn ${ss.maxTurns - ss.turns} tin trong phiên` });
      // Questions answered earlier in this chat are not asked again; their answers still count.
      if (start.reused) push({ from: 'sys', text: `Không hỏi lại ${start.reused} câu bạn đã trả lời` });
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
      } else if (e instanceof ApiError && e.code === 'session_full') {
        setMode('done');
        setChips(['Phiên mới']);
      } else {
        setMode('idle');
        setChips(SAMPLES.map((s) => s.label));
      }
    }
  }

  function ask(q: ProbeQuestion, i: number, total: number) {
    setMode('ask');
    push({ from: 'bot', mood: 'calm', text: q.text, sub: `Câu ${i + 1}/${total} · ${q.why}` });
    push({ from: 'choices', qid: q.id, options: q.options.map((o) => o.label) });
    setChips([]);
    setAskQ(q);
  }

  /** Answers the open question with a tapped option (`label`) or, when `label` is null, the user's own words. */
  function answer(label: string | null, own = '') {
    const f = flow.current;
    const q = f.start?.questions[f.qi];
    if (!q) return;
    if (label) {
      f.answers[q.id] = q.options.find((o) => o.label === label)!.id;
    } else {
      if (!own.trim()) return;
      f.typed[q.id] = own.trim();
      setText('');
      shrink(taRef.current);
    }
    // The answer stays in the question's card, like a question card in a chat with Claude.
    const picked = label ?? own.trim();
    setMsgs((ms) => ms.map((m) => (m.from === 'choices' && m.qid === q.id && !m.picked ? { ...m, picked, typed: !label } : m)));
    setAskQ(null);
    f.qi++;
    if (f.qi < f.start!.questions.length) setTimeout(() => ask(f.start!.questions[f.qi]!, f.qi, f.start!.questions.length), 350);
    else setTimeout(finish, 300);
  }

  async function finish() {
    setMode('busy');
    setChips([]);
    push({ from: 'typing', label: 'Đang tính điểm' });
    try {
      const r = await api.answer(flow.current.start!.checkId, flow.current.answers, flow.current.typed);
      flow.current.result = r;
      dropTyping();
      push({ from: 'result', result: r });
      if (r.tests.length) push({ from: 'tests', tests: r.tests, note: r.testNote });
      setMode('done');
      loadPet(); // a finished check gives Tofu a few points
      const base = r.level === 3 ? ['Báo người thân', 'Tôi lỡ chuyển rồi', 'Chia sẻ ẩn danh', 'Tin khác'] : ['Hỏi người thân', 'Chia sẻ ẩn danh', 'Tin khác'];
      setChips(base);
      // Risky message: offer to add the numbers, accounts and links in it (typed, or read from the screenshot) to the
      // shared warning store. Offline extraction, no tokens; nothing is saved until the user taps.
      const said = flow.current.text || flow.current.start?.transcript || '';
      if (r.level >= 2 && said) {
        api.reportExtract(said, false).then((x) => {
          if (x.items.length) push({ from: 'offer', items: x.items.slice(0, 4) });
        }).catch(() => {});
      }
    } catch (e) {
      dropTyping();
      push({ from: 'bot', mood: 'think', text: e instanceof ApiError ? e.message : 'Tofu gặp lỗi, thử lại nhé' });
      setMode('idle');
    }
  }

  async function onChip(label: string) {
    if (label === 'Phiên mới') { reset(); return; }
    if (mode === 'idle') {
      const s = SAMPLES.find((x) => x.label === label);
      if (s) send({ text: s.text });
      return;
    }
    if (mode === 'limit') { useApp.getState().signOut(); return; }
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

  /** Adds picked screenshots to the next message, up to the per-message limit; the user sends them with the text. */
  async function onFiles(files: FileList | null) {
    if (!files?.length) return;
    const room = lim.maxImages - pending.length;
    if (files.length > room) notify(`Tối đa ${lim.maxImages} ảnh mỗi lần gửi`);
    const picked: Img[] = [];
    for (const f of Array.from(files).slice(0, Math.max(0, room))) {
      try {
        const img = await readImage(f);
        if (img.base64.length > lim.maxImageKb * 1024 * 4 / 3) { notify('Ảnh quá lớn, chọn ảnh khác nhé'); continue; }
        picked.push(img);
      } catch {
        notify('Không đọc được ảnh');
      }
    }
    if (picked.length) setPending((p) => [...p, ...picked].slice(0, lim.maxImages));
  }
  const canSend = mode === 'ask' ? text.trim().length > 0 : (text.trim().length > 0 || pending.length > 0) && mode !== 'busy';
  const submit = () => { if (canSend) send({ text: text.trim(), images: pending }); };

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
        <button className="iconbtn flat" aria-label="Chat gần đây và lịch sử" onClick={() => { setMenu(true); refreshMe(); }}><MoreHorizontal size={22} /></button>
      </div>

      {menu && me && (
        <ChatMenu
          userId={me.user.id}
          current={chatId.current}
          history={me.history}
          onClose={() => setMenu(false)}
          onNew={() => { setMenu(false); reset(); }}
          onResume={(c) => { setMenu(false); if (c.id !== chatId.current) resume(c); }}
          onResult={(r) => { setMenu(false); setResult(r); useApp.getState().setChatResume(chatId.current); go('result'); }}
        />
      )}

      <div className="thread" ref={threadRef}>
        {msgs.map((m) => (
          <Bubble
            key={m.id}
            m={m}
            onDetail={(r) => { setResult(r); useApp.getState().setChatResume(chatId.current); go('result'); }}
            onResume={resume}
            openQ={mode === 'ask' ? askQ?.id : undefined}
            maxChars={lim.maxChars}
            onAnswer={answer}
            onTestCopied={(say) => { lastTest.current = say; }}
            onReplied={() => {
              setReacting(true);
              setChips([]);
              push({ from: 'bot', mood: 'calm', text: 'Dán câu trả lời của họ vào đây.' });
              setTimeout(() => taRef.current?.focus(), 50);
            }}
          />
        ))}
      </div>

      {chips.length > 0 && <Chips key={chips.join('|')} chips={chips} onChip={onChip} />}

      {pending.length > 0 && (
        <div className="attach">
          {pending.map((p, i) => (
            <div key={i} className="att">
              <img src={p.preview} alt={`Ảnh ${i + 1}`} />
              <button aria-label={`Bỏ ảnh ${i + 1}`} onClick={() => setPending((ps) => ps.filter((_, j) => j !== i))}><X size={14} strokeWidth={3} /></button>
            </div>
          ))}
          <small>{pending.length}/{lim.maxImages} ảnh</small>
        </div>
      )}

      <Composer
        ref={taRef}
        value={text}
        onChange={setText}
        onSubmit={submit}
        canSend={canSend}
        maxChars={lim.maxChars}
        placeholder={askQ ? 'Hoặc tự trả lời ở đây…' : reacting ? 'Dán câu trả lời của họ…' : reportMode.current ? 'Số, STK hoặc link lừa…' : 'Dán tin nhắn hoặc số lừa…'}
        left={
          <>
            <button className="w-11 h-11 grid place-items-center flex-none disabled:opacity-40" aria-label="Thêm ảnh chụp màn hình" onClick={() => fileRef.current?.click()} disabled={mode === 'busy' || mode === 'ask' || reacting || pending.length >= lim.maxImages}>
              <MoIcon name="image" size={30} />
            </button>
            <input ref={fileRef} type="file" accept="image/jpeg,image/png,image/webp,image/gif" multiple hidden onChange={(e) => { onFiles(e.target.files); e.target.value = ''; }} />
          </>
        }
      />
    </section>
  );
}

function Bubble({ m, onDetail, onTestCopied, onReplied, onResume, openQ, maxChars, onAnswer }: {
  m: Msg; onDetail: (r: CheckResult) => void; onTestCopied: (say: string) => void; onReplied: () => void; onResume: (c: SavedChat) => void;
  openQ?: string; maxChars: number; onAnswer: (label: string | null, own?: string) => void;
}) {
  const [open, setOpen] = useState(false);
  // Tofu's bubbles come in one after another, each after the previous one finished typing.
  const [delay] = useState(() => slotFor(m));
  const instant = restoredIds.has(m.id);
  const el = body();
  if (!el || !delay) return el;
  const p = el.props as { className?: string; style?: React.CSSProperties };
  return cloneElement(el as React.ReactElement<{ className?: string; style?: React.CSSProperties }>, { className: `${p.className ?? ''} live-in`, style: { ...p.style, animationDelay: `${delay}ms` } });

  function body(): React.ReactElement | null {
  switch (m.from) {
    case 'sys':
      return <div className="self-center flex gap-1.5 items-center text-[12.5px] text-ink-3 px-2.5"><Lock size={13} />{m.text}</div>;
    case 'me':
      return <div className="msg me">{m.images && <div className={`imgs n${m.images.length}`}>{m.images.map((src, i) => <img key={i} src={src} alt={`Ảnh ${i + 1} bạn gửi`} />)}</div>}{m.text && <div className="bb">{m.text}</div>}</div>;
    case 'bot':
      return (
        <div className="msg bot">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood={m.mood ?? 'calm'} size={30} /></span>
          <div className="bb"><Typewriter text={m.text} delay={delay} instant={instant} after={m.sub && <span className="block text-[12px] text-ink-3 mt-1 live-in">{m.sub}</span>} /></div>
        </div>
      );
    case 'aiNote':
      return <AiNote />;
    case 'choices':
      return <Choices options={m.options} picked={m.picked} typed={m.typed} active={openQ === m.qid} maxChars={maxChars} onPick={(l) => onAnswer(l)} onOwn={(t) => onAnswer(null, t)} />;
    case 'recent':
      return (
        <div className="ml-10 self-stretch flex flex-col gap-1.5">
          <small className="text-[12px] font-semibold text-ink-3 px-1">Tiếp tục chat gần đây</small>
          {m.chats.map((c) => (
            <button key={c.id} className="flex items-center gap-2.5 bg-surface rounded-xl px-3 py-2.5 text-left shadow-[inset_0_0_0_1.5px_var(--color-line)]" onClick={() => onResume(c)}>
              <span className={`w-2.5 h-2.5 rounded-full flex-none ${['bg-ink-3', 'bg-info', 'bg-warn', 'bg-danger'][c.level] ?? 'bg-ink-3'}`} />
              <span className="flex-1 min-w-0 truncate text-[14px] font-semibold">{c.title}</span>
              <small className="text-[12px] text-ink-3 flex-none">{ago(c.at)}</small>
              <ChevronRight size={16} className="text-ink-3 flex-none" />
            </button>
          ))}
        </div>
      );
    case 'live':
      return <LiveSteps m={m} />;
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
    case 'lookup': {
      const hit = m.items.some((l) => l.reports > 0);
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood={hit ? 'alert' : 'calm'} size={30} /></span>
          <div className="bb flex flex-col gap-2">
            {m.items.map((l) => {
              const Icon = KIND_ICON[l.kind] ?? Phone;
              return (
                <div key={l.kind + l.value} className="flex items-start gap-2.5">
                  <span className={`w-8 h-8 rounded-full grid place-items-center flex-none ${l.reports > 0 ? 'bg-[#fde2e7] text-danger' : 'bg-bg text-ink-2'}`}><Icon size={16} /></span>
                  <span className="min-w-0 text-[14px] leading-snug">
                    <b className="block tabular break-words">{l.value}</b>
                    {l.reports > 0
                      ? <span className="text-danger font-semibold">{l.reports} người đã báo cáo lừa đảo{l.lastReported ? ` · gần nhất ${new Date(l.lastReported).toLocaleDateString('vi-VN')}` : ''}</span>
                      : <span className="text-ink-2">Chưa ai báo cáo</span>}
                  </span>
                </div>
              );
            })}
            <p className="text-[13px] text-ink-2 leading-snug">{hit ? 'Đừng chuyển tiền hay đọc mã OTP cho số này.' : 'Chưa có báo cáo chưa chắc là an toàn. Họ nhắn gì thì dán cả tin nhắn, Tofu xem kỹ giúp.'}</p>
          </div>
        </div>
      );
    }
    case 'offer':
      return (
        <div className="msg bot wide">
          <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="calm" size={30} /></span>
          <div className="bb"><ReportOffer items={m.items} /></div>
        </div>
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
            <b className="block text-[14.5px] mb-1">Thử phản ứng</b>
            <ReactionTests tests={m.tests.slice(0, 2)} note={m.note} onCopied={onTestCopied} onReplied={onReplied} short />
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
              {x.previousLevel === x.level ? (
                <span className={`px-2 py-0.5 rounded-lg ${bg(x.level)}`}>Vẫn: {x.label}</span>
              ) : (
                <>
                  <span className={`px-2 py-0.5 rounded-lg ${bg(x.previousLevel)}`}>{['', 'Chưa rõ', 'Đáng ngờ', 'Rất nguy hiểm'][x.previousLevel]}</span>
                  <span className="text-ink-3">→</span>
                  <span className={`px-2 py-0.5 rounded-lg ${bg(x.level)}`}>{x.label}</span>
                </>
              )}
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
            {r.verdict && <p className="text-[14.5px] leading-snug mb-2 mx-0.5 font-medium"><Typewriter text={r.verdict} delay={delay + 200} instant={instant} /></p>}
            {r.signals.length > 0 && (
              <ul className="flex flex-col gap-2 mb-3 mx-0.5">
                {/* The two main signals; a quote already shown for the first one is not repeated. */}
                {r.signals.slice(0, 2).map((s, i, arr) => (
                  <li key={s.code} className="flex gap-2 items-start text-[14px] leading-snug">
                    <span className={`pts ${s.group} !min-w-10 !h-[22px] !text-[11px] mt-0.5`}>{PTS[s.group]}</span>
                    <span className="min-w-0">{s.name}{s.quote && s.source !== 'rule' && (i === 0 || s.quote !== arr[0]!.quote) && <q className="block text-[13px] text-ink-2 mt-0.5"><mark>{s.quote.length > 60 ? s.quote.slice(0, 60) + '…' : s.quote}</mark></q>}</span>
                  </li>
                ))}
              </ul>
            )}
            {(r.cards[0] || r.sources.length > 0) && (
              <SourceLine title={r.cards[0]?.title} source={r.sources[0]} />
            )}
            <Community r={r} />
            <button className="h-10 rounded-xl bg-brand-soft text-brand-ink font-semibold text-[14px] w-full" onClick={() => onDetail(r)}>Xem chi tiết</button>
          </div>
        </div>
      );
    }
  }
  }
}

const KIND_ICON: Record<string, typeof Phone> = { PHONE: Phone, ACCOUNT: Landmark, LINK: Link2 };

/**
 * What other users already know: how many met the same scam lately, and for each number, account or link in the
 * message how many people reported it (looked up by code for every value, not only the ones the agent checked).
 */
function Community({ r }: { r: CheckResult }) {
  const reports = r.reports.slice(0, 3);
  if (!r.seen && !reports.length) return null;
  return (
    <div className="mb-2.5 rounded-xl bg-bg px-3 py-2.5 flex flex-col gap-1.5 text-[13px] leading-snug">
      {r.seen > 0 && (
        <div className="flex items-center gap-2"><Users size={15} className="text-brand flex-none" /><span><b className="tabular">{r.seen} người</b> gặp chiêu này trong 30 ngày</span></div>
      )}
      {reports.map((h) => {
        const Icon = KIND_ICON[h.kind] ?? Phone;
        return (
          <div key={h.kind + h.value} className="flex items-start gap-2">
            <Icon size={15} className={`flex-none mt-px ${h.reports > 0 ? 'text-danger' : 'text-ink-3'}`} />
            <span className="min-w-0 break-words"><b className="tabular">{h.value}</b>{' · '}
              {h.reports > 0 ? <span className="text-danger font-semibold">{h.reports} người đã báo cáo lừa đảo</span> : <span className="text-ink-2">chưa ai báo cáo, chưa chắc an toàn</span>}
            </span>
          </div>
        );
      })}
    </div>
  );
}

function AiNote() {
  const rules = useApp((s) => s.me?.aiMode === 'rules');
  if (!rules) return null;
  return <div className="self-center flex gap-1.5 items-center text-[12.5px] text-ink-3 px-2.5"><Lock size={13} />Đang chạy bộ dò dự phòng (chưa bật AI)</div>;
}

/** Tools the agent calls; other steps (reading, thinking) are Tofu's own work. */
const isTool = (t: string) => !['start', 'think', 'intake', 'fallback'].includes(t);
const doneLabel = (l: string) => { const x = l.replace(/^Đang /, ''); return x.charAt(0).toUpperCase() + x.slice(1); };

/** The live view of a running check: finished steps ticked, the current one animated, plus a seconds counter. */
function LiveSteps({ m }: { m: Extract<Msg, { from: 'live' }> }) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const t = setInterval(() => setNow(Date.now()), 500); return () => clearInterval(t); }, []);
  const secs = Math.max(0, Math.floor((now - m.startedAt) / 1000));
  const tag = (t: string) => isTool(t) && <code className="ml-1.5 inline-flex items-center gap-1 text-[11px] font-mono text-brand-ink bg-brand-soft rounded px-1.5 py-px align-middle"><Wrench size={10} />{t}</code>;
  return (
    <div className="msg bot wide" aria-live="polite">
      <span className="w-8 h-8 grid place-items-center flex-none"><MyTofu mood="think" size={30} /></span>
      <div className="bb !py-2.5">
        <ol className="flex flex-col gap-1.5 text-[13.5px]">
          {m.steps.map((s, i) => (
            <li key={i} className="flex items-start gap-2 text-ink-2 live-in">
              <CheckIcon size={15} strokeWidth={3} className="text-done mt-0.5 flex-none" />
              <span className="min-w-0">{doneLabel(s.label)}{tag(s.tool)}{s.detail && <span className="block text-[12px] text-ink-3 truncate">{s.detail}</span>}</span>
            </li>
          ))}
          <li key={`c${m.steps.length}`} className="flex items-start gap-2 font-semibold live-in">
            <Loader2 size={15} className="text-brand mt-0.5 flex-none spin" />
            <span className="min-w-0">{m.current.label}{tag(m.current.tool)}<span className="dots ml-1.5"><i /><i /><i /></span>{m.current.detail && <span className="block text-[12px] font-normal text-ink-3 truncate">{m.current.detail}</span>}</span>
          </li>
        </ol>
        <small className="block mt-1.5 text-[11.5px] text-ink-3">{secs}s{m.steps.filter((s) => isTool(s.tool)).length > 0 ? ` · đã gọi ${m.steps.filter((s) => isTool(s.tool)).length} công cụ` : ''}</small>
      </div>
    </div>
  );
}

/* ---- Reveal queue: Tofu's replies appear one after another, typed out like a chat with Claude. ---- */
const REVEALED = new Set<Msg['from']>(['steps', 'result', 'report', 'tests', 'reaction', 'share', 'recent']);
/** Messages of a reopened chat: shown as they were, without the typing effect. */
const restoredIds = new Set<number>();
const RESUMED = 'Tiếp tục chat · Tofu vẫn nhớ các tin trước';

/** One booking per message, even when React runs the initializer twice (dev StrictMode). */
const slots = new Map<number, number>();
function slotFor(m: Msg): number {
  if (restoredIds.has(m.id)) return 0;
  if (!slots.has(m.id)) {
    const at = m.from === 'bot' ? reserve(typeMs(m.text) + 150) : REVEALED.has(m.from) ? reserve(250) : 0;
    slots.set(m.id, Date.now() + at);
  }
  return Math.max(0, slots.get(m.id)! - Date.now());
}

const DOT = ['bg-ink-3', 'bg-info', 'bg-warn', 'bg-danger'];

/** The ⋯ sheet: the two saved chats (tap to continue) and past checks (tap to see the result again). */
function ChatMenu({ userId, current, history, onClose, onNew, onResume, onResult }: {
  userId: string; current: string; history: HistoryItem[];
  onClose: () => void; onNew: () => void; onResume: (c: SavedChat) => void; onResult: (r: CheckResult) => void;
}) {
  const [chats] = useState(() => loadChats(userId));
  const [opening, setOpening] = useState<string | null>(null);
  const notify = useApp((s) => s.notify);
  const checks = history.filter((h) => h.kind === 'check');
  const open = (h: HistoryItem) => {
    setOpening(h.id);
    api.historyResult(h.id).then(onResult).catch((e) => notify(e instanceof ApiError ? e.message : 'Chưa mở được kết quả')).finally(() => setOpening(null));
  };
  return (
    <div className="absolute inset-0 z-30 bg-black/35 fade-in" onClick={onClose}>
      <div className="sheet" role="dialog" aria-label="Chat gần đây và lịch sử" onClick={(e) => e.stopPropagation()}>
        <div className="w-10 h-1 rounded-full bg-line mx-auto mb-3" />
        <button className="w-full flex items-center gap-3 h-12 px-3.5 rounded-2xl bg-brand-soft text-brand-ink font-bold text-[15px] mb-4" onClick={onNew}>
          <Plus size={20} />Chat mới
        </button>

        <h3 className="text-[13px] font-bold text-ink-3 uppercase tracking-wide mx-1 mb-1.5">Chat gần đây</h3>
        <div className="list mb-4">
          {chats.length ? chats.map((c) => (
            <button key={c.id} className="li w-full text-left" onClick={() => onResume(c)}>
              <span className={`w-2.5 h-2.5 rounded-full flex-none ${DOT[c.level] ?? DOT[0]}`} />
              <span className="flex-1 min-w-0"><h4 className="!mb-0 truncate">{c.title}</h4><small className="text-[12.5px] text-ink-3">{c.id === current ? 'Đang mở' : ago(c.at)}</small></span>
              <ChevronRight size={18} className="text-ink-3 flex-none" />
            </button>
          )) : <p className="py-3 text-center text-ink-3 text-[14px]">Chưa có chat nào</p>}
        </div>

        <h3 className="text-[13px] font-bold text-ink-3 uppercase tracking-wide mx-1 mb-1.5">Lịch sử kiểm tra</h3>
        <div className="list">
          {checks.length ? checks.map((h) => (
            <button key={h.id} className="li w-full text-left disabled:opacity-100" disabled={!h.hasResult || opening !== null} onClick={() => open(h)}>
              <span className={`w-2.5 h-2.5 rounded-full flex-none ${DOT[h.level] ?? DOT[0]}`} />
              <span className="flex-1 min-w-0"><h4 className="!mb-0 truncate">{h.title}</h4><small className="text-[12.5px] text-ink-3">{new Date(h.at).toLocaleDateString('vi-VN')}</small></span>
              {opening === h.id ? <Loader2 size={18} className="spin text-ink-3" /> : h.hasResult && <ChevronRight size={18} className="text-ink-3 flex-none" />}
            </button>
          )) : <p className="py-3 text-center text-ink-3 text-[14px]">Chưa có lượt kiểm tra</p>}
        </div>
        <p className="flex gap-1.5 items-center justify-center text-[12px] text-ink-3 mt-3"><Lock size={12} />Chat lưu trên máy bạn · lịch sử chỉ lưu kết quả</p>
      </div>
    </div>
  );
}
