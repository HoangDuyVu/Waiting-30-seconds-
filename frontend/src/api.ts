// Typed client for the Spring Boot backend (/api, proxied by Vite in dev).

export type User = { id: string; name: string; email: string | null; guest: boolean; role: string };
export type Usage = { usedToday: number; limitToday: number; tokensThisMonth: number; avgTokensPerAction: number; costThisMonthUsd: number };
export type Card = {
  id: string; title: string; group: string; summary: string; targets: string[]; steps: string[]; phrases: string[];
  signals: string[]; verify: string; sourceName: string; sourceUrl: string | null; warnedAt: string | null; hot: boolean; icon: string; status: string; relevance?: number | null;
  /** People who shared a real case of this scam in the last 30 days. */
  seen?: number;
  /** Official warnings this card was checked against, and messages to test the other person. */
  sources?: SourceRef[];
  tests?: ReactionTest[];
};
/** An official warning (issuing body, article, link, date yyyy-mm-dd). */
export type SourceRef = { org: string; title: string; url: string; date: string | null };
/** A message to send the other person, and how a scammer usually reacts to it. */
export type ReactionTest = { say: string; ifScam: string };
export type Assessment = { answers: Record<string, string[]>; score: number; level: number; levelLabel: string; reasons: string[]; tags: string[]; topScams: Card[] };
export type HistoryItem = { id: string; kind: string; level: number; title: string; signals: string[]; at: string; hasResult?: boolean };
/** Per-message chat limits (characters, screenshots, image size) and messages per session. */
export type ChatLimits = { maxChars: number; maxImages: number; maxImageKb: number; maxTurns: number };
export type Me = { user: User; usage: Usage; profile: Assessment | null; history: HistoryItem[]; aiMode: 'ai' | 'rules'; limits?: ChatLimits; locked?: boolean };
export type OnboardingQuestion = { key: string; text: string; hint: string; multi: boolean; options: { label: string; icon: string | null; weight: number }[]; more: string[] };

export type QuizQuestion = { q: string; options: string[]; answer: number; why: string; evidence: string | null };
export type Quiz = { lessonId: string; questions: QuizQuestion[]; madeBy: 'ai' | 'rules' | 'team' };
export type Progress = { read: boolean; best: number | null; total: number; attempts: number };
export type Bubble = { text: string; kind: 'card' | 'guide' | 'check' | 'none'; id: string | null };
export type Pet = {
  xp: number; stage: number; stageName: string; stageMinXp: number; nextStageName: string | null; nextStageXp: number | null;
  todayXp: number; streak: number; today: { lessonId: string; title: string; icon: string; done: boolean } | null; bubbles: Bubble[];
};
export type ScoreResult = { correct: number; progress: Progress; xp: XpAward; pet: Pet };
export type ReportKind = 'PHONE' | 'ACCOUNT' | 'LINK';
export type SavedReport = { id: string; kind: ReportKind; value: string; bank: string | null; total: number; already: boolean; at: string };
export type ReportCandidate = { kind: ReportKind; value: string; bank: string | null; total: number };
export type IntakeResult = { isReport: boolean; items: SavedReport[]; reply: string; mode: string };
export type CaseView = { id: string; story: string; signals: string[]; cardId: string | null; cardTitle: string | null; status: string; mode: string; at: string };
export type ResearchRun = { id: string; startedAt: string; finishedAt: string | null; triggerBy: string; found: number; drafted: number; status: string; note: string | null; /** JSON list of TraceStep */ trace: string | null };
/** One line under a research step: a search result, a pick, a filter decision. ok: true passed, false dropped, null neutral. */
export type TraceItem = { label: string; url: string | null; note: string | null; ok: boolean | null };
/** One step of a research run: what the agent thought, which tool it called, what code did next. t, ms: milliseconds (ms null = still running). */
export type TraceStep = { t: number; kind: string; title: string; tool: string | null; text: string | null; items: TraceItem[]; ms: number | null };
/** "Lướt tin": an article, video or reel about a scam, found by the daily research agent. */
export type FeedItem = {
  id: string; kind: 'ARTICLE' | 'VIDEO' | 'REEL'; title: string; hook: string | null; url: string; host: string; sourceName: string;
  thumbnail: string | null; embedUrl: string | null; publishedOn: string | null; foundAt: string; status: 'LIVE' | 'PENDING' | 'HIDDEN' | 'REJECTED';
  card: { id: string; title: string; group: string; icon: string } | null;
  /** Found by the agent today. */
  fresh: boolean;
  /** seed, research, admin or user. */
  foundBy?: string;
  /** Team views only: the suggester's note and the screening agent's verdict. */
  review?: { note: string | null; verdict: 'OK' | 'UNSURE' | 'REJECT' | null; reason: string | null; by: string | null } | null;
};
export type FeedPage = { items: FeedItem[]; newToday: number; total: number };
/** A link a user suggested for "Lướt tin", as its author sees it. */
export type Suggestion = { id: string; url: string; title: string; kind: FeedItem['kind']; host: string; status: 'PENDING' | 'LIVE' | 'HIDDEN' | 'REJECTED'; message: string; at: string };
export type AuditEntry = { id: string; userId: string | null; actor: string; action: string; allowed: boolean; detail: string | null; createdAt: string };
export type Guide = { id: string; title: string; icon: string; minutes: number; summary: string; sections: { title: string; points: string[] }[] };

