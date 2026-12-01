import { CheckCircle2, Clock, Link2, Send, XCircle } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, ApiError, type Suggestion } from '../api';
import { MyTofu } from './Pet';
import { useApp } from '../store';

const STATUS: Record<Suggestion['status'], { label: string; cls: string; icon: typeof Clock }> = {
  PENDING: { label: 'Chờ duyệt', cls: 'bg-[#fff1d6] text-[#8a5a00]', icon: Clock },
  LIVE: { label: 'Đã đăng', cls: 'tag-ok', icon: CheckCircle2 },
  HIDDEN: { label: 'Chưa đăng', cls: 'tag-g', icon: XCircle },
  REJECTED: { label: 'Tofu đã loại', cls: 'tag-g', icon: XCircle },
};

function StatusTag({ status }: { status: Suggestion['status'] }) {
  const s = STATUS[status];
  const Icon = s.icon;
  return <span className={`tag gap-1 ${s.cls}`}><Icon size={12} />{s.label}</span>;
}

/**
 * Suggest an article or video for "Lướt tin". Tofu's screening agent gives a first verdict right away; anything it
 * keeps waits for the team. Below the form, the user's own suggestions and where each one stands.
 */
export function SuggestSheet({ onClose }: { onClose: () => void }) {
  const { notify } = useApp();
  const [url, setUrl] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [last, setLast] = useState<Suggestion | null>(null);
  const [mine, setMine] = useState<Suggestion[] | null>(null);

  const load = () => api.mySuggestions().then(setMine).catch(() => setMine([]));
  useEffect(() => { load(); }, []);

  const send = async () => {
    if (!url.trim() || busy) return;
    setBusy(true);
    try {
      const s = await api.suggest(url.trim(), note.trim());
      setLast(s);
      setUrl('');
      setNote('');
      load();
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Chưa gửi được, thử lại nhé');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="absolute inset-0 z-[60] bg-black/45 fade-in" onClick={onClose}>
      <div className="sheet !max-h-[90%] text-ink" role="dialog" aria-label="Đề xuất tin, video" onClick={(e) => e.stopPropagation()}>
        <div className="w-10 h-1 rounded-full bg-line mx-auto mb-3" />
        <div className="flex items-start gap-2.5 mb-3">
          <MyTofu mood="happy" size={44} />
          <div className="min-w-0">
            <b className="block text-[18px] leading-tight">Đề xuất tin, video</b>
            <p className="text-[13.5px] text-ink-2 mt-0.5">Thấy bài báo hay video cảnh báo lừa đảo hữu ích? Gửi cho Tofu. Tofu kiểm tra sơ bộ, đội ngũ duyệt rồi mới đăng lên Lướt tin.</p>
          </div>
        </div>

        <label className="flex items-center gap-2 h-12 px-3.5 rounded-2xl border-2 border-line bg-surface focus-within:border-brand">
          <Link2 size={18} className="text-ink-3 flex-none" />
          <input
            className="flex-1 min-w-0 bg-transparent outline-none text-[15px]"
            inputMode="url"
            autoComplete="off"
            placeholder="Dán link bài báo, YouTube, TikTok…"
            value={url}
            onChange={(e) => setUrl(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter') send(); }}
          />
        </label>
        <textarea
          className="w-full h-20 mt-2 rounded-2xl border-2 border-line p-3 text-[14.5px] resize-none outline-none bg-surface focus:border-brand"
          maxLength={300}
          placeholder="Vì sao nên đăng? (không bắt buộc) Ví dụ: chiêu giả công an mới, mình vừa gặp"
          value={note}
          onChange={(e) => setNote(e.target.value)}
        />
        <button className="btn btn-primary mt-2" disabled={!url.trim() || busy} onClick={send}>
          {busy ? <>Tofu đang kiểm tra<span className="dots"><i /><i /><i /></span></> : <><Send size={18} />Gửi đề xuất</>}
        </button>

        {last && (
          <div className={`mt-3 rounded-2xl px-3.5 py-3 live-in ${last.status === 'REJECTED' ? 'bg-surface shadow-[inset_0_0_0_1.5px_var(--color-line)]' : 'bg-brand-soft'}`}>
            <div className="flex items-center gap-2 mb-1"><StatusTag status={last.status} /><b className="text-[14px] truncate">{last.title}</b></div>
            <p className="text-[13.5px] text-ink-2">{last.message}</p>
          </div>
        )}

        <b className="block text-[15px] mt-4 mb-2">Đề xuất của bạn</b>
        {mine === null ? (
          <p className="text-[13.5px] text-ink-3">Đang tải…</p>
        ) : mine.length === 0 ? (
          <p className="text-[13.5px] text-ink-3">Bạn chưa đề xuất tin nào.</p>
        ) : (
          <ul className="flex flex-col gap-2">
            {mine.map((s) => (
              <li key={s.id} className="bg-surface rounded-2xl px-3.5 py-2.5 shadow-[inset_0_0_0_1.5px_var(--color-line)]">
                <div className="flex items-center gap-2"><StatusTag status={s.status} /><span className="text-[12px] text-ink-3 truncate">{s.host}</span></div>
                <a className="block text-[14px] font-semibold mt-1 line-clamp-2" href={s.url} target="_blank" rel="noreferrer noopener">{s.title}</a>
                {s.status !== 'LIVE' && <p className="text-[12.5px] text-ink-2 mt-0.5">{s.message}</p>}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
