import { PenLine, Send } from 'lucide-react';
import { forwardRef, useEffect, useRef, useState, type ReactNode } from 'react';
import { useApp } from '../store';

/* Shared pieces of the two chat screens (Tofu's chat and Diễn tập), so they look and feel the same. */

/* ---- Reveal queue: replies appear one after another, typed out. ---- */
export const reducedMotion = () => typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
/** Time to type a text: about 70 characters a second, never more than 2.2 s for a long one. */
export const typeMs = (t: string) => (reducedMotion() ? 0 : Math.min(2200, t.length * 14));
let busyUntil = 0;
/** Books the next free slot of `ms` and returns how long to wait before it starts. */
export function reserve(ms: number): number {
  if (reducedMotion()) return 0;
  const now = Date.now();
  const start = Math.max(now, busyUntil);
  busyUntil = start + ms;
  return start - now;
}
/** How long until everything booked so far has been shown. */
export const waitLeft = () => Math.max(0, busyUntil - Date.now());

/** Types `text` out after `delay` ms, keeping the chat scrolled to the bottom; `after` shows once it is done. */
export function Typewriter({ text, delay = 0, after, instant }: { text: string; delay?: number; after?: ReactNode; instant?: boolean }) {
  const total = instant ? 0 : typeMs(text);
  const [n, setN] = useState(total ? 0 : text.length);
  const ref = useRef<HTMLSpanElement>(null);
  useEffect(() => {
    if (!total) return;
    const step = Math.max(1, Math.ceil(text.length / (total / 16)));
    let timer: ReturnType<typeof setInterval> | undefined;
    const start = setTimeout(() => {
      timer = setInterval(() => {
        setN((x) => {
          const next = Math.min(text.length, x + step);
          if (next >= text.length) clearInterval(timer);
          return next;
        });
        const thread = ref.current?.closest('.thread');
        if (thread) thread.scrollTop = thread.scrollHeight;
      }, 16);
    }, delay);
    return () => { clearTimeout(start); clearInterval(timer); };
  }, [text, delay, total]);
  const done = n >= text.length;
  return <span ref={ref}>{text.slice(0, n)}{!done && <span className="caret" />}{done && after}</span>;
}

/** Quick replies, shown once the replies before them have finished typing. */
export function Chips({ chips, onChip }: { chips: string[]; onChip: (c: string) => void }) {
  const [delay] = useState(waitLeft);
  return <div className="quick live-in" style={{ animationDelay: `${delay}ms` }}>{chips.map((c) => <button key={c} className="qr" onClick={() => onChip(c)}>{c}</button>)}</div>;
}

/**
 * A multiple-choice answer: one row per option (A, B, C…) plus "Khác" to write an answer in one's own words in the
 * box below. Shown once the question has finished typing.
 */
export function Choices({ options, onPick, onOther }: { options: string[]; onPick: (label: string) => void; onOther: () => void }) {
  const [delay] = useState(waitLeft);
  return (
    <div className="choices live-in" style={{ animationDelay: `${delay}ms` }} role="group" aria-label="Chọn câu trả lời">
      {options.map((o, i) => (
        <button key={o} className="choice" onClick={() => onPick(o)}>
          <span className="key">{String.fromCharCode(65 + i)}</span>
          <span className="flex-1 min-w-0">{o}</span>
        </button>
      ))}
      <button className="choice other" onClick={onOther}>
        <span className="key"><PenLine size={14} strokeWidth={2.5} /></span>
        <span className="flex-1 min-w-0">Khác, tự trả lời</span>
      </button>
    </div>
  );
}

/** The reply box: grows with the text, Enter sends, a counter near the limit, an optional button on the left. */
export const Composer = forwardRef<HTMLTextAreaElement, {
  value: string; onChange: (v: string) => void; onSubmit: () => void; canSend: boolean;
  placeholder: string; maxChars: number; left?: ReactNode; disabled?: boolean;
}>(function Composer({ value, onChange, onSubmit, canSend, placeholder, maxChars, left, disabled }, ref) {
  const notify = useApp((s) => s.notify);
  return (
    <div className="composer">
      {left}
      <textarea
        ref={ref}
        rows={1}
        placeholder={placeholder}
        value={value}
        maxLength={maxChars}
        disabled={disabled}
        onPaste={(e) => {
          if (e.clipboardData.getData('text').length > maxChars - value.length) notify(`Tối đa ${maxChars} ký tự, phần thừa đã bị cắt`);
        }}
        onChange={(e) => {
          onChange(e.target.value);
          const ta = e.target;
          ta.style.height = 'auto';
          ta.style.height = Math.min(ta.scrollHeight, 120) + 'px';
        }}
        onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); onSubmit(); } }}
      />
      {value.length > maxChars * 0.8 && <span className={`count${value.length >= maxChars ? ' full' : ''}`}>{value.length}/{maxChars}</span>}
      <button
        className="w-11 h-11 rounded-full bg-brand text-white grid place-items-center flex-none disabled:bg-lip transition-colors"
        aria-label="Gửi"
        disabled={!canSend}
        onClick={onSubmit}
      >
        <Send size={20} />
      </button>
    </div>
  );
});

/** Shrinks a grown textarea back to one line (after sending). */
export const shrink = (ta: HTMLTextAreaElement | null) => { if (ta) ta.style.height = ''; };
