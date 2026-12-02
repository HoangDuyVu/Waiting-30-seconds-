import { ChevronRight, Lock, LogOut } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, ApiError, tokenStore, type AiStats, type AuditEntry, type Card, type FeedItem, type ResearchRun } from '../api';
import { clearChats } from '../chats';
import { MoIcon } from '../components/MoIcon';
import { ReportBox } from '../components/Report';
import { AgentFlow, ResearchRunCard } from '../components/ResearchTrace';
import { NavBar } from '../components/ui';
import { useApp } from '../store';

const LV = ['', 'bg-info', 'bg-warn', 'bg-danger'];

export function Account({ onRedoProfile }: { onRedoProfile: () => void }) {
  const { me, go, notify, refreshMe, signOut, signIn, setResult } = useApp();
  const [stats, setStats] = useState<AiStats | null>(null);
  const [upgrade, setUpgrade] = useState(false);
  const [form, setForm] = useState({ name: '', email: '', password: '' });

  useEffect(() => { refreshMe(); api.stats().then(setStats).catch(() => null); }, [refreshMe]);
  if (!me) return <section className="view" />;
  const u = me.usage;
  const initials = me.user.guest ? '' : me.user.name.split(' ').map((w) => w[0]).slice(-2).join('').toUpperCase();

  return (
    <section className="view">
      <NavBar back="home" title="Tài khoản" />
      <div className="card flex items-center gap-3.5">
        <span className="w-14 h-14 rounded-full bg-brand-soft text-brand-ink font-bold text-[20px] grid place-items-center">{initials || <MoIcon name="family" size={28} />}</span>
        <div className="flex-1"><b className="block text-[17px]">{me.user.guest ? 'Khách' : me.user.name}</b><small className="text-[13px] text-ink-2">{me.user.guest ? `${u.limitToday} lượt mỗi ngày` : me.user.email}</small></div>
      </div>

      {me.user.guest && (
        <div className="card">
          {!upgrade ? (
            <button className="btn btn-primary" onClick={() => setUpgrade(true)}>Tạo tài khoản, giữ dữ liệu</button>
          ) : (
            <form className="flex flex-col gap-2.5" onSubmit={async (e) => {
              e.preventDefault();
              try { await signIn((await api.register(form.email, form.password, form.name)).token); notify('Đã tạo tài khoản'); go('account'); } catch (err) { notify(err instanceof ApiError ? err.message : 'Có lỗi'); }
            }}>
              <input className="field" placeholder="Tên của bạn" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
              <input className="field" type="email" placeholder="Email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
              <input className="field" type="password" placeholder="Mật khẩu (ít nhất 8 ký tự)" required value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
              <button className="btn btn-primary">Tạo tài khoản</button>
            </form>
          )}
        </div>
      )}

      <button className="card flex items-center gap-3 !py-3 w-full text-left" onClick={onRedoProfile}>
        <MoIcon name="shield" size={36} />
        <span className="flex-1"><small className="block text-[12.5px] text-ink-2">Mức dễ bị nhắm</small><b className="text-[15px] font-semibold">{me.profile ? `${me.profile.levelLabel} · ${[me.profile.answers.role?.[0], me.profile.answers.city?.[0]].filter(Boolean).join(', ')}` : 'Chưa có hồ sơ'}</b></span>
        <span className="pill-out grid place-items-center">{me.profile ? 'Làm lại' : 'Làm ngay'}</span>
      </button>

      <div className="card">
        <div className="flex items-center mb-2"><h3 className="flex-1 text-[17px] font-bold">Lượt AI hôm nay</h3><span className="text-[14px] font-semibold text-ink-2 tabular">{u.usedToday}/{u.limitToday}</span></div>
        <div className="bar"><i style={{ width: `${Math.min(100, (u.usedToday / u.limitToday) * 100)}%` }} /></div>
        <div className="grid grid-cols-2 gap-2.5 mt-3">
          <div className="bg-bg rounded-xl px-3 py-2"><small className="block text-[12px] text-ink-2">Token tháng này</small><b className="text-[16px] tabular">{u.tokensThisMonth.toLocaleString('vi-VN')}</b></div>
          <div className="bg-bg rounded-xl px-3 py-2"><small className="block text-[12px] text-ink-2">TB mỗi lượt</small><b className="text-[16px] tabular">{u.avgTokensPerAction ? u.avgTokensPerAction.toLocaleString('vi-VN') : '–'}</b></div>
        </div>
        {stats && <p className="text-[12px] text-ink-3 mt-2">{stats.provider === 'anthropic' ? `AI: ${stats.model} · chi phí TB ${stats.avgCostPerActionUsd.toFixed(4)}$/lượt toàn hệ thống` : 'Đang chạy bộ dò dự phòng, chưa tốn token AI'}</p>}
      </div>

      <div className="flex items-center mx-0.5 mb-2"><h3 className="flex-1 text-[17px] font-bold">Lịch sử</h3></div>
      <div className="list">
        {me.history.length ? me.history.map((h) => (
          <button
            key={h.id}
            className="li w-full text-left disabled:opacity-100"
            disabled={!h.hasResult}
            onClick={() => api.historyResult(h.id).then((r) => { setResult(r, 'account'); go('result'); }).catch((e) => notify(e instanceof ApiError ? e.message : 'Chưa mở được kết quả'))}
          >
            <span className={`w-2.5 h-2.5 rounded-full flex-none ${LV[h.level]}`} />
            <span className="flex-1"><h4 className="!mb-0">{h.title}</h4></span>
            <span className="text-[13px] text-ink-2">{new Date(h.at).toLocaleDateString('vi-VN')}</span>
            {h.hasResult && <ChevronRight size={18} className="text-ink-3" />}
          </button>
        )) : <p className="py-4 text-center text-ink-3 text-[14px]">Chưa có lượt kiểm tra</p>}
      </div>
      <p className="flex gap-1.5 items-center justify-center text-[12.5px] text-ink-3 mt-2"><Lock size={13} />Chỉ lưu kết quả, không lưu tin nhắn</p>

      <div id="report-box" className="mt-3"><ReportBox /></div>

      <div className="list mt-1">
        {me.user.role === 'ADMIN' && <button className="li" onClick={() => go('admin')}><MoIcon name="doc" size={32} /><span className="flex-1"><h4 className="!mb-0">Quản trị: thẻ nháp, nghiên cứu, nhật ký</h4></span><ChevronRight size={18} className="text-ink-3" /></button>}
        {!me.user.guest && <Settings />}
        <button className="li" onClick={async () => {
          if (!confirm('Xóa toàn bộ lịch sử, chat đã lưu, hồ sơ và báo cáo của bạn? Không hoàn tác được.')) return;
          await api.wipe(); clearChats(me.user.id); await refreshMe(); notify('Đã xóa dữ liệu');
        }}><MoIcon name="trash" size={32} /><span className="flex-1"><h4 className="!mb-0">Xóa dữ liệu của tôi</h4></span><ChevronRight size={18} className="text-ink-3" /></button>
        {!me.user.guest && !me.locked && <DeleteAccount />}
      </div>
      <button className="btn btn-line mt-4 !text-danger" onClick={signOut}><LogOut size={18} />{me.user.guest ? 'Thoát chế độ dùng thử' : 'Đăng xuất'}</button>
    </section>
  );
}

