import { Check, Copy, ExternalLink, MessageCircleReply } from 'lucide-react';
import { useState } from 'react';
import type { ReactionTest, SourceRef } from '../api';
import { useApp } from '../store';

export const fmtDate = (d: string | null) => (d ? d.split('-').reverse().join('/') : null);

/** Official warnings behind a verdict: issuing body, date, link to the article. */
export function SourceList({ sources, max = 3, compact = false }: { sources: SourceRef[]; max?: number; compact?: boolean }) {
  if (!sources.length) return null;
  const shown = sources.slice(0, compact ? 1 : max);
  return (
    <div className={`src-list ${compact ? 'compact' : ''}`}>
      {!compact && <small className="src-h">Đã được cảnh báo chính thức</small>}
      {shown.map((s) => (
        <a key={s.url} className="src" href={s.url} target="_blank" rel="noreferrer">
          <span className="flex-1 min-w-0">
            <b>{s.org}</b>
            {!compact && <span className="src-t">{s.title}</span>}
          </span>
          {s.date && <span className="src-d tabular">{fmtDate(s.date)}</span>}
          <ExternalLink size={14} />
        </a>
      ))}
      {compact && sources.length > 1 && <small className="src-more">+{sources.length - 1} nguồn khác</small>}
    </div>
  );
}

/** Short name of the issuing body: "Cục An toàn thông tin (24 hình thức…), qua Báo Nhân Dân" -> "Cục An toàn thông tin". */
export const shortOrg = (org: string) => org.split(' (')[0]!.split(', qua')[0]!.trim();

/** One line under a chat verdict: the matched scam, who warned about it (link), and how many people met it. */
export function SourceLine({ title, source, seen }: { title?: string; source?: SourceRef; seen?: number }) {
  return (
    <div className="src-line">
      {title && <b className="truncate">{title}</b>}
      <span className="flex items-center gap-1.5 text-[12.5px] text-ink-2">
        {source && (
          <a href={source.url} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-brand-ink font-semibold">
            {shortOrg(source.org)}{source.date ? ` · ${fmtDate(source.date)}` : ''}<ExternalLink size={12} />
          </a>
        )}
        {!!seen && <span>· {seen} người gặp</span>}
      </span>
    </div>
  );
}

/**
 * "Thử phản ứng": messages to send the other person before concluding. Copying one remembers it, so the reply
 * the user pastes next is judged against the right question.
 */
export function ReactionTests({ tests, note, onCopied, onReplied, short = false }: { tests: ReactionTest[]; note?: string; onCopied?: (say: string) => void; onReplied?: () => void; short?: boolean }) {
  const notify = useApp((s) => s.notify);
  const [copied, setCopied] = useState<string | null>(null);
  if (!tests.length) return null;
  return (
    <div className="rx">
      {note && <p className="rx-note">{note}</p>}
      {tests.map((t) => (
        <div key={t.say} className="rx-item">
          <div className="flex items-start gap-2">
            <q className="flex-1">{t.say}</q>
            <button
              className={`rx-copy ${copied === t.say ? 'on' : ''}`}
              aria-label="Chép câu này"
              onClick={async () => {
                try { await navigator.clipboard.writeText(t.say); } catch { /* clipboard blocked: the text is on screen */ }
                setCopied(t.say);
                onCopied?.(t.say);
                notify('Đã chép, gửi cho họ nhé');
              }}
            >
              {copied === t.say ? <Check size={15} strokeWidth={3} /> : <Copy size={15} />}
            </button>
          </div>
          <small>{short ? 'Kẻ lừa: ' : 'Nếu là lừa đảo: '}{t.ifScam}</small>
        </div>
      ))}
      {onReplied && (
        <button className="btn btn-soft !h-11 mt-1" onClick={onReplied}><MessageCircleReply size={18} />Họ trả lời rồi</button>
      )}
    </div>
  );
}
