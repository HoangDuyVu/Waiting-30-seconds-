/**
 * The two most recent chats with Tofu, kept on this device only (the server keeps just Tofu's short notes of them).
 * Screenshots are not kept: a message that had them shows how many there were.
 */
/** [flow]: a check still waiting for answers to its questions, so they can be answered after reopening. */
export type SavedChat = { id: string; title: string; level: number; at: number; msgs: unknown[]; flow?: unknown };

const KEEP = 2;
const key = (userId: string) => `dung30s.chats.${userId}`;

export function loadChats(userId: string): SavedChat[] {
  try {
    const list = JSON.parse(localStorage.getItem(key(userId)) ?? '[]') as SavedChat[];
    return Array.isArray(list) ? list : [];
  } catch {
    return [];
  }
}

export function saveChat(userId: string, chat: SavedChat) {
  const list = [chat, ...loadChats(userId).filter((c) => c.id !== chat.id)].sort((a, b) => b.at - a.at).slice(0, KEEP);
  try {
    localStorage.setItem(key(userId), JSON.stringify(list));
  } catch {
    // Storage full: keep only this chat.
    try { localStorage.setItem(key(userId), JSON.stringify([chat])); } catch { /* give up quietly */ }
  }
}

export function clearChats(userId: string) {
  localStorage.removeItem(key(userId));
}

/** "5 phút trước", "Hôm qua", "12/11". */
export function ago(at: number): string {
  const m = Math.round((Date.now() - at) / 60000);
  if (m < 1) return 'Vừa xong';
  if (m < 60) return `${m} phút trước`;
  const h = Math.round(m / 60);
  if (h < 24) return `${h} giờ trước`;
  if (h < 48) return 'Hôm qua';
  return new Date(at).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit' });
}
