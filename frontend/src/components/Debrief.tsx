import type { DrillView, XpAward } from '../api';

type Debrief = NonNullable<DrillView['debrief']>;

export function debriefHeadline(b: Debrief) {
  if (b.outcome === 'early') return 'Dừng hơi sớm';
  if (b.outcome === 'missed') return 'Suýt nữa rồi';
  return b.delay ? 'Đã dừng, hơi muộn một chút' : 'Dừng đúng lúc!';
}

/**
 * The end of a call drill, in the same look as the chat drill's result: a coloured result block with the points,
 * Tofu's tip, each signal with the sentence where it first appeared and what the caller said, the card's verify step.
 */
export function CallDebrief({ d, xp }: { d: Debrief; xp: XpAward | null }) {
  return (
    <>
      <div className={`rounded-[14px] px-3.5 py-3 mb-2.5 ${d.won ? 'bg-done text-white' : 'bg-warn text-[#3D2800]'}`}>
        <small className="block text-[12px] opacity-90">Kết quả cuộc gọi</small>
        <b className="block text-[20px] font-bold">{debriefHeadline(d)}</b>
        {xp && xp.gained > 0 && <span className="text-[14px] font-semibold">+{xp.gained} KN{xp.grewTo ? ` · Tofu lớn thành ${xp.grewTo}!` : ''}</span>}
      </div>
      {xp && xp.gained === 0 && <p className="text-[12.5px] text-ink-3 mb-1 mx-0.5">{d.won ? 'Dừng sát dấu hiệu đầu tiên hơn để nhận thêm KN' : 'Dừng đúng lúc để nhận thêm KN'}</p>}
      <p className="text-[14.5px] leading-snug mb-2 mx-0.5 font-medium">{d.tip}</p>
      {d.signals.length > 0 && (
        <ul className="flex flex-col gap-2 mb-2.5 mx-0.5">
          {d.signals.map((s) => (
            <li key={s.code} className="flex gap-2 items-start text-[14px] leading-snug">
              <span className="flex-none text-[11px] font-bold text-ink-2 bg-lip rounded-md px-1.5 py-0.5 mt-0.5 tabular">Câu {s.turn}</span>
              <span className="min-w-0">{s.name}{s.quote && <q className="block text-[12.5px] text-ink-2 mt-0.5">{s.quote}</q>}</span>
            </li>
          ))}
        </ul>
      )}
      {d.verify && <p className="text-[13px] bg-brand-soft text-brand-ink rounded-xl px-3 py-2">{d.verify}</p>}
    </>
  );
}
