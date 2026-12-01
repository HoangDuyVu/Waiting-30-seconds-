/**
 * Browser speech for the phone-call drill, with no server and no extra cost:
 * - the caller's voice: Web Speech `speechSynthesis` with a Vietnamese voice when the device has one;
 * - the user's answer: `SpeechRecognition` (Chrome, Edge, Safari; not Firefox), Vietnamese;
 * - call sounds (ringtone, end-of-call tone): generated with Web Audio, no audio files.
 * Every part degrades: no Vietnamese voice → captions only; no recognition or mic refused → typed answers.
 */

/* The recognition API is not in TypeScript's DOM types: just the part used here. */
type RecAlt = { transcript: string };
type RecResult = { isFinal: boolean; 0: RecAlt; length: number };
type RecEvent = { resultIndex: number; results: { length: number; [i: number]: RecResult } };
type Rec = {
  lang: string; interimResults: boolean; continuous: boolean; maxAlternatives: number;
  start(): void; stop(): void; abort(): void;
  onresult: ((e: RecEvent) => void) | null;
  onerror: ((e: { error: string }) => void) | null;
  onend: (() => void) | null;
  onspeechstart: (() => void) | null;
};
type RecCtor = new () => Rec;

function recCtor(): RecCtor | null {
  const w = window as unknown as { SpeechRecognition?: RecCtor; webkitSpeechRecognition?: RecCtor };
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null;
}

export const sttSupported = () => recCtor() !== null;
export const ttsSupported = () => typeof window !== 'undefined' && 'speechSynthesis' in window;

/* ===== Voices ===== */

const isVi = (v: SpeechSynthesisVoice) => v.lang.toLowerCase().replace('_', '-').startsWith('vi');

/** The device's Vietnamese voices. They load asynchronously in Chrome, so wait for them a moment. */
export function loadViVoices(): Promise<SpeechSynthesisVoice[]> {
  if (!ttsSupported()) return Promise.resolve([]);
  const now = speechSynthesis.getVoices();
  if (now.length) return Promise.resolve(now.filter(isVi));
  return new Promise((resolve) => {
    const done = () => { speechSynthesis.removeEventListener('voiceschanged', done); resolve(speechSynthesis.getVoices().filter(isVi)); };
    speechSynthesis.addEventListener('voiceschanged', done);
    setTimeout(done, 1500);
  });
}

/**
 * A voice for the caller. Known names: Edge "HoaiMy" (female) and "NamMinh" (male) natural voices, Windows "An"
 * (male), Apple "Linh" (female), Google "Tiếng Việt" (female). Natural/online voices sound most like a real call.
 */
export function pickVoice(voices: SpeechSynthesisVoice[], gender: 'male' | 'female' | null | undefined): SpeechSynthesisVoice | null {
  if (!voices.length) return null;
  const male = /nam ?minh|\ban\b|male|\bnam\b|minh/i;
  const female = /hoai ?my|linh|female|\bmy\b|google/i;
  const want = gender === 'male' ? male : gender === 'female' ? female : null;
  const score = (v: SpeechSynthesisVoice) =>
    (want && want.test(v.name) ? 4 : 0) + (/natural|online|neural|premium|enhanced/i.test(v.name) ? 2 : 0) + (v.localService ? 0 : 1);
  return [...voices].sort((a, b) => score(b) - score(a))[0];
}

