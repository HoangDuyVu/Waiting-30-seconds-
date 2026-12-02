import type { ReactNode } from 'react';

/**
 * MoMo-style content icons: rounded 2.8 strokes, one main colour with a soft tinted fill and one accent.
 * Small navigation icons (back, close, share) use lucide-react instead.
 */
const C = { P: '#00A19B', B: '#0EA5E9', T: '#0FB5AE', O: '#F7851F', R: '#E0364B', V: '#8B5CF6', Y: '#FBBF24', K: '#F43F5E' };
const tint = (c: string) => ({ fill: c, fillOpacity: 0.14, stroke: c });

const ICONS: Record<string, ReactNode> = {
  check: (<><path d="M10 9h22a4 4 0 0 1 4 4v12a4 4 0 0 1-4 4H19l-7 6v-6h-2a4 4 0 0 1-4-4V13a4 4 0 0 1 4-4z" {...tint(C.P)} /><path d="M12 16h14M12 22h7" stroke={C.P} /><circle cx="33" cy="31" r="7" fill="#fff" stroke={C.B} /><path d="M38 36l4.5 4.5" stroke={C.B} /></>),
  siren: (<><path d="M14 35V25a10 10 0 0 1 20 0v10" {...tint(C.R)} /><rect x="9" y="35" width="30" height="6" rx="3" stroke={C.R} /><path d="M24 5v4M9 11l3 3M39 11l-3 3" stroke={C.O} /><path d="M20 28a4 4 0 0 1 4-4" stroke={C.O} /></>),
  family: (<><path d="M7 22L24 8l17 14v15a4 4 0 0 1-4 4H11a4 4 0 0 1-4-4z" {...tint(C.O)} /><path d="M24 35s-7-4-7-9a3.6 3.6 0 0 1 7-1.6A3.6 3.6 0 0 1 31 26c0 5-7 9-7 9z" fill={C.K} stroke="none" /></>),
  mask: (<><path d="M8 9h22v13a11 11 0 0 1-22 0z" {...tint(C.V)} /><path d="M14 17h3M21 17h3M14 26q5 3.5 10 0" stroke={C.V} /><path d="M33 15h8v11a8 8 0 0 1-13 6.3" stroke={C.P} /></>),
  paste: (<><rect x="10" y="9" width="28" height="33" rx="5" {...tint(C.P)} /><rect x="17" y="5" width="14" height="8" rx="3" fill="#fff" stroke={C.P} /><path d="M17 24h14M17 31h9" stroke={C.B} /></>),
  image: (<><rect x="6" y="9" width="36" height="30" rx="6" {...tint(C.B)} /><path d="M6 32l10-9 9 8 6-5 11 9" stroke={C.B} /><circle cx="31" cy="18" r="4" fill={C.Y} stroke="none" /></>),
  stop: (<><path d="M17 6h14l11 11v14L31 42H17L6 31V17z" {...tint(C.R)} /><path d="M24 15v11" stroke={C.R} /><circle cx="24" cy="32.5" r="2" fill={C.R} stroke="none" /></>),
  phone: (<><path d="M15 7h-4a4 4 0 0 0-4 4c0 16.6 13.4 30 30 30a4 4 0 0 0 4-4v-4l-8-4-4 4c-5-2-9-6-11-11l4-4z" {...tint(C.B)} /><path d="M28 7a13 13 0 0 1 13 13M28 14a6 6 0 0 1 6 6" stroke={C.P} /></>),
  folder: (<><path d="M6 14a4 4 0 0 1 4-4h9l4 5h15a4 4 0 0 1 4 4v17a4 4 0 0 1-4 4H10a4 4 0 0 1-4-4z" {...tint(C.O)} /><path d="M24 21v11M19 27l5 5 5-5" stroke={C.B} /></>),
  doc: (<><path d="M12 6h16l10 10v23a3 3 0 0 1-3 3H12a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z" {...tint(C.B)} /><path d="M28 6v10h10" stroke={C.B} /><path d="M15 26h12M15 33h8" stroke={C.P} /></>),
  user: (<><circle cx="24" cy="16" r="8" {...tint(C.P)} /><path d="M8 41a16 16 0 0 1 32 0z" {...tint(C.B)} /></>),
  lock: (<><rect x="9" y="21" width="30" height="21" rx="5" {...tint(C.V)} /><path d="M15 21v-6a9 9 0 0 1 18 0v6" stroke={C.V} /><circle cx="24" cy="30" r="3" fill={C.K} stroke="none" /><path d="M24 33v3" stroke={C.K} /></>),
  shield: (<><path d="M24 5l15 6v11c0 10-6.5 17-15 21C15.5 39 9 32 9 22V11z" {...tint(C.B)} /><path d="M24 16v9" stroke={C.O} /><circle cx="24" cy="31" r="2" fill={C.O} stroke="none" /></>),
  police: (<><path d="M24 5l15 6v11c0 10-6.5 17-15 21C15.5 39 9 32 9 22V11z" {...tint(C.R)} /><path d="M24 15l2.6 5.3 5.8.8-4.2 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8-4.2-4.1 5.8-.8z" fill={C.Y} stroke="none" /></>),
  job: (<><rect x="6" y="14" width="36" height="26" rx="5" {...tint(C.O)} /><path d="M17 14v-3a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v3" stroke={C.O} /><path d="M6 25h36" stroke={C.O} /><circle cx="24" cy="25" r="3.5" fill={C.K} stroke="none" /></>),
  tutor: (<><path d="M4 18L24 9l20 9-20 9z" {...tint(C.V)} /><path d="M12 22v9c0 3 5.4 6 12 6s12-3 12-6v-9" stroke={C.V} /><path d="M44 18v10" stroke={C.K} /></>),
  loan: (<><circle cx="24" cy="24" r="17" {...tint(C.T)} /><path d="M28.5 18.5c-1-1.5-2.7-2.3-4.5-2.3-2.8 0-4.5 1.6-4.5 3.6 0 4.7 9.5 2.6 9.5 7.6 0 2.1-2 3.8-5 3.8-2.2 0-4-.9-5-2.5M24 13v3M24 31v3" stroke={C.O} /></>),
  bag: (<><path d="M10 16h28l-2 24a3 3 0 0 1-3 3H15a3 3 0 0 1-3-3z" {...tint(C.K)} /><path d="M18 20v-6a6 6 0 0 1 12 0v6" stroke={C.B} /></>),
  hotel: (<><rect x="9" y="6" width="30" height="36" rx="4" {...tint(C.B)} /><path d="M16 14h4M28 14h4M16 22h4M28 22h4" stroke={C.B} /><path d="M20 42v-8h8v8" stroke={C.R} /></>),
  store: (<><path d="M8 20v17a4 4 0 0 0 4 4h24a4 4 0 0 0 4-4V20" {...tint(C.O)} /><path d="M5 13l4-7h30l4 7v2a5 5 0 0 1-9.5 2 5 5 0 0 1-9.5 0 5 5 0 0 1-9.5 0A5 5 0 0 1 5 15z" stroke={C.P} /><path d="M20 41v-9h8v9" stroke={C.B} /></>),
  pin: (<><path d="M24 43s14-12.5 14-24a14 14 0 0 0-28 0c0 11.5 14 24 14 24z" {...tint(C.K)} /><circle cx="24" cy="19" r="5" stroke={C.B} /></>),
  chart: (<><rect x="6" y="6" width="36" height="36" rx="7" {...tint(C.V)} /><path d="M13 32l8-8 6 5 9-11" stroke={C.O} /><path d="M30 18h6v6" stroke={C.O} /></>),
  heart: (<><path d="M24 41S6 30 6 17.5A9.5 9.5 0 0 1 24 13a9.5 9.5 0 0 1 18 4.5C42 30 24 41 24 41z" {...tint(C.K)} /><path d="M15 19a5 5 0 0 1 5-4" stroke={C.O} /></>),
  chat: (<><path d="M8 10h24a4 4 0 0 1 4 4v12a4 4 0 0 1-4 4H18l-7 6v-6H8a4 4 0 0 1-4-4V14a4 4 0 0 1 4-4z" {...tint(C.B)} /><path d="M40 18h1a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3h-1v5l-6-5h-8" stroke={C.P} /></>),
  alert: (<><path d="M24 6L4 41h40z" {...tint(C.O)} /><path d="M24 19v10" stroke={C.R} /><circle cx="24" cy="34.5" r="2" fill={C.R} stroke="none" /></>),
  bot: (<><path d="M42 7L6 21l13 5 5 14z" {...tint(C.T)} /><path d="M19 26L42 7" stroke={C.B} /></>),
  hand: (<><path d="M16 24V12a3 3 0 0 1 6 0v9M22 20V9a3 3 0 0 1 6 0v12M28 21v-8a3 3 0 0 1 6 0v13c0 8-5 14-13 14-5 0-8-2-11-6l-5-7a3 3 0 0 1 5-3.5l4 4.5" {...tint(C.P)} /><circle cx="40" cy="10" r="6" stroke={C.O} /><path d="M40 7v3l2 1.5" stroke={C.O} /></>),
  trash: (<><path d="M8 13h32" stroke={C.R} /><path d="M18 13V9a3 3 0 0 1 3-3h6a3 3 0 0 1 3 3v4" stroke={C.R} /><path d="M11 13l2 26a3 3 0 0 0 3 3h16a3 3 0 0 0 3-3l2-26" {...tint(C.R)} /><path d="M20 21v13M28 21v13" stroke={C.O} /></>),
  transfer: (<><rect x="5" y="14" width="32" height="25" rx="6" {...tint(C.P)} /><path d="M5 22h32" stroke={C.P} /><path d="M11 31h7" stroke={C.P} /><circle cx="36" cy="14" r="8.5" fill="#fff" stroke={C.O} /><path d="M32 14h8M37 10.5l3.5 3.5-3.5 3.5" stroke={C.O} /></>),
  bank: (<><path d="M5 18L24 7l19 11z" {...tint(C.T)} /><path d="M11 22v13M19 22v13M29 22v13M37 22v13" stroke={C.T} /><path d="M6 41h36" stroke={C.O} /><circle cx="24" cy="14" r="2" fill={C.O} stroke="none" /></>),
  hospital: (<><rect x="7" y="7" width="34" height="34" rx="8" {...tint(C.R)} /><path d="M24 15v18M15 24h18" stroke={C.R} strokeWidth={4.5} /><circle cx="37" cy="11" r="5" fill={C.Y} stroke="none" /></>),
  report: (<><path d="M10 6v36" stroke={C.R} /><path d="M10 8h24l-5 8 5 8H10" {...tint(C.R)} /></>),
};

export function MoIcon({ name, size = 40 }: { name: string; size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" fill="none" strokeWidth={2.8} strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" style={{ flex: 'none', display: 'block' }}>
      {ICONS[name] ?? ICONS.alert}
    </svg>
  );
}