export type SignalView = { code: string; group: 'A' | 'B' | 'C'; name: string; quote: string; source: 'message' | 'image' | 'answer' | 'rule' | 'reaction'; note: string | null };
export type ProbeQuestion = { id: string; text: string; why: string; covers: string[]; options: { id: string; label: string; signal: string | null }[] };
export type LinkReport = { url: string; host: string; suspicious: boolean; reasons: string[]; officialMatch: string | null };
export type AgentStep = { tool: string; label: string; detail: string | null };
/** How much of the chat session Tofu remembers: `compressed` older messages are merged into one line. */
export type SessionView = { turns: number; maxTurns: number; remembered: number; compressed: number; contextChars: number };
export type CheckStart = { checkId: string; mode: string; summary: string; evidence: SignalView[]; cards: Card[]; questions: ProbeQuestion[]; transcript: string | null; links: LinkReport[]; session: SessionView | null;
  /** Answers from earlier in this chat that count again; their questions are not asked again. */
  reused?: number;
  /** Not a message to check (a greeting, a random photo, spam): show the reply, ask nothing. */
  offTopic?: { kind: string; reply: string } | null;
  /** "Is this number a scam?": community reports for each number or account, answered without questions. */
  lookups?: ReportLookup[] | null };
export type ReportLookup = { value: string; kind: string; reports: number; lastReported: string | null; note: string };
export type ImageIn = { data: string; type: string };
export type Advice = { headline: string; advice: string; verifyStep: string; mode: string };
export type CheckResult = {
  checkId: string; level: 1 | 2 | 3; label: string; points: number; decisive: string[]; signals: SignalView[]; cards: Card[]; advice: Advice;
  safetyNet: string | null; links: LinkReport[]; reports: { value: string; kind: string; reports: number; note: string }[]; mode: string;
  usage: { inputTokens: number; outputTokens: number; llmCalls: number; costUsd: number }; rejectedQuotes: number;
  /** The direct conclusion (built from the evidence and the cited sources), the sources, community count, reaction tests. */
  verdict: string; sources: SourceRef[]; seen: number; tests: ReactionTest[]; testNote: string;
};
export type ReactionResult = {
  checkId: string; previousLevel: 1 | 2 | 3; level: 1 | 2 | 3; label: string; kind: 'EVASIVE' | 'PRESSURE' | 'COOPERATIVE' | 'UNCLEAR';
  verdict: string; newSignals: SignalView[]; mode: string;
};
export type RecoveryFacts = {
  amount: string; time: string; receiverAccount: string; receiverName: string; receiverBank: string; transactionId: string;
  scammerContacts: string[]; scammerLinks: string[]; channel: string; timeline: string[];
};
export type RecoveryCase = { caseId: string; facts: RecoveryFacts; bankScript: string; policeReport: string; steps: { key: string; title: string; body: string }[]; hotlines: { bank: string; phone: string | null; verified: boolean }[]; mode: string };
export type DrillLine = { from: 'scammer' | 'user'; text: string };
export type XpAward = { gained: number; doubled: boolean; grewTo: string | null };
export type DrillView = {
  id: string; scenarioId: string; title: string; lines: DrillLine[]; done: boolean; channel?: 'chat' | 'call';
  debrief: {
    /** won: stopped after the first scam signal; early: refused while messages still looked normal; missed: never stopped. */
    outcome: 'won' | 'early' | 'missed'; won: boolean; turns: number;
    /** The scammer message (1-based) that first showed a signal, and how many replies later the user stopped. */
    flagTurn: number | null; delay: number | null;
    signals: { code: string; name: string; quote: string; turn: string }[]; tip: string; verify: string;
  } | null;
  /** Only on the reply that ended the drill. */
  xp?: XpAward | null; pet?: Pet | null;
};
export type Scenario = {
  id: string; title: string; icon: string;
  /** `call`: a phone-call drill, spoken by the browser voice and answered by voice. */
  channel?: 'chat' | 'call'; caller?: string | null; callerLabel?: string | null; voice?: 'male' | 'female' | null;
};
export type AiStats = { provider: string; model: string; actions: number; llmCalls: number; avgTokensPerAction: number; avgCostPerActionUsd: number; totalCostUsd: number };

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) { super(message); }
}

