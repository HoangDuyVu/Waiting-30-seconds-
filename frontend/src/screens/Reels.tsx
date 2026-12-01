import { ArrowLeft, Bookmark, BookOpen, ChevronsUp, ExternalLink, Lightbulb, Newspaper, Play, Share2 } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { api, type Card, type FeedItem } from '../api';
import { MoIcon } from '../components/MoIcon';
import { SuggestSheet } from '../components/Suggest';
import { Tofu } from '../components/Tofu';
import { useApp } from '../store';

const SAVED_KEY = 'dung30s.reels.saved';
const PAGE = 8;

const KIND: Record<FeedItem['kind'], string> = { ARTICLE: 'Bài báo', VIDEO: 'Video', REEL: 'Reel' };

function readSet(key: string): Set<string> {
  try { return new Set(JSON.parse(localStorage.getItem(key) ?? '[]') as string[]); } catch { return new Set(); }
}
function writeSet(key: string, s: Set<string>) {
  localStorage.setItem(key, JSON.stringify([...s].slice(-400)));
}
const fmtDate = (d: string | null) => (d ? new Date(d).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' }) : null);

/**
 * "Lướt tin": swipe up through articles, videos and reels about the newest scams, one per screen. The research agent
 * collects them every morning; videos show only after a team member approves them. A video loads only when the
 * viewer taps play (privacy-enhanced YouTube player, TikTok's own player).
 */
export function Reels({ onOpenCard }: { onOpenCard: (c: Card) => void }) {
  const { go, notify } = useApp();
  const [items, setItems] = useState<FeedItem[]>([]);
  const [total, setTotal] = useState(0);
  const [newToday, setNewToday] = useState(0);
  const [loaded, setLoaded] = useState(false);
  const [active, setActive] = useState(0);
  const [playing, setPlaying] = useState<string | null>(null);
  const [saved, setSaved] = useState(() => readSet(SAVED_KEY));
  const [suggest, setSuggest] = useState(false);
  const loading = useRef(false);
  const scroller = useRef<HTMLDivElement>(null);

  const more = useCallback(async (offset: number) => {
    if (loading.current) return;
    loading.current = true;
    try {
      const p = await api.feed(offset, PAGE);
      setItems((old) => (offset === 0 ? p.items : [...old, ...p.items.filter((i) => !old.some((o) => o.id === i.id))]));
      setTotal(p.total);
      setNewToday(p.newToday);
    } catch {
      if (offset === 0) notify('Không tải được tin, thử lại sau');
    } finally {
      loading.current = false;
      setLoaded(true);
    }
  }, [notify]);

  useEffect(() => { more(0); }, [more]);

  // The slide that fills most of the screen is the active one: stop any other video, load ahead.
  useEffect(() => {
    const root = scroller.current;
    if (!root) return;
    const io = new IntersectionObserver((entries) => {
      for (const e of entries) {
        if (e.isIntersecting) setActive(Number((e.target as HTMLElement).dataset.i));
      }
    }, { root, threshold: 0.6 });
    root.querySelectorAll('[data-i]').forEach((el) => io.observe(el));
    return () => io.disconnect();
  }, [items.length]);

  useEffect(() => {
    const it = items[active];
    if (it?.id !== playing) setPlaying(null);
    if (active >= items.length - 3 && items.length < total) more(items.length);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [active, items.length, total]);

  // Desktop: arrow keys move one slide.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
      e.preventDefault();
      const el = scroller.current;
      el?.scrollBy({ top: (e.key === 'ArrowDown' ? 1 : -1) * el.clientHeight, behavior: 'smooth' });
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const toggleSave = (id: string) => {
    const next = new Set(saved);
    if (next.has(id)) next.delete(id); else next.add(id);
    writeSet(SAVED_KEY, next);
    setSaved(next);
    notify(next.has(id) ? 'Đã lưu tin' : 'Đã bỏ lưu');
  };
  const share = async (it: FeedItem) => {
    const text = `${it.title}\nCảnh báo lừa đảo, xem thêm: ${it.url}`;
    try {
      if (navigator.share) await navigator.share({ title: it.title, text: 'Cảnh báo lừa đảo', url: it.url });
      else { await navigator.clipboard.writeText(text); notify('Đã chép link để gửi cho người thân'); }
    } catch { /* closed the share sheet */ }
  };
  const openCard = (id: string) => api.card(id).then(onOpenCard).catch(() => notify('Không mở được bài học'));

  return (
    <section className="reels">
      <header className="reels-top">
        <button className="reels-icon" aria-label="Quay lại" onClick={() => go('feed')}><ArrowLeft size={22} /></button>
        <div className="flex-1 min-w-0">
          <b className="block text-[17px] leading-tight">Lướt tin lừa đảo</b>
          <small className="text-[12.5px] opacity-80">{newToday > 0 ? `${newToday} tin mới hôm nay` : 'Cập nhật mỗi sáng 6h'}</small>
        </div>
        {items.length > 0 && <span className="reels-count tabular">{Math.min(active + 1, items.length)}/{total}</span>}
        <button className="reels-icon" aria-label="Đề xuất tin, video" onClick={() => setSuggest(true)}><Lightbulb size={20} /></button>
      </header>

      <div className="reels-track" ref={scroller}>
        {!loaded && <div className="reels-slide grid place-items-center"><div className="reels-spin" aria-label="Đang tải" /></div>}
        {items.map((it, i) => (
          <article key={it.id} data-i={i} className={`reels-slide kind-${it.kind.toLowerCase()}`}>
            <Media item={it} near={Math.abs(i - active) <= 1} playing={playing === it.id} onPlay={() => setPlaying(it.id)} />
            <div className="reels-shade" />
            <div className="reels-info">
              <div className="flex flex-wrap items-center gap-1.5 mb-2">
                <span className="reels-tag">{it.kind === 'ARTICLE' ? <Newspaper size={13} /> : <Play size={13} />}{KIND[it.kind]}</span>
                {it.fresh && <span className="reels-tag new">Mới hôm nay</span>}
                {it.card && <span className="reels-tag">{it.card.group}</span>}
              </div>
              <h2 className="reels-title">{it.title}</h2>
              {it.hook && <p className="reels-hook"><b>Thủ đoạn:</b> {it.hook}</p>}
              <p className="reels-src">{it.sourceName}{fmtDate(it.publishedOn) ? ` · ${fmtDate(it.publishedOn)}` : ''}</p>
              <div className="flex gap-2 mt-3">
                {it.card && (
                  <button className="reels-btn primary" onClick={() => openCard(it.card!.id)}>
                    <BookOpen size={17} />Học chiêu này
                  </button>
                )}
                <a className="reels-btn" href={it.url} target="_blank" rel="noreferrer noopener">
                  <ExternalLink size={16} />{it.kind === 'ARTICLE' ? 'Đọc bài gốc' : 'Xem tại nguồn'}
                </a>
              </div>
            </div>
            <div className="reels-rail">
              <button aria-label="Lưu" className={saved.has(it.id) ? 'on' : ''} onClick={() => toggleSave(it.id)}>
                <Bookmark size={24} fill={saved.has(it.id) ? 'currentColor' : 'none'} /><span>Lưu</span>
              </button>
              <button aria-label="Gửi người thân" onClick={() => share(it)}><Share2 size={24} /><span>Gửi</span></button>
            </div>
            {i === 0 && active === 0 && items.length > 1 && <div className="reels-hint"><ChevronsUp size={18} />Vuốt lên để xem tiếp</div>}
          </article>
        ))}
        {loaded && items.length >= total && (
          <div className="reels-slide reels-end" data-i={items.length}>
            <Tofu mood={items.length ? 'happy' : 'think'} size={110} />
            <h2 className="text-[21px] font-bold mt-3">{items.length ? 'Bạn đã xem hết tin mới' : 'Chưa có tin nào'}</h2>
            <p className="text-[14.5px] opacity-85 mt-1 max-w-[270px]">Tofu tìm cảnh báo mới trên trang công an, báo chí mỗi sáng 6h. Quay lại mai nhé!</p>
            <div className="flex flex-col gap-2 mt-5">
              <button className="reels-btn primary" onClick={() => setSuggest(true)}><Lightbulb size={17} />Đề xuất tin, video</button>
              <button className="reels-btn" onClick={() => go('check')}>Gặp tin lạ? Hỏi Tofu</button>
            </div>
          </div>
        )}
      </div>
      {suggest && <SuggestSheet onClose={() => setSuggest(false)} />}
    </section>
  );
}

/** The picture area: a video player (only after a tap), the video's poster, or the article's image. */
function Media({ item, near, playing, onPlay }: { item: FeedItem; near: boolean; playing: boolean; onPlay: () => void }) {
  if (item.embedUrl && playing) {
    const src = item.embedUrl + (item.embedUrl.includes('?') ? '&' : '?') + 'autoplay=1';
    return (
      <div className={`reels-media ${item.kind === 'REEL' ? 'tall' : 'wide'}`}>
        <iframe
          src={src}
          title={item.title}
          allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
          allowFullScreen
          referrerPolicy="strict-origin-when-cross-origin"
        />
      </div>
    );
  }
  const img = near && item.thumbnail ? item.thumbnail : null;
  return (
    <div className="reels-media poster">
      {img ? <img src={img} alt="" referrerPolicy="no-referrer" loading="lazy" /> : <div className="reels-fallback"><MoIcon name={item.card?.icon ?? 'alert'} size={96} /></div>}
      {item.embedUrl && (
        <button className="reels-play" aria-label={`Phát ${KIND[item.kind].toLowerCase()}`} onClick={onPlay}>
          <Play size={34} fill="currentColor" />
        </button>
      )}
    </div>
  );
}
