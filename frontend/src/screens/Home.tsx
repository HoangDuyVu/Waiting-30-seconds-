import { useEffect, useState } from 'react';
import { Check } from 'lucide-react';
import { api, type Bubble, type Card, type Guide } from '../api';
import { GuideDetail } from '../components/Lesson';
import { MoIcon } from '../components/MoIcon';
import { PetPanel } from '../components/Pet';
import { Tofu } from '../components/Tofu';
import { CardRow, ProgressBadge } from '../components/ui';
import { useApp } from '../store';

export function Home({ onOpenCard }: { onOpenCard: (c: Card) => void }) {
  const { me, go, notify, progress, loadProgress, pet, loadPet, setChatIntent } = useApp();
  const [cards, setCards] = useState<Card[]>([]);
  const [guides, setGuides] = useState<Guide[]>([]);
  const [guide, setGuide] = useState<Guide | null>(null);
  const [pledge, setPledge] = useState(() => localStorage.getItem('dung30s.pledge') !== 'off');
  const forMe = !!me?.profile;

  useEffect(() => {
    api.cards({ forMe }).then((c) => setCards(c.slice(0, 3))).catch(() => setCards([]));
  }, [forMe]);
  useEffect(() => {
    loadProgress();
    loadPet();
    api.guides().then(setGuides).catch(() => setGuides([]));
  }, [loadProgress, loadPet]);

  const openCard = (id: string) => api.card(id).then(onOpenCard).catch(() => notify('Không mở được bài'));
  const onBubble = (b: Bubble) => {
    if (b.kind === 'card' && b.id) openCard(b.id);
    else if (b.kind === 'guide' && b.id) { const g = guides.find((x) => x.id === b.id); if (g) setGuide(g); }
    else if (b.kind === 'check') go('check');
  };
  const guidesDone = guides.filter((g) => progress[g.id]?.best != null).length;

  const initials = me && !me.user.guest ? me.user.name.split(' ').map((w) => w[0]).slice(-2).join('').toUpperCase() : '';
  const share = async () => {
    const url = location.origin;
    try {
      if (navigator.share) await navigator.share({ title: 'Dừng 30 Giây', text: 'Trước khi chuyển tiền cho người lạ, kiểm tra với Tofu nhé', url });
      else { await navigator.clipboard.writeText(url); notify('Đã chép link gửi người thân'); }
    } catch { /* user cancelled */ }
  };

  return (
    <>
    <section className="view">
      <div className="wave" />
      <div className="flex items-center justify-between mt-0.5">
        <b className="text-[16px]">Dừng 30 Giây</b>
        <button className="w-10 h-10 rounded-full bg-brand-soft text-brand-ink font-bold text-[15px] grid place-items-center shadow-[0_0_0_2px_#fff]" aria-label="Tài khoản" onClick={() => go('account')}>
          {initials || <MoIcon name="family" size={22} />}
        </button>
      </div>
      {pet ? (
        <PetPanel pet={pet} onBubble={onBubble} />
      ) : (
        <div className="flex flex-col items-center text-center gap-1.5 mt-2 mb-5">
          <Tofu mood="calm" size={96} />
          <h1 className="text-[22px] font-bold leading-snug">Người lạ + tiền + gấp<br />= <em className="not-italic text-brand">dừng 30 giây</em></h1>
        </div>
      )}
      <button className="btn btn-primary mb-3" onClick={() => go('check')}>Kiểm tra tin nhắn</button>
      {pet?.today && (
        <button className={`today ${pet.today.done ? 'done' : ''}`} onClick={() => openCard(pet.today!.lessonId)}>
          <MoIcon name={pet.today.icon} size={40} />
          <span className="flex-1 text-left">
            <small>Bài hôm nay</small>
            <b>{pet.today.title}</b>
          </span>
          {pet.today.done ? <span className="today-badge ok"><Check size={14} strokeWidth={3} />Xong</span> : <span className="today-badge">x2 KN</span>}
        </button>
      )}
      <div className="card grid grid-cols-4 !py-3 !px-2">
        {[
          { icon: 'check', label: 'Chat Tofu', act: () => go('check') },
          { icon: 'family', label: 'Người thân', act: share },
          { icon: 'report', label: 'Báo số lừa', act: () => { setChatIntent('report'); go('check'); } },
          { icon: 'siren', label: 'Lỡ chuyển', act: () => go('golden') },
        ].map((q) => (
          <button key={q.label} className="flex flex-col items-center gap-2 text-[13px] py-1.5 rounded-xl active:bg-bg" onClick={q.act}>
            <MoIcon name={q.icon} />
            {q.label}
          </button>
        ))}
      </div>
      <div className="card flex items-center gap-3 !py-3">
        <MoIcon name="hand" size={32} />
        <b className="flex-1 text-[15px] font-semibold">Lời hứa 30 giây</b>
        <button
          className={`toggle ${pledge ? 'on' : ''}`}
          aria-label="Lời hứa 30 giây"
          onClick={() => {
            localStorage.setItem('dung30s.pledge', pledge ? 'off' : 'on');
            setPledge(!pledge);
            if (!pledge) notify('Đã hứa: dừng 30 giây trước khi chuyển tiền cho người lạ');
          }}
        />
      </div>
      <div className="flex items-center mx-0.5 mb-2">
        <h3 className="flex-1 text-[17px] font-bold">{forMe ? 'Dành cho bạn' : 'Chiêu mới'}</h3>
        <button className="text-brand font-semibold text-[14px] min-h-9" onClick={() => go('feed')}>Xem hết</button>
      </div>
      <div className="list mb-5">{cards.map((c) => <CardRow key={c.id} card={c} onClick={() => onOpenCard(c)} />)}</div>
      {guides.length > 0 && (
        <>
          <div className="flex items-center mx-0.5 mb-2">
            <h3 className="flex-1 text-[17px] font-bold">Lỡ bị lừa thì làm gì</h3>
            <span className="text-[13px] font-semibold text-ink-3 tabular">{guidesDone}/{guides.length} bài</span>
          </div>
          <div className="list">
            {guides.map((g) => (
              <button key={g.id} className="li" onClick={() => setGuide(g)}>
                <MoIcon name={g.icon} />
                <span className="flex-1">
                  <h4>{g.title}</h4>
                  <span className="flex gap-1.5">
                    <span className="tag tag-g">{g.minutes} phút · 5 câu</span>
                    <ProgressBadge p={progress[g.id]} />
                  </span>
                </span>
              </button>
            ))}
          </div>
        </>
      )}
    </section>
    {guide && <GuideDetail guide={guide} onClose={() => setGuide(null)} />}
    </>
  );
}