const TOKEN_KEY = 'dung30s.token';
export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t: string | null) => (t ? localStorage.setItem(TOKEN_KEY, t) : localStorage.removeItem(TOKEN_KEY)),
};

async function req<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' };
  const t = tokenStore.get();
  if (t) headers.Authorization = `Bearer ${t}`;
  let res: Response;
  try {
    res = await fetch('/api' + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError(0, 'network', 'Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại.');
  }
  if (!res.ok) {
    let msg = 'Có lỗi, thử lại nhé';
    let code = 'error';
    try { const j = await res.json(); msg = j.message ?? msg; code = j.code ?? code; } catch { /* empty body */ }
    if (res.status === 401) code = 'auth';
    throw new ApiError(res.status, code, msg);
  }
  const text = await res.text();
  return (text ? JSON.parse(text) : null) as T;
}

/** POST /api/checks streams server-sent events: `step` per agent tool call, then `ready` or `error`. */
async function streamCheck(body: { text: string; images?: ImageIn[]; sessionId?: string }, onStep: (s: AgentStep) => void): Promise<CheckStart> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json', Accept: 'text/event-stream' };
  const t = tokenStore.get();
  if (t) headers.Authorization = `Bearer ${t}`;
  const res = await fetch('/api/checks', { method: 'POST', headers, body: JSON.stringify(body) }).catch(() => {
    throw new ApiError(0, 'network', 'Không kết nối được máy chủ.');
  });
  if (!res.ok || !res.body) {
    let msg = 'Có lỗi, thử lại nhé';
    let code = 'error';
    try { const j = await res.json(); msg = j.message ?? msg; code = j.code ?? code; } catch { /* not JSON */ }
    throw new ApiError(res.status, res.status === 401 ? 'auth' : code, msg);
  }
  const reader = res.body.getReader();
  const dec = new TextDecoder();
  let buf = '';
  let event = 'message';
  let data = '';
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    buf += dec.decode(value, { stream: true });
    let nl: number;
    while ((nl = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, nl).replace(/\r$/, '');
      buf = buf.slice(nl + 1);
      if (line.startsWith('event:')) event = line.slice(6).trim();
      else if (line.startsWith('data:')) data += line.slice(5);
      else if (line === '') {
        if (data) {
          const payload = JSON.parse(data);
          if (event === 'step') onStep(payload);
          else if (event === 'ready') return payload as CheckStart;
          else if (event === 'error') throw new ApiError(429, payload.code, payload.message);
        }
        event = 'message';
        data = '';
      }
    }
  }
  throw new ApiError(0, 'error', 'Kết nối bị ngắt giữa chừng, thử lại nhé');
}