/** A row of the account list that opens a small form under it. */
function Row({ icon, title, open, onToggle, danger, children }: { icon: string; title: string; open: boolean; onToggle: () => void; danger?: boolean; children: React.ReactNode }) {
  return (
    <>
      <button className="li" onClick={onToggle}>
        <MoIcon name={icon} size={32} />
        <span className="flex-1"><h4 className={`!mb-0 ${danger ? 'text-danger' : ''}`}>{title}</h4></span>
        <ChevronRight size={18} className={`text-ink-3 transition-transform ${open ? 'rotate-90' : ''}`} />
      </button>
      {open && <div className="pb-4">{children}</div>}
    </>
  );
}

/** Name and password. The shared judges' account keeps its password (the server refuses too). */
function Settings() {
  const { me, notify, refreshMe } = useApp();
  const [open, setOpen] = useState<'name' | 'pw' | null>(null);
  const [name, setName] = useState('');
  const [pw, setPw] = useState({ current: '', next: '', again: '' });
  const [busy, setBusy] = useState(false);
  if (!me) return null;
  const toggle = (k: 'name' | 'pw') => { setOpen(open === k ? null : k); setName(me.user.name); setPw({ current: '', next: '', again: '' }); };
  const run = async (fn: () => Promise<void>) => {
    setBusy(true);
    try { await fn(); } catch (e) { notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé'); } finally { setBusy(false); }
  };

  return (
    <>
      <Row icon="user" title="Đổi tên" open={open === 'name'} onToggle={() => toggle('name')}>
        <form className="flex flex-col gap-2.5" onSubmit={(e) => { e.preventDefault(); run(async () => { await api.rename(name); await refreshMe(); setOpen(null); notify('Đã đổi tên'); }); }}>
          <input className="field" value={name} maxLength={40} autoComplete="name" placeholder="Tên của bạn" onChange={(e) => setName(e.target.value)} />
          <button className="btn btn-primary" disabled={busy || !name.trim() || name.trim() === me.user.name}>Lưu</button>
        </form>
      </Row>
      {!me.locked && (
        <Row icon="lock" title="Đổi mật khẩu" open={open === 'pw'} onToggle={() => toggle('pw')}>
          <form className="flex flex-col gap-2.5" onSubmit={(e) => {
            e.preventDefault();
            if (pw.next !== pw.again) { notify('Hai mật khẩu mới chưa khớp'); return; }
            run(async () => {
              const r = await api.changePassword(pw.current, pw.next);
              tokenStore.set(r.token);
              await refreshMe();
              setOpen(null);
              notify('Đã đổi mật khẩu, máy khác đã đăng xuất');
            });
          }}>
            <input className="field" type="password" required autoComplete="current-password" placeholder="Mật khẩu hiện tại" value={pw.current} onChange={(e) => setPw({ ...pw, current: e.target.value })} />
            <input className="field" type="password" required minLength={8} autoComplete="new-password" placeholder="Mật khẩu mới (ít nhất 8 ký tự)" value={pw.next} onChange={(e) => setPw({ ...pw, next: e.target.value })} />
            <input className="field" type="password" required minLength={8} autoComplete="new-password" placeholder="Nhập lại mật khẩu mới" value={pw.again} onChange={(e) => setPw({ ...pw, again: e.target.value })} />
            <button className="btn btn-primary" disabled={busy}>Đổi mật khẩu</button>
          </form>
        </Row>
      )}
    </>
  );
}

/** Deletes the account and all its data, after the password. */
function DeleteAccount() {
  const { me, notify, signOut } = useApp();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  if (!me) return null;
  return (
    <Row icon="stop" title="Xóa tài khoản" danger open={open} onToggle={() => { setOpen(!open); setPassword(''); }}>
      <form className="flex flex-col gap-2.5" onSubmit={async (e) => {
        e.preventDefault();
        if (!confirm('Xóa hẳn tài khoản cùng lịch sử, hồ sơ, báo cáo và Tofu của bạn? Không hoàn tác được.')) return;
        setBusy(true);
        try {
          await api.deleteAccount(password);
          clearChats(me.user.id);
          signOut();
          notify('Đã xóa tài khoản');
        } catch (err) { notify(err instanceof ApiError ? err.message : 'Có lỗi, thử lại nhé'); } finally { setBusy(false); }
      }}>
        <p className="text-[13.5px] text-ink-2">Xóa hẳn tài khoản và mọi dữ liệu. Nhập mật khẩu để xác nhận.</p>
        <input className="field" type="password" required autoComplete="current-password" placeholder="Mật khẩu" value={password} onChange={(e) => setPassword(e.target.value)} />
        <button className="btn btn-line !text-danger" disabled={busy || !password}>Xóa tài khoản</button>
      </form>
    </Row>
  );
}

/** Team page: the card-curator agent drafts a card from an article, a person reviews and publishes it. */
const ADMIN_TABS = ['Thẻ nháp', 'Lướt tin', 'Nghiên cứu', 'Cộng đồng', 'Nhật ký'] as const;

/**
 * Team-only screen. Every action here is also checked on the server (RBAC): drafts and publishing, the daily research
 * agent, shared cases that fit no card, and the audit log of guard decisions and refused tool calls.
 */
export function Admin() {
  const { notify } = useApp();
  const [tab, setTab] = useState<(typeof ADMIN_TABS)[number]>('Thẻ nháp');
  const [src, setSrc] = useState('');
  const [drafts, setDrafts] = useState<Card[]>([]);
  const [runs, setRuns] = useState<ResearchRun[]>([]);
  const [cases, setCases] = useState<{ id: string; story: string; signals: string[]; at: string }[]>([]);
  const [audit, setAudit] = useState<{ total24h: number; blocked24h: number; recent: AuditEntry[] } | null>(null);
  const [busy, setBusy] = useState(false);
  const [pending, setPending] = useState<FeedItem[]>([]);
  const [rejected, setRejected] = useState<FeedItem[]>([]);
  const [showRejected, setShowRejected] = useState(false);
  const [link, setLink] = useState('');
  // Which research run is open (null: the newest). While a run is going, the tab refreshes every 3 s to show its steps live.
  const [openRun, setOpenRun] = useState<string | null>(null);
  const researching = tab === 'Nghiên cứu' && runs.some((r) => r.status === 'RUNNING');
  useEffect(() => {
    if (!researching) return;
    const t = setInterval(() => api.admin.research().then(setRuns).catch(() => null), 3000);
    return () => clearInterval(t);
  }, [researching]);

  const fail = (e: unknown) => notify(e instanceof ApiError ? e.message : 'Có lỗi');
  const load = () => {
    api.admin.drafts().then(setDrafts).catch(() => setDrafts([]));
    api.admin.research().then(setRuns).catch(() => setRuns([]));
    api.admin.newCases().then(setCases).catch(() => setCases([]));
    api.admin.audit().then(setAudit).catch(() => setAudit(null));
    api.admin.feedPending().then(setPending).catch(() => setPending([]));
    api.admin.feedRejected().then(setRejected).catch(() => setRejected([]));
  };
  useEffect(load, []);

  return (
    <section className="view">
      <NavBar back="account" title="Quản trị" />
      <div className="hscroll mb-3.5">
        {ADMIN_TABS.map((t) => <button key={t} className={`chip ${t === tab ? 'on' : ''}`} onClick={() => setTab(t)}>{t}</button>)}
      </div>

      {tab === 'Thẻ nháp' && (
        <>
          <textarea className="w-full h-28 rounded-2xl border-2 border-line p-3 text-[15px] resize-none outline-none bg-surface focus:border-brand" placeholder="Dán link bài cảnh báo (trang chính thức) hoặc nội dung bài" value={src} onChange={(e) => setSrc(e.target.value)} />
          <button className="btn btn-primary my-3" disabled={!src.trim() || busy} onClick={async () => {
            setBusy(true);
            try {
              const isUrl = /^https?:\/\//.test(src.trim());
              const j = await api.admin.draft(isUrl ? { url: src.trim() } : { text: src });
              notify(j.possibleDuplicates?.length ? `Có thể trùng: ${j.possibleDuplicates[0]}` : 'Đã tạo thẻ nháp');
              setSrc(''); load();
            } catch (e) { fail(e); } finally { setBusy(false); }
          }}>{busy ? 'Agent đang đọc…' : 'Tạo thẻ nháp'}</button>
          <div className="list">
            {drafts.length ? drafts.map((c) => (
              <div key={c.id} className="li items-start">
                <MoIcon name={c.icon} />
                <span className="flex-1"><h4>{c.title}</h4><p className="text-[13px] text-ink-2">{c.summary}</p><span className="text-[12px] text-ink-3">{c.signals.join(', ')} · {c.sourceName}</span></span>
                <button className="pill-out" onClick={async () => { try { await api.admin.publish(c.id); notify('Đã đăng'); load(); } catch (e) { fail(e); } }}>Đăng</button>
              </div>
            )) : <p className="py-4 text-center text-ink-3 text-[14px]">Không có thẻ nháp</p>}
          </div>
        </>
      )}

      {tab === 'Lướt tin' && (
        <>
          <p className="text-[13px] text-ink-2 mb-2 mx-0.5">"Lướt tin" chỉ hiện video, reel (YouTube, TikTok). Video agent tìm được và mọi tin người dùng đề xuất chờ duyệt ở đây (Tofu đã sàng lọc sơ bộ): xem nguồn, kênh đăng trước khi duyệt.</p>
          <div className="flex gap-2 mb-3">
            <input className="flex-1 h-11 rounded-xl border-2 border-line px-3 text-[14.5px] outline-none bg-surface focus:border-brand" placeholder="Thêm link video YouTube/TikTok" value={link} onChange={(e) => setLink(e.target.value)} />
            <button className="pill-out !h-11" disabled={!/^https?:\/\//.test(link.trim()) || busy} onClick={async () => {
              setBusy(true);
              try { await api.admin.feedAdd(link.trim()); notify('Đã thêm vào Lướt tin'); setLink(''); load(); } catch (e) { fail(e); } finally { setBusy(false); }
            }}>Thêm</button>
          </div>
          <div className="list">
            {pending.length ? sortPending(pending).map((f) => (
              <FeedReviewRow key={f.id} item={f} actions={<>
                <button className="pill-out !h-9" onClick={async () => { try { await api.admin.feedApprove(f.id); notify('Đã duyệt'); load(); } catch (e) { fail(e); } }}>Duyệt</button>
                <button className="pill-out !h-9 !text-ink-2 !shadow-[inset_0_0_0_1.5px_var(--color-line)]" onClick={async () => { try { await api.admin.feedHide(f.id); notify('Đã ẩn'); load(); } catch (e) { fail(e); } }}>Ẩn</button>
              </>} />
            )) : <p className="py-4 text-center text-ink-3 text-[14px]">Không có tin chờ duyệt</p>}
          </div>
          {rejected.length > 0 && (
            <>
              <button className="w-full text-left text-[13.5px] font-semibold text-ink-2 mt-4 mb-2 mx-0.5" onClick={() => setShowRejected((v) => !v)}>
                {showRejected ? '▾' : '▸'} Đề xuất Tofu đã loại ({rejected.length})
              </button>
              {showRejected && (
                <div className="list">
                  {rejected.map((f) => (
                    <FeedReviewRow key={f.id} item={f} actions={
                      <button className="pill-out !h-9" onClick={async () => { try { await api.admin.feedApprove(f.id); notify('Đã duyệt, tin lên Lướt tin'); load(); } catch (e) { fail(e); } }}>Vẫn duyệt</button>
                    } />
                  ))}
                </div>
              )}
            </>
          )}
        </>
      )}

      {tab === 'Nghiên cứu' && (
        <>
          <div className="card">
            <b className="text-[15px]">Agent nghiên cứu mỗi ngày</b>
            <p className="text-[13px] text-ink-2 mt-1 mb-2.5">6h sáng, Claude tìm cảnh báo lừa đảo mới trên trang chính thức, báo chí và YouTube/TikTok. Mở từng lượt để xem agent nghĩ gì, gọi công cụ nào.</p>
            <AgentFlow />
            <button className="btn btn-soft !h-11 mt-3" disabled={busy || runs.some((r) => r.status === 'RUNNING')} onClick={async () => {
              setBusy(true);
              try { const r = await api.admin.runResearch(); notify(r.status === 'SKIPPED' ? (r.note ?? 'Bỏ qua') : 'Đang chạy, xem từng bước bên dưới'); setOpenRun(r.id); load(); } catch (e) { fail(e); } finally { setBusy(false); }
            }}>{runs.some((r) => r.status === 'RUNNING') ? 'Đang chạy…' : 'Chạy ngay'}</button>
          </div>
          {runs.length ? runs.map((r) => (
            <ResearchRunCard key={r.id} run={r} open={(openRun ?? runs[0]?.id) === r.id} onToggle={() => setOpenRun((openRun ?? runs[0]?.id) === r.id ? '' : r.id)} />
          )) : <p className="py-4 text-center text-ink-3 text-[14px]">Chưa chạy lần nào</p>}
        </>
      )}

      {tab === 'Cộng đồng' && (
        <>
          <p className="text-[13px] text-ink-2 mb-2 mx-0.5">Ca người dùng chia sẻ (đã ẩn danh) chưa khớp thẻ nào: ứng viên chiêu mới.</p>
          <div className="list">
            {cases.length ? cases.map((c) => (
              <div key={c.id} className="li items-start">
                <span className="flex-1"><p className="text-[14px]">{c.story}</p><span className="text-[12px] text-ink-3">{c.signals.join(', ') || 'chưa rõ dấu hiệu'} · {new Date(c.at).toLocaleDateString('vi-VN')}</span></span>
                <button className="pill-out" onClick={async () => { try { await api.admin.caseToDraft(c.id); notify('Đã tạo thẻ nháp'); load(); } catch (e) { fail(e); } }}>Tạo nháp</button>
              </div>
            )) : <p className="py-4 text-center text-ink-3 text-[14px]">Chưa có ca mới</p>}
          </div>
        </>
      )}

      {tab === 'Nhật ký' && audit && (
        <>
          <div className="grid grid-cols-2 gap-2.5 mb-3">
            <div className="card !mb-0"><small className="text-[12px] text-ink-2">24 giờ qua</small><b className="block text-[22px] tabular">{audit.total24h}</b></div>
            <div className="card !mb-0"><small className="text-[12px] text-ink-2">Đã chặn</small><b className="block text-[22px] text-danger tabular">{audit.blocked24h}</b></div>
          </div>
          <div className="list">
            {audit.recent.length ? audit.recent.map((a) => (
              <div key={a.id} className="li items-start">
                <span className={`tag ${a.allowed ? 'tag-g' : 'tag-hot'}`}>{a.allowed ? 'cho phép' : 'chặn'}</span>
                <span className="flex-1"><h4 className="!text-[14px]">{a.actor} · {a.action}</h4><span className="text-[12px] text-ink-3">{a.detail ?? ''} · {new Date(a.createdAt).toLocaleString('vi-VN')}</span></span>
              </div>
            )) : <p className="py-4 text-center text-ink-3 text-[14px]">Chưa có sự kiện</p>}
          </div>
        </>
      )}
    </section>
  );
}

