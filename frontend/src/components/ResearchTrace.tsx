import { Ban, Bot, Brain, ChevronDown, CircleCheck, CircleX, Clapperboard, CodeXml, Database, FilePen, Funnel, Globe, ListChecks, LoaderCircle, MessageSquareText, Newspaper, Play, Search, ShieldCheck, Wrench } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import type { ResearchRun, TraceItem, TraceStep } from '../api';

/** Who acted in a step: Claude (the model's own choice) or our code (fixed rules the model cannot change). */
const AI_KINDS = new Set(['think', 'say', 'search', 'code', 'fetch', 'save']);

const ICON: Record<string, { icon: ReactNode; cls: string }> = {
  guard: { icon: <ShieldCheck size={15} />, cls: 'bg-info-soft text-info' },
  context: { icon: <Database size={15} />, cls: 'bg-info-soft text-info' },
  think: { icon: <Brain size={15} />, cls: 'bg-brand-soft text-brand-ink' },
  say: { icon: <MessageSquareText size={15} />, cls: 'bg-brand-soft text-brand-ink' },
  search: { icon: <Search size={15} />, cls: 'bg-brand text-white' },
  code: { icon: <CodeXml size={15} />, cls: 'bg-brand text-white' },
  fetch: { icon: <Globe size={15} />, cls: 'bg-brand text-white' },
  save: { icon: <ListChecks size={15} />, cls: 'bg-brand text-white' },
  blocked: { icon: <Ban size={15} />, cls: 'bg-danger-soft text-danger' },
  filter: { icon: <Funnel size={15} />, cls: 'bg-info-soft text-info' },
  draft: { icon: <FilePen size={15} />, cls: 'bg-warn-soft text-warn-ink' },
  feed: { icon: <Clapperboard size={15} />, cls: 'bg-info-soft text-info' },
  done: { icon: <CircleCheck size={15} />, cls: 'bg-done text-white' },
  error: { icon: <CircleX size={15} />, cls: 'bg-danger text-white' },
};

const secs = (ms: number) => (ms < 1000 ? '0s' : ms < 60000 ? `${Math.round(ms / 1000)}s` : `${Math.floor(ms / 60000)}m${String(Math.round((ms % 60000) / 1000)).padStart(2, '0')}`);
const host = (u?: string | null) => { try { return u ? new URL(u).host.replace(/^www\./, '') : ''; } catch { return ''; } };

export function parseTrace(r: ResearchRun): TraceStep[] {
  if (!r.trace) return [];
  try { return JSON.parse(r.trace) as TraceStep[]; } catch { return []; }
}

/** How the research agent is put together, left to right. Shown once above the runs. */
export function AgentFlow() {
  const parts: [ReactNode, string, boolean][] = [
    [<ShieldCheck size={14} />, 'Quyền', false],
    [<Database size={14} />, 'Đọc kho', false],
    [<Brain size={14} />, 'Claude nghĩ', true],
    [<Search size={14} />, 'web_search', true],
    [<ListChecks size={14} />, 'luu_ket_qua', true],
    [<Funnel size={14} />, 'Lọc', false],
    [<FilePen size={14} />, 'Thẻ nháp', false],
    [<CircleCheck size={14} />, 'Người duyệt', false],
  ];
  return (
    <div className="flex flex-wrap items-center gap-1 text-[12px] font-semibold">
      {parts.map(([icon, label, ai], i) => (
        <span key={label} className="inline-flex items-center gap-1">
          {i > 0 && <span className="text-ink-3">›</span>}
          <span className={`inline-flex items-center gap-1 h-7 px-2 rounded-lg ${ai ? 'bg-brand-soft text-brand-ink' : 'bg-bg text-ink-2'}`}>{icon}{label}</span>
        </span>
      ))}
      <span className="w-full flex gap-3 mt-1.5 text-[11.5px] font-normal text-ink-3">
        <span className="inline-flex items-center gap-1"><i className="w-2.5 h-2.5 rounded-sm bg-brand-soft" />Claude tự chọn</span>
        <span className="inline-flex items-center gap-1"><i className="w-2.5 h-2.5 rounded-sm bg-bg ring-1 ring-line" />Code cố định</span>
      </span>
    </div>
  );
}

