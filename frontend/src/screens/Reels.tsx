import { ArrowLeft, Bookmark, BookOpen, ChevronsUp, ExternalLink, Lightbulb, Newspaper, Play, Share2, Volume2, VolumeX } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { api, type Card, type FeedItem } from '../api';
import { MoIcon } from '../components/MoIcon';
import { SuggestSheet } from '../components/Suggest';
import { Tofu } from '../components/Tofu';
import { useApp } from '../store';

const SAVED_KEY = 'dung30s.reels.saved';
const POS_KEY = 'dung30s.reels.pos';
const SOUND_KEY = 'dung30s.reels.sound';
const PAGE = 8;

const KIND: Record<FeedItem['kind'], string> = { ARTICLE: 'Bài báo', VIDEO: 'Video', REEL: 'Reel' };

function readSet(key: string): Set<string> {
  try { return new Set(JSON.parse(localStorage.getItem(key) ?? '[]') as string[]); } catch { return new Set(); }
}
function writeSet(key: string, s: Set<string>) {
  localStorage.setItem(key, JSON.stringify([...s].slice(-400)));
}
/** Where each video was left (seconds), so swiping back resumes there; kept on the device for the latest 200 videos. */
function readPos(): Record<string, number> {
  try { return JSON.parse(localStorage.getItem(POS_KEY) ?? '{}') as Record<string, number>; } catch { return {}; }
}
function writePos(p: Record<string, number>) {
  const keep = Object.entries(p).filter(([, t]) => t > 0).slice(-200);
  localStorage.setItem(POS_KEY, JSON.stringify(Object.fromEntries(keep)));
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
  /** Sound on or off for every video (browsers only autoplay muted, so it starts off). */
  const [sound, setSound] = useState(() => sessionStorage.getItem(SOUND_KEY) === 'on');
  const pos = useRef<Record<string, number>>(readPos());
  const lastSave = useRef(0);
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
    if (active >= items.length - 3 && items.length < total) more(items.length);
    writePos(pos.current); // leaving a video: keep where it stopped
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [active, items.length, total]);
  useEffect(() => () => writePos(pos.current), []);

  /** A player reported its time: remember it (from the start again once a video has ended). */
  const onTime = useCallback((id: string, t: number, duration?: number) => {
    pos.current[id] = duration && t >= duration - 1.5 ? 0 : t;
    if (Date.now() - lastSave.current > 3000) { lastSave.current = Date.now(); writePos(pos.current); }
  }, []);
  const toggleSound = () => { const on = !sound; setSound(on); sessionStorage.setItem(SOUND_KEY, on ? 'on' : 'off'); };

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
            <Media item={it} near={Math.abs(i - active) <= 1} active={i === active} start={pos.current[it.id] ?? 0} sound={sound} onTime={onTime} />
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
              {it.embedUrl && (
                <button aria-label={sound ? 'Tắt tiếng' : 'Bật tiếng'} className={sound ? 'on' : ''} onClick={toggleSound}>
                  {sound ? <Volume2 size={24} /> : <VolumeX size={24} />}<span>Tiếng</span>
                </button>
              )}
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

/** The picture area: the video playing (the slide in view plays by itself), else its poster or the article's image. */
function Media({ item, near, active, start, sound, onTime }: {
  item: FeedItem; near: boolean; active: boolean; start: number; sound: boolean; onTime: (id: string, t: number, duration?: number) => void;
}) {
  if (item.embedUrl && active) return <Player key={item.id} item={item} start={start} sound={sound} onTime={onTime} />;
  const img = near && item.thumbnail ? item.thumbnail : null;
  return (
    <div className="reels-media poster">
      {img ? <img src={img} alt="" referrerPolicy="no-referrer" loading="lazy" /> : <div className="reels-fallback"><MoIcon name={item.card?.icon ?? 'alert'} size={96} /></div>}
      {item.embedUrl && <span className="reels-play" aria-hidden="true"><Play size={34} fill="currentColor" /></span>}
    </div>
  );
}

