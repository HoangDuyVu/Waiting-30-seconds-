import { ChevronRight, ExternalLink, Lightbulb, Search } from 'lucide-react';
import { useEffect, useState } from 'react';
import { ReactionTests, SourceList } from '../components/Evidence';
import { QuizSheet, ReadDoneBar } from '../components/Lesson';
import { api, type Card, type FeedPage } from '../api';
import { MoIcon } from '../components/MoIcon';
import { SuggestSheet } from '../components/Suggest';
import { CardRow, NavBar } from '../components/ui';
import { useApp } from '../store';

const GROUPS = ['Tất cả', 'Dành cho bạn', 'Sinh viên', 'Giả danh', 'Việc làm', 'Vay tiền', 'Mua bán', 'Đầu tư'];

export function Feed({ onOpenCard }: { onOpenCard: (c: Card) => void }) {
  const { me, loadProgress, go } = useApp();
  const [reels, setReels] = useState<FeedPage | null>(null);
  useEffect(() => { api.feed(0, 3).then(setReels).catch(() => setReels(null)); }, []);
  useEffect(() => { loadProgress(); }, [loadProgress]);
  const [group, setGroup] = useState(() => (me?.profile ? 'Dành cho bạn' : 'Tất cả'));
  const [q, setQ] = useState('');
  const [cards, setCards] = useState<Card[]>([]);
  const [suggest, setSuggest] = useState(false);

  useEffect(() => {
    const t = setTimeout(() => {
      const p = q.trim() ? { q: q.trim() } : group === 'Dành cho bạn' ? { forMe: true } : group === 'Tất cả' ? {} : { group };
      api.cards(p).then(setCards).catch(() => setCards([]));
    }, q ? 250 : 0);
    return () => clearTimeout(t);
  }, [group, q]);

  return (
    <>
    <section className="view">
      <NavBar title="Chiêu mới" />
      {reels && reels.total > 0 && (
        <button className="reels-entry" onClick={() => go('reels')}>
          <span className="thumbs" aria-hidden="true">
            {reels.items.slice(0, 3).map((i) => <span key={i.id} style={i.thumbnail ? { backgroundImage: `url("${i.thumbnail}")` } : undefined} />)}
          </span>
          <span className="flex-1 min-w-0">
            <b className="block text-[16px]">Lướt tin lừa đảo mới</b>
            <small className="text-[13px] opacity-85">{reels.newToday > 0 ? `${reels.newToday} tin mới hôm nay · ` : ''}Bài báo, video, reel cập nhật mỗi sáng</small>
          </span>
          <ChevronRight size={22} />
        </button>
      )}
      <button className="w-full flex items-center gap-3 px-3.5 py-3 mb-3 rounded-2xl bg-surface shadow-[inset_0_0_0_1.5px_var(--color-line)] text-left active:bg-brand-soft" onClick={() => setSuggest(true)}>
        <span className="w-10 h-10 rounded-xl bg-brand-soft text-brand-ink grid place-items-center flex-none"><Lightbulb size={20} /></span>
        <span className="flex-1 min-w-0">
          <b className="block text-[15px]">Đề xuất tin, video</b>
          <small className="text-[12.5px] text-ink-2">Gửi bài báo, video cảnh báo bạn thấy hay</small>
        </span>
        <ChevronRight size={20} className="text-ink-3" />
      </button>
      <label className="flex items-center gap-2 h-11 px-3.5 rounded-full bg-surface shadow-[inset_0_0_0_1.5px_var(--color-line)] mb-3">
        <Search size={18} className="text-ink-3" />
        <input className="flex-1 bg-transparent outline-none text-[15px]" placeholder="Tìm chiêu: gia sư, công an, vay…" value={q} onChange={(e) => setQ(e.target.value)} />
      </label>
      {!q && (
        <div className="hscroll mb-3.5">
          {GROUPS.filter((g) => g !== 'Dành cho bạn' || me?.profile).map((g) => (
            <button key={g} className={`chip ${g === group ? 'on' : ''}`} onClick={() => setGroup(g)}>{g}</button>
          ))}
        </div>
      )}
      <div className="list">
        {cards.length ? cards.map((c) => <CardRow key={c.id} card={c} onClick={() => onOpenCard(c)} />) : <p className="py-4 text-center text-ink-3 text-[14px]">Chưa có chiêu nào khớp</p>}
      </div>
    </section>
    {suggest && <SuggestSheet onClose={() => setSuggest(false)} />}
    </>
  );
}

/** A scam card: steps, typical lines, how to verify, source; then "Đã đọc xong" and a 5-question quiz. */
export function CardDetail({ card, onClose }: { card: Card; onClose: () => void }) {
  const [quiz, setQuiz] = useState(false);
  return (
    <>
    <section className="view over !z-40">
      <NavBar back={onClose} title="" />
      <div className="flex items-center gap-3 mb-3">
        <MoIcon name={card.icon} size={48} />
        <div><span className="tag tag-g">{card.group}</span><h1 className="text-[20px] font-bold leading-snug mt-1">{card.title}</h1></div>
      </div>
      <p className="text-[15px] text-ink-2 mb-3">{card.summary}</p>
      <div className="card">
        <h3 className="text-[16px] font-bold mb-2">Kịch bản</h3>
        <ol className="flex flex-col gap-2">
          {card.steps.map((s, i) => (
            <li key={i} className="flex gap-2.5 text-[14.5px]"><span className="w-6 h-6 rounded-full bg-brand-soft text-brand-ink text-[12px] font-bold grid place-items-center flex-none">{i + 1}</span>{s}</li>
          ))}
        </ol>
      </div>
      {card.phrases.length > 0 && (
        <div className="card">
          <h3 className="text-[16px] font-bold mb-2">Câu hay gặp</h3>
          {card.phrases.map((p) => <q key={p} className="block text-[14.5px] text-ink-2 py-1">{p}</q>)}
        </div>
      )}
      <div className="card flex gap-3">
        <MoIcon name="phone" size={36} />
        <div><small className="text-[12.5px] text-ink-2">Kiểm chứng</small><p className="text-[15px] font-semibold">{card.verify}</p></div>
      </div>
      {(card.tests?.length ?? 0) > 0 && (
        <div className="card">
          <b className="block text-[16px] mb-1">Thử phản ứng của họ</b>
          <ReactionTests tests={card.tests!} note="Gửi một câu dưới đây. Người thật thường đồng ý ngay; kẻ lừa né tránh hoặc giục thêm." />
        </div>
      )}
      {(card.sources?.length ?? 0) > 0 ? (
        <div className="card"><SourceList sources={card.sources!} max={4} /></div>
      ) : (
        <p className="text-[12.5px] text-ink-3 text-center px-4">
          Nguồn: {card.sourceUrl ? <a className="underline inline-flex items-center gap-1" href={card.sourceUrl} target="_blank" rel="noreferrer">{card.sourceName}<ExternalLink size={12} /></a> : card.sourceName}
        </p>
      )}
      <ReadDoneBar lessonId={card.id} onQuiz={() => setQuiz(true)} />
    </section>
    {quiz && <QuizSheet lessonId={card.id} onClose={() => setQuiz(false)} />}
    </>
  );
}