/** One research run: a summary row; tapped open, every step with what the agent thought and which tool it used. */
export function ResearchRunCard({ run, open, onToggle }: { run: ResearchRun; open: boolean; onToggle: () => void }) {
  const steps = parseTrace(run);
  const running = run.status === 'RUNNING';
  const total = (run.finishedAt ? new Date(run.finishedAt).getTime() : Date.now()) - new Date(run.startedAt).getTime();
  const count = (k: string) => steps.filter((s) => s.kind === k).length;
  const results = steps.filter((s) => s.kind === 'search').reduce((n, s) => n + (parseInt(s.text ?? '') || 0), 0);
  const stats: [ReactNode, string][] = [
    [<Search size={13} />, `${count('search')} lượt tìm`],
    [<Globe size={13} />, `${results} kết quả`],
    [<Brain size={13} />, `${count('think')} suy nghĩ`],
    [<ListChecks size={13} />, `${run.found} chọn`],
    [<FilePen size={13} />, `${run.drafted} nháp`],
  ];
  const tag = run.status === 'DONE' ? 'tag-ok' : run.status === 'FAILED' ? 'tag-hot' : 'tag-g';
  return (
    <div className="card !p-0 overflow-hidden">
      <button className="w-full flex items-center gap-3 p-4 text-left bg-transparent border-0" onClick={onToggle} aria-expanded={open}>
        <span className={`tag ${tag}`}>{running && <LoaderCircle size={12} className="spin mr-1" />}{run.status}</span>
        <span className="flex-1 min-w-0">
          <b className="block text-[14px] tabular">{new Date(run.startedAt).toLocaleString('vi-VN')}</b>
          <small className="text-[12.5px] text-ink-2">{run.drafted} nháp / {run.found} bài · {secs(total)}{run.triggerBy === 'admin' ? ' · bấm tay' : ' · 6h sáng'}</small>
        </span>
        <ChevronDown size={18} className={`text-ink-3 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>
      {open && (
        <div className="px-4 pb-4">
          {steps.length > 0 ? (
            <>
              <div className="flex flex-wrap gap-1.5 mb-3">
                {stats.map(([icon, label]) => <span key={label} className="inline-flex items-center gap-1 h-6 px-2 rounded-md bg-bg text-[12px] text-ink-2 font-semibold tabular">{icon}{label}</span>)}
              </div>
              <ol className="relative">
                {steps.map((s, i) => <Step key={i} s={s} last={i === steps.length - 1} live={running && s.ms == null} />)}
              </ol>
            </>
          ) : (
            <p className="text-[12.5px] text-ink-2 whitespace-pre-line">{run.note ?? (running ? 'Đang chạy…' : 'Lượt này chạy trước khi có nhật ký từng bước.')}</p>
          )}
        </div>
      )}
    </div>
  );
}

function Step({ s, last, live }: { s: TraceStep; last: boolean; live: boolean }) {
  if (s.kind === 'turn') {
    return (
      <li className="flex items-start gap-2 my-2 pl-1 leading-snug text-[11.5px] font-semibold text-ink-3 live-in">
        {live ? <LoaderCircle size={14} className="spin text-brand" /> : <Bot size={14} />}
        <span className="flex-1 min-w-0">{s.title}{live ? ' đang làm việc…' : ` · ${s.text ?? ''}`}</span>
        {s.ms != null && <span className="tabular">{secs(s.ms)}</span>}
      </li>
    );
  }
  const look = ICON[s.kind] ?? ICON.say;
  const ai = AI_KINDS.has(s.kind);
  return (
    <li className="relative flex gap-2.5 pb-3 live-in">
      {!last && <span className="absolute left-[13px] top-7 bottom-0 w-px bg-line" />}
      <span className={`relative w-7 h-7 rounded-full grid place-items-center flex-none ${look.cls}`}>{live ? <LoaderCircle size={15} className="spin" /> : look.icon}</span>
      <div className="flex-1 min-w-0 pt-0.5">
        <div className="flex items-start gap-1.5">
          <span className="flex-1 min-w-0 text-[13.5px] font-semibold leading-snug break-words">
            {s.kind === 'search' ? <>“{s.title}”</> : s.title}
            {s.tool && <code className="ml-1.5 inline-flex items-center gap-1 text-[11px] font-mono font-normal text-brand-ink bg-brand-soft rounded px-1.5 py-px align-middle"><Wrench size={10} />{s.tool}</code>}
          </span>
          <span className={`flex-none text-[10.5px] font-bold rounded px-1 h-4 leading-4 ${ai ? 'bg-brand-soft text-brand-ink' : 'bg-bg text-ink-3'}`}>{ai ? 'AI' : 'CODE'}</span>
          <span className="flex-none text-[11px] text-ink-3 tabular w-9 text-right">+{secs(s.t)}</span>
        </div>
        <Body s={s} />
      </div>
    </li>
  );
}

function Body({ s }: { s: TraceStep }) {
  const [more, setMore] = useState(false);
  if (s.kind === 'think' || s.kind === 'say') {
    return (
      <button className={`mt-1 w-full text-left text-[12.5px] leading-relaxed rounded-xl px-3 py-2 border-0 whitespace-pre-line ${s.kind === 'think' ? 'bg-brand-soft/60 text-ink italic' : 'bg-bg text-ink-2'} ${more ? '' : 'line-clamp-4'}`} onClick={() => setMore(!more)}>
        {s.text}
      </button>
    );
  }
  if (s.kind === 'code') {
    return s.text ? <pre className={`mt-1 text-[11.5px] font-mono bg-ink text-white/90 rounded-lg px-2.5 py-2 whitespace-pre-wrap break-all ${more ? '' : 'max-h-24 overflow-hidden'}`} onClick={() => setMore(!more)}>{s.text}</pre> : null;
  }
  if (s.kind === 'done' || s.kind === 'error') {
    return s.text ? <p className={`mt-1 text-[12.5px] rounded-lg px-2.5 py-1.5 whitespace-pre-line ${s.kind === 'done' ? 'bg-[#ddf5e8] text-[#157347]' : 'bg-danger-soft text-danger'}`}>{s.text}</p> : null;
  }
  const items = s.items ?? [];
  const shown = more ? items : items.slice(0, s.kind === 'search' ? 4 : 6);
  return (
    <>
      {s.text && s.kind !== 'search' && <p className="mt-0.5 text-[12.5px] text-ink-2 whitespace-pre-line">{s.text}</p>}
      {s.kind === 'search' && s.text && <p className="mt-0.5 text-[12px] text-ink-3">{s.text}</p>}
      {shown.length > 0 && (
        <ul className="mt-1 flex flex-col gap-1">
          {shown.map((it, i) => <Item key={i} it={it} kind={s.kind} />)}
        </ul>
      )}
      {items.length > shown.length && <button className="mt-1 text-[12px] font-semibold text-brand bg-transparent border-0 p-0" onClick={() => setMore(true)}>+{items.length - shown.length} nữa</button>}
    </>
  );
}

function Item({ it, kind }: { it: TraceItem; kind: string }) {
  const mark = it.ok === true ? <CircleCheck size={13} className="text-done flex-none mt-0.5" />
    : it.ok === false ? <CircleX size={13} className="text-danger flex-none mt-0.5" />
    : kind === 'save' ? (it.note?.startsWith('Video') ? <Play size={13} className="text-brand flex-none mt-0.5" /> : <Newspaper size={13} className="text-brand flex-none mt-0.5" />)
    : <span className="w-[13px] text-center text-ink-3 flex-none leading-4">•</span>;
  const label = it.url ? <a href={it.url} target="_blank" rel="noreferrer noopener" className="text-ink underline decoration-line underline-offset-2">{it.label}</a> : it.label;
  if (kind === 'search') {
    return (
      <li className="flex items-start gap-1.5 text-[12.5px] leading-snug">
        <span className="flex-none text-[10.5px] font-semibold text-ink-2 bg-bg rounded px-1.5 h-4 leading-4 mt-px max-w-[110px] truncate">{host(it.url)}</span>
        <span className="min-w-0 break-words">{label}{it.note?.includes('·') && <span className="text-ink-3"> · {it.note.split(' · ').slice(1).join(' · ')}</span>}</span>
      </li>
    );
  }
  return (
    <li className="flex items-start gap-1.5 text-[12.5px] leading-snug">
      {mark}
      <span className="min-w-0 break-words">{label}{it.note && <span className="block text-[11.5px] text-ink-3">{it.note}</span>}</span>
    </li>
  );
}
