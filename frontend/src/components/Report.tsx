import { Check, Landmark, Link2, Phone, Sparkles, Undo2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, ApiError, type CaseView, type ReportCandidate, type ReportKind, type SavedReport } from '../api';
import { useApp } from '../store';

export const KIND_LABEL: Record<ReportKind, string> = { PHONE: 'Số điện thoại', ACCOUNT: 'Số tài khoản', LINK: 'Link' };

export function KindIcon({ kind, size = 18 }: { kind: ReportKind; size?: number }) {
  const Icon = kind === 'PHONE' ? Phone : kind === 'ACCOUNT' ? Landmark : Link2;
  return <span className={`rk-icon ${kind.toLowerCase()}`}><Icon size={size} /></span>;
}

/** Groups digits so a number is easy to check by eye: 0912 345 678, 1903 5566 7788. */
export function prettyValue(kind: ReportKind, v: string): string {
  if (kind === 'LINK') return v.replace(/^https?:\/\//, '').replace(/^www\./, '');
  const d = v.replace(/\D/g, '');
  if (kind === 'PHONE' && d.length === 10) return `${d.slice(0, 4)} ${d.slice(4, 7)} ${d.slice(7)}`;
  return d.replace(/(\d{4})(?=\d)/g, '$1 ');
}

/**
 * Saved reports with an Undo button on each: used in the chat (right after Tofu saves them) and in Account.
 * Undo deletes the user's own report on the server.
 */
export function ReportRows({ items, onUndone }: { items: SavedReport[]; onUndone?: (id: string) => void }) {
  const notify = useApp((s) => s.notify);
  const [gone, setGone] = useState<string[]>([]);
  const [busy, setBusy] = useState<string | null>(null);

  async function undo(id: string) {
    setBusy(id);
    try {
      await api.reportUndo(id);
      setGone((g) => [...g, id]);
      onUndone?.(id);
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Chưa hoàn tác được');
    } finally {
      setBusy(null);
    }
  }

  return (
    <ul className="rk-list">
      {items.map((r) => {
        const off = gone.includes(r.id);
        return (
          <li key={r.id} className={off ? 'off' : ''}>
            <KindIcon kind={r.kind} />
            <span className="flex-1 min-w-0">
              <b className="tabular">{prettyValue(r.kind, r.value)}</b>
              <small>
                {off ? 'Đã bỏ, không lưu' : [KIND_LABEL[r.kind], r.bank, r.total > 1 ? `${r.total} người đã báo` : null].filter(Boolean).join(' · ')}
              </small>
            </span>
            {!off && (
              <button className="rk-undo" disabled={busy === r.id} onClick={() => undo(r.id)}>
                <Undo2 size={15} />Hoàn tác
              </button>
            )}
          </li>
        );
      })}
    </ul>
  );
}

/**
 * The report form: paste a number, a link or a whole chat; Tofu's agent finds each value (with its bank and how many
 * people already reported it); the user ticks what to send. Below: the user's own reports, each with Undo.
 */
export function ReportBox() {
  const notify = useApp((s) => s.notify);
  const [text, setText] = useState('');
  const [found, setFound] = useState<ReportCandidate[] | null>(null);
  const [pick, setPick] = useState<boolean[]>([]);
  const [busy, setBusy] = useState(false);
  const [mine, setMine] = useState<SavedReport[]>([]);
  const [mode, setMode] = useState<string>('');

  useEffect(() => { api.myReports().then(setMine).catch(() => {}); }, []);

  async function find() {
    setBusy(true);
    try {
      const r = await api.reportExtract(text.trim());
      setFound(r.items);
      setPick(r.items.map(() => true));
      setMode(r.mode);
      if (!r.items.length) notify('Chưa thấy số điện thoại, STK hay link nào');
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé');
    } finally {
      setBusy(false);
    }
  }

  async function send() {
    if (!found) return;
    const items = found.filter((_, i) => pick[i]);
    setBusy(true);
    try {
      const saved = await api.reportBatch(items, 'form');
      setMine((m) => [...saved.filter((s) => !m.some((x) => x.id === s.id)), ...m]);
      setFound(null);
      setText('');
      notify(saved.length === 1 ? 'Đã báo, cảm ơn bạn!' : `Đã báo ${saved.length} mục, cảm ơn bạn!`);
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé');
    } finally {
      setBusy(false);
    }
  }

  const count = pick.filter(Boolean).length;
  return (
    <div className="card">
      <div className="flex items-center gap-2 mb-1"><b className="text-[15px] flex-1">Báo số, STK, link lừa đảo</b></div>
      <p className="text-[13px] text-ink-2 mb-2.5">Dán vào đây, kể cả cả đoạn chat. Tofu tự tìm.</p>
      <textarea
        className="field !h-auto min-h-[76px] py-3 leading-snug resize-none"
        placeholder={'VD: số 0912 345 678 lừa mình,\nSTK 1903 5566 7788 Techcombank'}
        value={text}
        onChange={(e) => { setText(e.target.value); setFound(null); }}
      />
      {!found && (
        <button className="btn btn-soft !h-11 mt-2.5" disabled={!text.trim() || busy} onClick={find}>
          <Sparkles size={18} />{busy ? 'Tofu đang tìm…' : 'Tofu tìm giúp'}
        </button>
      )}
      {found && found.length > 0 && (
        <>
          <ul className="rk-list mt-2.5">
            {found.map((c, i) => (
              <li key={c.kind + c.value} className={pick[i] ? '' : 'off'}>
                <button className={`rk-check ${pick[i] ? 'on' : ''}`} aria-label="Chọn" onClick={() => setPick(pick.map((p, k) => (k === i ? !p : p)))}>
                  {pick[i] && <Check size={14} strokeWidth={3} />}
                </button>
                <KindIcon kind={c.kind} />
                <span className="flex-1 min-w-0">
                  <b className="tabular">{prettyValue(c.kind, c.value)}</b>
                  <small>{[KIND_LABEL[c.kind], c.bank].filter(Boolean).join(' · ')}</small>
                </span>
                {c.total > 0 ? <span className="rk-hit">{c.total} đã báo</span> : <span className="rk-new">Mới</span>}
              </li>
            ))}
          </ul>
          {mode === 'ai' && <p className="text-[12px] text-ink-3 mt-1.5">Tofu AI đã bỏ qua số của bạn và số tổng đài chính thức</p>}
          <button className="btn btn-primary !h-11 mt-2.5" disabled={!count || busy} onClick={send}>Báo {count} mục</button>
        </>
      )}
      {mine.length > 0 && (
        <>
          <h4 className="text-[13px] font-bold text-ink-2 mt-4 mb-1">Bạn đã báo</h4>
          <ReportRows items={mine.slice(0, 6)} onUndone={(id) => setMine((m) => m.filter((x) => x.id !== id))} />
        </>
      )}
    </div>
  );
}

/**
 * In the check chat, after a risky verdict: the numbers, accounts and links found in the message (or read from the
 * screenshot), each ticked, to add to the shared warning store with one tap. Nothing is saved until the user taps.
 */
export function ReportOffer({ items }: { items: ReportCandidate[] }) {
  const notify = useApp((s) => s.notify);
  const [pick, setPick] = useState<boolean[]>(() => items.map(() => true));
  const [saved, setSaved] = useState<SavedReport[] | null>(null);
  const [busy, setBusy] = useState(false);
  const count = pick.filter(Boolean).length;
  if (saved) {
    return (
      <>
        <small className="block text-[12.5px] font-bold text-brand-ink mb-1">Đã thêm vào kho cảnh báo</small>
        <ReportRows items={saved} />
      </>
    );
  }
  return (
    <>
      <b className="block text-[14.5px]">Thêm vào kho cảnh báo?</b>
      <p className="text-[12.5px] text-ink-2 mt-0.5 mb-2">Ai kiểm tra trúng sẽ được Tofu cảnh báo.</p>
      <ul className="rk-list">
        {items.map((c, i) => (
          <li key={c.kind + c.value} className={pick[i] ? '' : 'off'}>
            <button className={`rk-check ${pick[i] ? 'on' : ''}`} aria-label="Chọn" onClick={() => setPick(pick.map((p, k) => (k === i ? !p : p)))}>
              {pick[i] && <Check size={14} strokeWidth={3} />}
            </button>
            <KindIcon kind={c.kind} />
            <span className="flex-1 min-w-0">
              <b className="tabular">{prettyValue(c.kind, c.value)}</b>
              <small>{[KIND_LABEL[c.kind], c.bank].filter(Boolean).join(' · ')}</small>
            </span>
            {c.total > 0 ? <span className="rk-hit">{c.total} đã báo</span> : <span className="rk-new">Mới</span>}
          </li>
        ))}
      </ul>
      <button className="btn btn-primary !h-11 mt-2.5" disabled={!count || busy} onClick={async () => {
        setBusy(true);
        try { setSaved(await api.reportBatch(items.filter((_, i) => pick[i]), 'check')); notify('Đã thêm, cảm ơn bạn!'); }
        catch (e) { notify(e instanceof ApiError ? e.message : 'Chưa lưu được, thử lại nhé'); }
        finally { setBusy(false); }
      }}>Thêm {count} mục</button>
    </>
  );
}

/**
 * "Chia sẻ ẩn danh": the user taps to share what happened; the case agent rewrites it without names, numbers or links,
 * matches it to a known scam, and the saved story is shown with an Undo.
 */
export function ShareCase({ text, source, compact = false }: { text: string; source: 'golden' | 'check' | 'chat'; compact?: boolean }) {
  const notify = useApp((s) => s.notify);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState<CaseView | null>(null);
  const [undone, setUndone] = useState(false);

  async function share() {
    setBusy(true);
    try {
      setDone(await api.shareCase(text, source));
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Chưa chia sẻ được');
    } finally {
      setBusy(false);
    }
  }

  async function undo() {
    if (!done) return;
    try {
      await api.undoCase(done.id);
      setUndone(true);
    } catch {
      notify('Chưa hoàn tác được');
    }
  }

  if (!done) {
    return (
      <div className={`share-case ${compact ? 'compact' : ''}`}>
        {!compact && <p>Kể lại đã ẩn danh giúp người khác nhận ra chiêu này. Tofu tự bỏ tên, số và link.</p>}
        <button className="btn btn-soft !h-11" disabled={busy || !text.trim()} onClick={share}>
          <Sparkles size={18} />{busy ? 'Tofu đang ẩn danh…' : 'Chia sẻ ẩn danh'}
        </button>
      </div>
    );
  }
  return (
    <div className={`share-case done ${undone ? 'off' : ''}`}>
      <small>{undone ? 'Đã bỏ, không lưu' : 'Đã chia sẻ ẩn danh'}{done.cardTitle && !undone ? ` · giống "${done.cardTitle}"` : done.status === 'NEW_PATTERN' && !undone ? ' · chiêu mới, đội sẽ xem' : ''}</small>
      <q>{done.story}</q>
      {!undone && <button className="rk-undo self-start" onClick={undo}><Undo2 size={15} />Hoàn tác</button>}
    </div>
  );
}