export const api = {
  guest: () => req<{ token: string; user: User }>('POST', '/auth/guest'),
  register: (email: string, password: string, name: string) => req<{ token: string; user: User }>('POST', '/auth/register', { email, password, name }),
  login: (email: string, password: string) => req<{ token: string; user: User }>('POST', '/auth/login', { email, password }),
  me: () => req<Me>('GET', '/me'),
  /** A past result from the history. */
  historyResult: (id: string) => req<CheckResult>('GET', `/history/${id}`),
  wipe: () => req<{ deleted: boolean }>('DELETE', '/me/data'),
  rename: (name: string) => req<User>('PUT', '/me/name', { name }),
  /** Returns a fresh token for this device: other devices are signed out. */
  changePassword: (current: string, next: string) => req<{ token: string; user: User }>('PUT', '/me/password', { current, next }),
  deleteAccount: (password: string) => req<{ deleted: boolean }>('DELETE', '/me', { password }),
  questions: () => req<OnboardingQuestion[]>('GET', '/profile/questions'),
  saveProfile: (answers: Record<string, string[]>) => req<Assessment>('POST', '/profile', { answers }),
  cards: (params: { group?: string; forMe?: boolean; q?: string } = {}) => {
    const p = new URLSearchParams();
    if (params.group) p.set('group', params.group);
    if (params.forMe) p.set('forMe', 'true');
    if (params.q) p.set('q', params.q);
    return req<Card[]>('GET', '/cards' + (p.size ? '?' + p : ''));
  },
  feed: (offset = 0, limit = 10) => req<FeedPage>('GET', `/feed?offset=${offset}&limit=${limit}`),
  suggest: (url: string, note?: string) => req<Suggestion>('POST', '/feed/suggestions', { url, note: note || undefined }),
  mySuggestions: () => req<Suggestion[]>('GET', '/feed/suggestions/mine'),
  check: streamCheck,
  /** `answers`: question id -> tapped option id; `typed`: question id -> an answer written in the user's own words. */
  answer: (id: string, answers: Record<string, string>, typed: Record<string, string> = {}) => req<CheckResult>('POST', `/checks/${id}/answers`, { answers, typed }),
  /** "Thử phản ứng": the test message the user sent and the other person's reply. */
  reaction: (id: string, test: string, reply: string) => req<ReactionResult>('POST', `/checks/${id}/reaction`, { test, reply }),
  recover: (body: { text: string; imageBase64?: string; imageType?: string }) => req<RecoveryCase>('POST', '/recover', body),
  evidenceZip: async (caseId: string) => {
    const res = await fetch(`/api/recover/${caseId}/evidence.zip`, { headers: { Authorization: `Bearer ${tokenStore.get()}` } });
    if (!res.ok) throw new ApiError(res.status, 'error', 'Hồ sơ đã hết hạn');
    return res.blob();
  },
  scenarios: () => req<Scenario[]>('GET', '/drills/scenarios'),
  startDrill: (scenarioId: string) => req<DrillView>('POST', '/drills', { scenarioId }),
  replyDrill: (id: string, text: string) => req<DrillView>('POST', `/drills/${id}/reply`, { text }),
  hangUpDrill: (id: string) => req<DrillView>('POST', `/drills/${id}/hangup`),
  report: (value: string) => req<{ reports: number; note: string }>('POST', '/reports', { value }),
  /** Chat: the agent decides if the message is a report and saves what it names. `force` when the user came to report. */
  reportIntake: (text: string, force = false) => req<IntakeResult>('POST', '/reports/intake', { text, force }),
  /** Finds phone numbers, accounts and links in pasted text. `ai=false` keeps it offline (no tokens). */
  reportExtract: (text: string, ai = true) => req<{ items: ReportCandidate[]; note: string | null; mode: string }>('POST', '/reports/extract', { text, ai }),
  reportBatch: (items: { kind: ReportKind; value: string; bank?: string | null }[], source: 'form' | 'check' | 'chat') => req<SavedReport[]>('POST', '/reports/batch', { items, source }),
  reportUndo: (id: string) => req<{ removed: boolean }>('DELETE', `/reports/${id}`),
  myReports: () => req<SavedReport[]>('GET', '/reports/mine'),
  /** Shares an anonymized account of a scam (only on the user's tap); Undo deletes it. */
  shareCase: (text: string, source: 'golden' | 'check' | 'chat') => req<CaseView>('POST', '/cases', { text, source }),
  undoCase: (id: string) => req<{ removed: boolean }>('DELETE', `/cases/${id}`),
  admin: {
    drafts: () => req<Card[]>('GET', '/admin/cards/drafts'),
    draft: (body: { url?: string; text?: string }) => req<{ card: Card; possibleDuplicates: string[]; mode: string }>('POST', '/admin/cards/draft', body),
    publish: (id: string) => req<Card>('POST', `/admin/cards/${id}/publish`),
    research: () => req<ResearchRun[]>('GET', '/admin/research'),
    runResearch: () => req<ResearchRun>('POST', '/admin/research/run'),
    audit: () => req<{ total24h: number; blocked24h: number; recent: AuditEntry[] }>('GET', '/admin/audit'),
    newCases: () => req<{ id: string; story: string; signals: string[]; at: string }[]>('GET', '/admin/cases/new'),
    feedPending: () => req<FeedItem[]>('GET', '/admin/feed/pending'),
    feedAdd: (url: string) => req<FeedItem>('POST', '/admin/feed', { url }),
    feedApprove: (id: string) => req<FeedItem>('POST', `/admin/feed/${id}/approve`),
    feedHide: (id: string) => req<FeedItem>('POST', `/admin/feed/${id}/hide`),
    feedRejected: () => req<FeedItem[]>('GET', '/admin/feed/rejected'),
    caseToDraft: (id: string) => req<{ card: Card; possibleDuplicates: string[] }>('POST', `/admin/cases/${id}/draft`),
  },
  stats: () => req<AiStats>('GET', '/stats/ai'),
  guides: () => req<Guide[]>('GET', '/guides'),
  /** A lesson's quiz. Cached per lesson: the first call for a new card can take a while (Claude writes it), so screens prefetch. */
  quiz: (lessonId: string) => {
    let p = quizCache.get(lessonId);
    if (!p) {
      p = req<Quiz>('GET', `/lessons/${encodeURIComponent(lessonId)}/quiz`);
      p.catch(() => quizCache.delete(lessonId));
      quizCache.set(lessonId, p);
    }
    return p;
  },
  markRead: (lessonId: string) => req<Progress>('POST', `/lessons/${encodeURIComponent(lessonId)}/read`),
  /** Sends the picked option per question; the server grades them and awards Tofu's points. */
  score: (lessonId: string, answers: number[]) => req<ScoreResult>('POST', `/lessons/${encodeURIComponent(lessonId)}/score`, { answers }),
  pet: () => req<Pet>('GET', '/pet'),
  card: (id: string) => req<Card>('GET', `/cards/${encodeURIComponent(id)}`),
  progress: () => req<Record<string, Progress>>('GET', '/lessons/progress'),
};

const quizCache = new Map<string, Promise<Quiz>>();

/** Reads an image file as base64 (without the data: prefix), shrinking big photos first to save tokens. */
/** Shrinks a screenshot to at most 1568 px on the long side (about 1,600 image tokens) and re-encodes it as JPEG. */
export async function readImage(file: File, maxSide = 1568): Promise<{ base64: string; type: string; preview: string }> {
  const url = URL.createObjectURL(file);
  const img = await new Promise<HTMLImageElement>((ok, fail) => { const i = new Image(); i.onload = () => ok(i); i.onerror = fail; i.src = url; });
  const scale = Math.min(1, maxSide / Math.max(img.width, img.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(img.width * scale);
  canvas.height = Math.round(img.height * scale);
  canvas.getContext('2d')!.drawImage(img, 0, 0, canvas.width, canvas.height);
  URL.revokeObjectURL(url);
  const preview = canvas.toDataURL('image/jpeg', 0.85);
  return { base64: preview.split(',')[1]!, type: 'image/jpeg', preview };
}