const VERDICT: Record<string, { label: string; cls: string }> = {
  OK: { label: 'Tofu: phù hợp', cls: 'tag-ok' },
  UNSURE: { label: 'Tofu: cần xem kỹ', cls: 'bg-[#fff1d6] text-[#8a5a00]' },
  REJECT: { label: 'Tofu: loại', cls: 'tag-hot' },
};

/** Suggestions the screening agent found fitting first, then the ones to look at closely, then the agent's own finds. */
function sortPending(items: FeedItem[]) {
  const rank = (f: FeedItem) => (f.review?.verdict === 'OK' ? 0 : f.review?.verdict === 'UNSURE' ? 1 : 2);
  return [...items].sort((a, b) => rank(a) - rank(b));
}

/** One item waiting for a decision: what it is, where it comes from, and for a user's suggestion the screening. */
function FeedReviewRow({ item: f, actions }: { item: FeedItem; actions: React.ReactNode }) {
  const v = f.review?.verdict ? VERDICT[f.review.verdict] : null;
  return (
    <div className="li items-start">
      {f.thumbnail ? <img src={f.thumbnail} alt="" referrerPolicy="no-referrer" className="w-14 h-14 rounded-xl object-cover flex-none" /> : <MoIcon name="alert" />}
      <span className="flex-1 min-w-0">
        <span className="flex flex-wrap gap-1.5 mb-1">
          <span className="tag tag-g">{f.kind === 'ARTICLE' ? 'Bài báo' : f.kind === 'REEL' ? 'Reel' : 'Video'}</span>
          {f.foundBy === 'user' ? <span className="tag tag-g">Người dùng đề xuất</span> : <span className="tag tag-g">Agent tìm</span>}
          {v && <span className={`tag ${v.cls}`}>{v.label}{f.review?.by === 'rules' ? ' (luật)' : ''}</span>}
        </span>
        <h4 className="!text-[14px]">{f.title}</h4>
        <a className="text-[12.5px] text-brand underline break-all" href={f.url} target="_blank" rel="noreferrer noopener">{f.sourceName} · {f.host}</a>
        {f.hook && <p className="text-[12.5px] text-ink-2">{f.hook}</p>}
        {f.review?.reason && <p className="text-[12.5px] text-ink-2 mt-1"><b>Lý do:</b> {f.review.reason}</p>}
        {f.review?.note && <p className="text-[12.5px] text-ink-3 mt-0.5 italic">Lời nhắn: “{f.review.note}”</p>}
        {f.card && <p className="text-[12px] text-ink-3 mt-0.5">Gắn thẻ: {f.card.title}</p>}
        <span className="flex gap-2 mt-2">{actions}</span>
      </span>
    </div>
  );
}