/** Placeholders and symbols a voice would read out literally. */
export function speakable(text: string) {
  return text.replace(/[[\]{}<>*_#"“”]/g, '').replace(/…/g, '.').replace(/\s+/g, ' ').trim();
}

/* ===== Unlocking audio on a tap (iOS Safari and autoplay rules) ===== */

let ctx: AudioContext | null = null;

/** Call inside a click handler: later speech and sounds are then allowed to play. */
export function unlockAudio() {
  try {
    if (!ctx) ctx = new AudioContext();
    if (ctx.state === 'suspended') void ctx.resume();
  } catch { /* no Web Audio */ }
  if (ttsSupported()) {
    const u = new SpeechSynthesisUtterance(' ');
    u.volume = 0;
    speechSynthesis.speak(u);
  }
}

/* ===== Speaking ===== */

// Chrome drops utterances that are garbage-collected before they end: keep references.
const live = new Set<SpeechSynthesisUtterance>();

export type Speaking = { done: Promise<void>; cancel: () => void };

/**
 * Speaks [text] sentence by sentence (long single utterances stall in Chrome). Without a voice, it waits about
 * as long as the line would take to say, so the call keeps a natural rhythm while the captions show it.
 */
export function speak(text: string, voice: SpeechSynthesisVoice | null, opts: { male?: boolean; volume?: number } = {}): Speaking {
  const line = speakable(text);
  let cancelled = false;
  let timer: ReturnType<typeof setTimeout> | undefined;
  if (!voice || !ttsSupported()) {
    const done = new Promise<void>((resolve) => { timer = setTimeout(resolve, Math.max(1400, line.length * 62)); });
    return { done, cancel: () => { cancelled = true; clearTimeout(timer); } };
  }
  const sentences = line.split(/(?<=[.!?])\s+/).filter(Boolean);
  const done = (async () => {
    for (const s of sentences) {
      if (cancelled) return;
      await new Promise<void>((resolve) => {
        const u = new SpeechSynthesisUtterance(s);
        u.voice = voice;
        u.lang = voice.lang;
        u.rate = 1.04;
        u.pitch = opts.male ? 0.9 : 1.05;
        u.volume = opts.volume ?? 1;
        // onend is sometimes never fired: a safety timeout keeps the call moving.
        const safety = setTimeout(finish, 4000 + s.length * 140);
        function finish() { clearTimeout(safety); live.delete(u); resolve(); }
        u.onend = finish;
        u.onerror = finish;
        live.add(u);
        speechSynthesis.speak(u);
      });
    }
  })();
  return { done, cancel: () => { cancelled = true; if (ttsSupported()) speechSynthesis.cancel(); } };
}

/* ===== Listening ===== */

export type HeardError = 'denied' | 'nomic' | 'network' | 'other';
export type Listening = { result: Promise<{ text: string; error?: HeardError }>; stop: () => void; abort: () => void };

/**
 * Listens for one answer in Vietnamese: ends by itself after the user pauses. `text` is empty when nothing was
 * said. [onInterim] gets the words as they are recognised, for the live caption.
 */
export function listen(onInterim: (text: string) => void, onSpeech?: () => void): Listening {
  const Ctor = recCtor();
  if (!Ctor) return { result: Promise.resolve({ text: '', error: 'other' }), stop: () => {}, abort: () => {} };
  const rec = new Ctor();
  rec.lang = 'vi-VN';
  rec.interimResults = true;
  rec.continuous = false;
  rec.maxAlternatives = 1;
  let finals = '';
  let interim = '';
  let error: HeardError | undefined;
  const result = new Promise<{ text: string; error?: HeardError }>((resolve) => {
    rec.onresult = (e) => {
      interim = '';
      for (let i = e.resultIndex; i < e.results.length; i++) {
        const r = e.results[i];
        if (r.isFinal) finals += r[0].transcript + ' ';
        else interim += r[0].transcript;
      }
      onInterim((finals + interim).trim());
    };
    rec.onspeechstart = () => onSpeech?.();
    rec.onerror = (e) => {
      if (e.error === 'not-allowed' || e.error === 'service-not-allowed') error = 'denied';
      else if (e.error === 'audio-capture') error = 'nomic';
      else if (e.error === 'network') error = 'network';
      else if (e.error !== 'no-speech' && e.error !== 'aborted') error = 'other';
    };
    rec.onend = () => resolve({ text: (finals + interim).trim(), error });
  });
  try { rec.start(); } catch { return { result: Promise.resolve({ text: '', error: 'other' }), stop: () => {}, abort: () => {} }; }
  return { result, stop: () => { try { rec.stop(); } catch { /* ended */ } }, abort: () => { try { rec.abort(); } catch { /* ended */ } } };
}

/* ===== Call sounds ===== */

function tone(freq: number, at: number, dur: number, gain = 0.18, type: OscillatorType = 'sine') {
  if (!ctx) return;
  const o = ctx.createOscillator();
  const g = ctx.createGain();
  o.type = type;
  o.frequency.value = freq;
  g.gain.setValueAtTime(0, at);
  g.gain.linearRampToValueAtTime(gain, at + 0.02);
  g.gain.exponentialRampToValueAtTime(0.0001, at + dur);
  o.connect(g).connect(ctx.destination);
  o.start(at);
  o.stop(at + dur + 0.05);
}

/** A marimba-like ringtone (our own melody) and vibration, repeating until stopped. */
export function ring(): () => void {
  let stopped = false;
  const notes = [659, 784, 988, 784, 659, 988];
  const once = () => {
    if (stopped) return;
    if (ctx) {
      const t = ctx.currentTime + 0.05;
      notes.forEach((f, i) => { tone(f, t + i * 0.16, 0.5, 0.16, 'triangle'); tone(f * 2, t + i * 0.16, 0.18, 0.04); });
    }
    try { navigator.vibrate?.([500, 250, 500]); } catch { /* no vibration */ }
  };
  once();
  const id = setInterval(once, 2600);
  return () => { stopped = true; clearInterval(id); try { navigator.vibrate?.(0); } catch { /* no vibration */ } };
}

/** The end-of-call tone: three short 425 Hz beeps, like a Vietnamese line after the other side hangs up. */
export function endTone() {
  if (!ctx) return;
  const t = ctx.currentTime + 0.05;
  for (let i = 0; i < 3; i++) tone(425, t + i * 0.42, 0.24, 0.12);
}