type Msg = { event?: string; info?: { currentTime?: number; duration?: number; playerState?: number }; type?: string; value?: unknown };

/**
 * The embedded player of the slide in view. It starts by itself (muted unless the viewer turned sound on), resumes
 * where this video was left, and reports its time back. YouTube: the iframe API over postMessage (start=, listening,
 * infoDelivery); TikTok: the embed player's messages (onPlayerReady, seekTo, onCurrentTime).
 */
function Player({ item, start, sound, onTime }: { item: FeedItem; start: number; sound: boolean; onTime: (id: string, t: number, duration?: number) => void }) {
  const ref = useRef<HTMLIFrameElement>(null);
  const yt = item.embedUrl!.includes('youtube');
  const [src] = useState(() => {
    const sep = item.embedUrl!.includes('?') ? '&' : '?';
    return yt
      ? `${item.embedUrl}${sep}autoplay=1&mute=1&enablejsapi=1&start=${Math.floor(start)}&origin=${encodeURIComponent(location.origin)}`
      // Our own sound button replaces TikTok's controls.
      : `${item.embedUrl}${sep}autoplay=1&controls=0&progress_bar=0&timestamp=0&volume_control=0&fullscreen_button=0&native_context_menu=0`;
  });
  const send = useCallback((m: object) => ref.current?.contentWindow?.postMessage(yt ? JSON.stringify(m) : m, '*'), [yt]);
  const setMuted = useCallback((muted: boolean) => {
    if (yt) send({ event: 'command', func: muted ? 'mute' : 'unMute', args: [] });
    else send({ type: muted ? 'mute' : 'unMute', 'x-tiktok-player': true });
  }, [send, yt]);
  const soundRef = useRef(sound);
  soundRef.current = sound;

  useEffect(() => {
    const onMsg = (e: MessageEvent) => {
      if (!ref.current || e.source !== ref.current.contentWindow) return;
      let d: Msg | null = null;
      try { d = (typeof e.data === 'string' ? JSON.parse(e.data) : e.data) as Msg; } catch { return; }
      if (!d || typeof d !== 'object') return;
      if (yt) {
        if (d.event === 'initialDelivery' || d.event === 'onReady') setMuted(!soundRef.current);
        const t = d.info?.currentTime;
        if (typeof t === 'number') onTime(item.id, t, d.info?.duration);
        if (d.info?.playerState === 0) onTime(item.id, 0);
      } else {
        if (d.type === 'onPlayerReady') {
          setMuted(!soundRef.current);
          if (start > 1) send({ type: 'seekTo', value: Math.floor(start), 'x-tiktok-player': true });
          send({ type: 'play', 'x-tiktok-player': true });
        }
        const v = d.value as { currentTime?: number; duration?: number } | undefined;
        if (d.type === 'onCurrentTime' && typeof v?.currentTime === 'number') onTime(item.id, v.currentTime, v.duration);
        if (d.type === 'onStateChange' && d.value === 0) onTime(item.id, 0);
      }
    };
    window.addEventListener('message', onMsg);
    return () => window.removeEventListener('message', onMsg);
  }, [item.id, onTime, send, setMuted, start, yt]);
  // The sound button works on the video that is playing.
  useEffect(() => { setMuted(!sound); }, [sound, setMuted]);

  return (
    <div className={`reels-media ${item.kind === 'REEL' ? 'tall' : 'wide'}${yt ? '' : ' tiktok'}`}>
      <iframe
        ref={ref}
        src={src}
        title={item.title}
        allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
        allowFullScreen
        referrerPolicy="strict-origin-when-cross-origin"
        // YouTube starts sending its time once told someone listens.
        onLoad={() => { if (yt) send({ event: 'listening', id: item.id, channel: 'widget' }); }}
      />
    </div>
  );
}
