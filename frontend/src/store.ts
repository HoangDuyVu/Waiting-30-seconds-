import { create } from 'zustand';
import { api, ApiError, tokenStore, type CheckResult, type Me, type Pet, type Progress } from './api';

export type Screen = 'login' | 'onboarding' | 'profile' | 'home' | 'feed' | 'check' | 'result' | 'golden' | 'drill' | 'account' | 'admin' | 'transfer' | 'reels';

/** Screens without the tab bar: focused flows. */
export const FOCUS: Screen[] = ['login', 'onboarding', 'profile', 'check', 'result', 'transfer', 'reels'];

/** The demo transfer Tofu stepped in on, handed to the chat. */
export type TransferDemo = { name: string; amount: number; reasons: string[] };

type State = {
  screen: Screen;
  me: Me | null;
  result: CheckResult | null;
  toast: string | null;
  booting: boolean;
  /** Reading and quiz progress per lesson (scam card or guide). */
  progress: Record<string, Progress>;
  loadProgress: () => Promise<void>;
  putProgress: (lessonId: string, p: Progress) => void;
  /** The user's Tofu: points, growth stage, today's lesson, speech-bubble reminders. */
  pet: Pet | null;
  /** Set by the "Báo số lừa" shortcut (ready to take a report) or the transfer demo (Tofu asks about the transfer). */
  chatIntent: 'report' | 'transfer' | null;
  setChatIntent: (i: 'report' | 'transfer' | null) => void;
  transferDemo: TransferDemo | null;
  setTransferDemo: (t: TransferDemo | null) => void;
  loadPet: () => Promise<void>;
  setPet: (p: Pet) => void;
  go: (s: Screen) => void;
  /** Shows a result; [back] is where its close button returns (the chat, or the history in Tài khoản). */
  setResult: (r: CheckResult | null, back?: Screen) => void;
  resultBack: Screen;
  /** The saved chat the chat screen should reopen on its next mount (back from a result). */
  chatResume: string | null;
  setChatResume: (id: string | null) => void;
  notify: (msg: string) => void;
  refreshMe: () => Promise<Me | null>;
  signIn: (token: string) => Promise<void>;
  signOut: () => void;
  boot: () => Promise<void>;
};

let toastTimer: ReturnType<typeof setTimeout> | undefined;

export const useApp = create<State>((set, get) => ({
  screen: 'login',
  me: null,
  result: null,
  toast: null,
  booting: true,
  progress: {},
  loadProgress: async () => {
    try {
      set({ progress: await api.progress() });
    } catch { /* keep what we have */ }
  },
  putProgress: (lessonId, p) => set({ progress: { ...get().progress, [lessonId]: p } }),
  pet: null,
  chatIntent: null,
  setChatIntent: (chatIntent) => set({ chatIntent }),
  transferDemo: null,
  setTransferDemo: (transferDemo) => set({ transferDemo }),
  loadPet: async () => {
    try {
      set({ pet: await api.pet() });
    } catch { /* keep what we have */ }
  },
  setPet: (pet) => set({ pet }),
  go: (screen) => set({ screen }),
  setResult: (result, resultBack = 'check') => set({ result, resultBack }),
  resultBack: 'check',
  chatResume: null,
  setChatResume: (chatResume) => set({ chatResume }),
  notify: (toast) => {
    clearTimeout(toastTimer);
    set({ toast });
    toastTimer = setTimeout(() => set({ toast: null }), 2200);
  },
  refreshMe: async () => {
    try {
      const me = await api.me();
      set({ me });
      return me;
    } catch (e) {
      if (e instanceof ApiError && e.code === 'auth') get().signOut();
      return null;
    }
  },
  signIn: async (token) => {
    tokenStore.set(token);
    const me = await get().refreshMe();
    set({ screen: me?.profile ? 'home' : 'onboarding' });
  },
  signOut: () => {
    tokenStore.set(null);
    set({ me: null, result: null, progress: {}, pet: null, screen: 'login' });
  },
  boot: async () => {
    if (tokenStore.get()) {
      const me = await get().refreshMe();
      if (me) set({ screen: me.profile ? 'home' : 'onboarding' });
    }
    set({ booting: false });
  },
}));
