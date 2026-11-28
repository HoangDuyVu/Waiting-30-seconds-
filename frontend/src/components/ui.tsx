import { ArrowLeft, Check, CheckCircle2, Drama, House, Newspaper, ShieldCheck, Siren } from 'lucide-react';
import type { ReactNode } from 'react';
import type { Card, Progress } from '../api';
import { useApp, type Screen } from '../store';
import { MoIcon } from './MoIcon';

export function NavBar({ title, back, right }: { title?: ReactNode; back?: Screen | (() => void); right?: ReactNode }) {
  const go = useApp((s) => s.go);
  return (
    <div className="navbar">
      {back && (
        <button className="iconbtn" aria-label="Quay lại" onClick={() => (typeof back === 'function' ? back() : go(back))}>
          <ArrowLeft size={20} />
        </button>
      )}
      <h2>{title}</h2>
      {right}
    </div>
  );
}

const TABS: { key: Screen; label: string; icon: ReactNode }[] = [
  { key: 'home', label: 'Trang chủ', icon: <House /> },
  { key: 'feed', label: 'Chiêu mới', icon: <Newspaper /> },
  { key: 'check', label: 'Kiểm tra', icon: <ShieldCheck /> },
  { key: 'golden', label: 'Giờ vàng', icon: <Siren /> },
  { key: 'drill', label: 'Diễn tập', icon: <Drama /> },
];

export function TabBar() {
  const { screen, go } = useApp();
  return (
    <nav className="tabbar" aria-label="Điều hướng chính">
      {TABS.map((t) =>
        t.key === 'check' ? (
          <button key={t.key} className="tab tab-center" onClick={() => go('check')}>
            <span className="fab">{t.icon}</span>
            <span className="lbl">{t.label}</span>
          </button>
        ) : (
          <button key={t.key} className={`tab ${screen === t.key ? 'on' : ''}`} onClick={() => go(t.key)}>
            {t.icon}
            {t.label}
          </button>
        ),
      )}
    </nav>
  );
}

export function Toast() {
  const toast = useApp((s) => s.toast);
  if (!toast) return null;
  return (
    <div className="toast" role="status">
      <CheckCircle2 size={18} color="#7EE2A8" />
      <span>{toast}</span>
    </div>
  );
}

export function CardRow({ card, onClick }: { card: Card; onClick?: () => void }) {
  const p = useApp((s) => s.progress[card.id]);
  return (
    <button className="li" onClick={onClick}>
      <MoIcon name={card.icon} />
      <span className="flex-1">
        <h4>{card.title}</h4>
        <span className="tags">
          {(card.seen ?? 0) >= 3 ? <span className="tag tag-hot">Đang nổi</span> : card.hot && !p ? <span className="tag tag-hot">Mới</span> : <span className="tag tag-g">{card.group}</span>}
          {(card.seen ?? 0) > 0 && <span className="tag tag-g">{card.seen} người gặp</span>}
          <ProgressBadge p={p} />
        </span>
      </span>
    </button>
  );
}

/** Lesson row chip: a green "Hoàn thành" tick with the best score once the quiz is done. */
export function ProgressBadge({ p }: { p?: Progress }) {
  if (!p) return null;
  if (p.best != null) {
    return <span className="tag tag-ok tabular"><Check size={12} strokeWidth={3} className="mr-0.5" />Hoàn thành · {p.best}/{p.total}</span>;
  }
  return p.read ? <span className="tag tag-g">Đã đọc</span> : null;
}
