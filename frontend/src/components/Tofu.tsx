import { useId } from 'react';

export type Mood = 'calm' | 'think' | 'alert' | 'happy';

/**
 * Tofu, the mascot: the white British Shorthair from Tofu Lingo, wearing a gold scarf instead of the
 * graduation cap ("chú mèo canh giờ vàng"). Four moods; "alert" holds a DỪNG sign. Decorative.
 */
/** Things Tofu wears as it grows: a bow as a kitten, the gold scarf from "Mèo lớn", a star badge, then a crown. */
export type Gear = { scarf?: boolean; bow?: boolean; star?: boolean; crown?: boolean };

export function Tofu({ mood = 'calm', size = 64, gear = {} }: { mood?: Mood; size?: number; gear?: Gear }) {
  const { scarf = true, bow = false, star = false, crown = false } = gear;
  const id = useId().replace(/:/g, '');
  const fur = `f${id}`;
  const iris = `i${id}`;
  const alert = mood === 'alert';
  const width = alert ? Math.round((size * 300) / 248) : size;
  return (
    <svg width={width} height={size} viewBox={alert ? '132 84 300 304' : '132 84 248 304'} aria-hidden="true" style={{ display: 'inline-block', overflow: 'visible', flex: 'none' }}>
      <defs>
        <radialGradient id={fur} cx=".5" cy=".38" r=".62"><stop offset=".6" stopColor="#fff" /><stop offset="1" stopColor="#DCE4F2" /></radialGradient>
        <radialGradient id={iris} cx=".5" cy=".42" r=".55"><stop offset="0" stopColor="#FFD27A" /><stop offset=".75" stopColor="#F29A2E" /><stop offset="1" stopColor="#C46A12" /></radialGradient>
      </defs>
      <path d="M146 220q-6-62 18-86q30 14 56 48z" fill={`url(#${fur})`} stroke="#C9D3E6" strokeWidth="3" />
      <path d="M366 220q6-62-18-86q-30 14-56 48z" fill={`url(#${fur})`} stroke="#C9D3E6" strokeWidth="3" />
      <path d="M162 196q-2-34 10-48q18 10 32 30z" fill="#F7B8C8" />
      <path d="M350 196q2-34-10-48q-18 10-32 30z" fill="#F7B8C8" />
      <path d="M256 158c78 0 132 40 140 104 6 50-20 92-68 108-22 8-46 10-72 10s-50-2-72-10c-48-16-74-58-68-108 8-64 62-104 140-104z" fill={`url(#${fur})`} stroke="#C9D3E6" strokeWidth="3" />
      {scarf && (
        <>
          {/* gold scarf */}
          <path d="M170 352q86 34 172 0l8 22q-94 38-188 0z" fill="#F5A524" />
          <path d="M300 366l14 34 18-8-10-30z" fill="#C7820A" />
        </>
      )}
      {star && <path d="M226 352l6 12 13 2-9 9 2 13-12-6-12 6 2-13-9-9 13-2z" fill="#fff" stroke="#C7820A" strokeWidth="2" />}
      {bow && (
        <g>
          <path d="M186 172l-26-16q-8 18 4 30z" fill="#F38BA8" stroke="#E0567F" strokeWidth="3" strokeLinejoin="round" />
          <path d="M186 172l26-16q8 18-4 30z" fill="#F38BA8" stroke="#E0567F" strokeWidth="3" strokeLinejoin="round" />
          <circle cx="186" cy="172" r="7" fill="#E0567F" />
        </g>
      )}
      {crown && (
        <g>
          <path d="M214 150l-6-46 26 24 22-34 22 34 26-24-6 46z" fill="#F5A524" stroke="#C7820A" strokeWidth="4" strokeLinejoin="round" />
          <circle cx="256" cy="132" r="6" fill="#E0364B" />
          <circle cx="226" cy="140" r="4" fill="#00A19B" />
          <circle cx="286" cy="140" r="4" fill="#00A19B" />
        </g>
      )}
      {mood === 'happy' ? (
        <path d="M182 274q26-30 52 0M278 274q26-30 52 0" fill="none" stroke="#1B1B2A" strokeWidth="9" strokeLinecap="round" />
      ) : (
        <>
          <circle cx="208" cy="268" r="28" fill={`url(#${iris})`} />
          <circle cx="304" cy="268" r="28" fill={`url(#${iris})`} />
          {mood === 'think' && (<><ellipse cx="216" cy="262" rx="12" ry="16" fill="#1B1B2A" /><ellipse cx="312" cy="262" rx="12" ry="16" fill="#1B1B2A" /><circle cx="223" cy="252" r="6" fill="#fff" /><circle cx="319" cy="252" r="6" fill="#fff" /></>)}
          {alert && (<><circle cx="208" cy="270" r="14" fill="#1B1B2A" /><circle cx="304" cy="270" r="14" fill="#1B1B2A" /><circle cx="215" cy="262" r="6" fill="#fff" /><circle cx="311" cy="262" r="6" fill="#fff" /><path d="M184 234l40-12M328 234l-40-12" stroke="#8C95AE" strokeWidth="7" strokeLinecap="round" /></>)}
          {mood === 'calm' && (<><ellipse cx="208" cy="270" rx="12" ry="17" fill="#1B1B2A" /><ellipse cx="304" cy="270" rx="12" ry="17" fill="#1B1B2A" /><circle cx="217" cy="257" r="7" fill="#fff" /><circle cx="313" cy="257" r="7" fill="#fff" /></>)}
        </>
      )}
      <ellipse cx="240" cy="320" rx="20" ry="15" fill="#EEF2FA" />
      <ellipse cx="272" cy="320" rx="20" ry="15" fill="#EEF2FA" />
      <path d="M247 302q9-4 18 0l-9 10z" fill="#F38BA8" />
      {alert && <ellipse cx="256" cy="330" rx="9" ry="11" fill="#5B5F78" />}
      {mood === 'think' && <path d="M256 312v6M246 326h20" fill="none" stroke="#5B5F78" strokeWidth="4" strokeLinecap="round" />}
      {mood === 'calm' && <path d="M256 312v6M244 322q12 8 12-4q0 12 12 4" fill="none" stroke="#5B5F78" strokeWidth="4" strokeLinecap="round" />}
      {mood === 'happy' && <path d="M256 312v4M240 320q16 18 32 0" fill="#F38BA8" stroke="#5B5F78" strokeWidth="4" strokeLinecap="round" />}
      <g stroke="#B5BDD2" strokeWidth="3" strokeLinecap="round"><path d="M214 316l-52-6" /><path d="M214 324l-50 6" /><path d="M298 316l52-6" /><path d="M298 324l50 6" /></g>
      <ellipse cx="174" cy="306" rx="16" ry="9" fill="#F9A8C4" opacity=".55" />
      <ellipse cx="338" cy="306" rx="16" ry="9" fill="#F9A8C4" opacity=".55" />
      {mood === 'think' && <g fill="#00A19B"><circle cx="338" cy="118" r="7" /><circle cx="360" cy="108" r="9" opacity=".7" /></g>}
      {alert && (
        <>
          <rect x="380" y="180" width="8" height="70" rx="4" fill="#9AA3B8" />
          <polygon points="417.3,163.8 397.8,183.3 370.2,183.3 350.7,163.8 350.7,136.2 370.2,116.7 397.8,116.7 417.3,136.2" fill="#E0364B" stroke="#fff" strokeWidth="5" />
          <text x="384" y="157" textAnchor="middle" fontFamily="system-ui,sans-serif" fontWeight="900" fontSize="21" fill="#fff">DỪNG</text>
          <ellipse cx="384" cy="248" rx="20" ry="16" fill={`url(#${fur})`} stroke="#C9D3E6" strokeWidth="3" />
        </>
      )}
    </svg>
  );
}
