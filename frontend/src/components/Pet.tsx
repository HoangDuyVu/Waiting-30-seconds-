import { Flame } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { Bubble, Pet } from '../api';
import { useApp } from '../store';
import { Tofu, type Gear, type Mood } from './Tofu';

/** What Tofu wears and how big it is at each growth stage (0 = kitten ... 4 = guardian). */
const LOOK: { scale: number; gear: Gear }[] = [
  { scale: 0.68, gear: { scarf: false, bow: true } },
  { scale: 0.8, gear: { scarf: false } },
  { scale: 0.9, gear: { scarf: true } },
  { scale: 1, gear: { scarf: true, star: true } },
  { scale: 1, gear: { scarf: true, star: true, crown: true } },
];

export function PetTofu({ stage = 0, mood = 'calm', size = 64 }: { stage?: number; mood?: Mood; size?: number }) {
  const look = LOOK[Math.min(Math.max(stage, 0), LOOK.length - 1)];
  return <Tofu mood={mood} size={Math.round(size * look.scale)} gear={look.gear} />;
}

/** The user's own Tofu at a fixed size (chat avatars): wears what its growth stage wears. */
export function MyTofu({ mood = 'calm', size = 40 }: { mood?: Mood; size?: number }) {
  const stage = useApp((s) => s.pet?.stage ?? 0);
  return <Tofu mood={mood} size={size} gear={LOOK[Math.min(Math.max(stage, 0), LOOK.length - 1)].gear} />;
}

/**
 * Home header: the user's Tofu with a speech bubble over its head. The bubble cycles through reminders
 * (today's lesson, a new scam, an unread guide...); tapping it opens that thing, tapping Tofu shows the next one.
 */
export function PetPanel({ pet, onBubble }: { pet: Pet; onBubble: (b: Bubble) => void }) {
  const [k, setK] = useState(0);
  const [pat, setPat] = useState(false);
  const bubbles = pet.bubbles;
  const b = bubbles.length ? bubbles[k % bubbles.length] : null;

  useEffect(() => {
    if (bubbles.length < 2) return;
    const t = setInterval(() => setK((x) => x + 1), 6000);
    return () => clearInterval(t);
  }, [bubbles.length]);

  const span = pet.nextStageXp != null ? pet.nextStageXp - pet.stageMinXp : 1;
  const into = pet.nextStageXp != null ? pet.xp - pet.stageMinXp : 1;
  const pct = Math.min(100, Math.round((into / span) * 100));

  return (
    <div className="pet">
      {b && (
        <button key={k} className={`pet-bubble ${b.kind !== 'none' ? 'act' : ''}`} onClick={() => onBubble(b)}>
          {b.text}
        </button>
      )}
      <button
        className={`pet-body ${pat ? 'pat' : ''}`}
        aria-label="Vuốt ve Tofu"
        onClick={() => { setPat(true); setK((x) => x + 1); setTimeout(() => setPat(false), 700); }}
      >
        <PetTofu stage={pet.stage} mood={pat ? 'happy' : pet.todayXp > 0 ? 'happy' : 'calm'} size={128} />
      </button>
      <div className="pet-meta">
        <b>{pet.stageName}</b>
        {pet.streak > 0 && <span className="pet-streak"><Flame size={14} />{pet.streak} ngày</span>}
      </div>
      <div className="pet-xp">
        <div className="bar"><i style={{ width: `${pct}%` }} /></div>
        <small className="tabular">{pet.nextStageXp != null ? `${pet.xp}/${pet.nextStageXp} KN` : `${pet.xp} KN · lớn nhất rồi`}</small>
      </div>
    </div>
  );
}
