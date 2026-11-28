import { ChevronRight, Lock, LogOut } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, ApiError, type AiStats, type Card } from '../api';
import { MoIcon } from '../components/MoIcon';
import { ReportBox } from '../components/Report';
import { NavBar } from '../components/ui';
import { useApp } from '../store';

const LV = ['', 'bg-info', 'bg-warn', 'bg-danger'];

export function Account({ onRedoProfile }: { onRedoProfile: () => void }) {
  const { me, go, notify, refreshMe, signOut, signIn } = useApp();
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
          <div key={h.id} className="li"><span className={`w-2.5 h-2.5 rounded-full flex-none ${LV[h.level]}`} /><span className="flex-1"><h4 className="!mb-0">{h.title}</h4></span><span className="text-[13px] text-ink-2">{new Date(h.at).toLocaleDateString('vi-VN')}</span></div>
        )) : <p className="py-4 text-center text-ink-3 text-[14px]">Chưa có lượt kiểm tra</p>}
      </div>
      <p className="flex gap-1.5 items-center justify-center text-[12.5px] text-ink-3 mt-2"><Lock size={13} />Chỉ lưu kết quả, không lưu tin nhắn</p>

      <div id="report-box" className="mt-3"><ReportBox /></div>

      <div className="list mt-1">
        {me.user.role === 'ADMIN' && <button className="li" onClick={() => go('admin')}><MoIcon name="doc" size={32} /><span className="flex-1"><h4 className="!mb-0">Duyệt thẻ chiêu trò</h4></span><ChevronRight size={18} className="text-ink-3" /></button>}
        <button className="li" onClick={async () => {
          if (!confirm('Xóa toàn bộ lịch sử, hồ sơ và báo cáo của bạn? Không hoàn tác được.')) return;
          await api.wipe(); await refreshMe(); notify('Đã xóa dữ liệu');
        }}><MoIcon name="trash" size={32} /><span className="flex-1"><h4 className="!mb-0">Xóa dữ liệu của tôi</h4></span><ChevronRight size={18} className="text-ink-3" /></button>
      </div>
      <button className="btn btn-line mt-4 !text-danger" onClick={signOut}><LogOut size={18} />{me.user.guest ? 'Thoát chế độ dùng thử' : 'Đăng xuất'}</button>
    </section>
  );
}

/** Team page: the card-curator agent drafts a card from an article, a person reviews and publishes it. */
export function Admin() {
  const { notify } = useApp();
  const [src, setSrc] = useState('');
  const [drafts, setDrafts] = useState<Card[]>([]);
  const [busy, setBusy] = useState(false);
  const load = () => fetch('/api/admin/cards/drafts', { headers: { Authorization: `Bearer ${localStorage.getItem('dung30s.token')}` } }).then((r) => r.json()).then(setDrafts).catch(() => setDrafts([]));
  useEffect(() => { load(); }, []);
  const post = (path: string, body?: unknown) => fetch('/api/admin/cards' + path, { method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('dung30s.token')}` }, body: body ? JSON.stringify(body) : undefined });

  return (
    <section className="view">
      <NavBar back="account" title="Duyệt thẻ chiêu trò" />
      <textarea className="w-full h-32 rounded-2xl border-2 border-line p-3 text-[15px] resize-none outline-none bg-surface focus:border-brand" placeholder="Dán link bài cảnh báo (trang chính thức) hoặc nội dung bài" value={src} onChange={(e) => setSrc(e.target.value)} />
      <button className="btn btn-primary my-3" disabled={!src.trim() || busy} onClick={async () => {
        setBusy(true);
        const isUrl = /^https?:\/\//.test(src.trim());
        const res = await post('/draft', isUrl ? { url: src.trim() } : { text: src });
        const j = await res.json();
        setBusy(false);
        if (!res.ok) { notify(j.message ?? 'Có lỗi'); return; }
        notify(j.possibleDuplicates?.length ? `Có thể trùng: ${j.possibleDuplicates[0]}` : 'Đã tạo thẻ nháp');
        setSrc(''); load();
      }}>{busy ? 'Agent đang đọc…' : 'Tạo thẻ nháp'}</button>
      <div className="list">
        {drafts.length ? drafts.map((c) => (
          <div key={c.id} className="li items-start">
            <MoIcon name={c.icon} />
            <span className="flex-1"><h4>{c.title}</h4><p className="text-[13px] text-ink-2">{c.summary}</p><span className="text-[12px] text-ink-3">{c.signals.join(', ')} · {c.sourceName}</span></span>
            <button className="pill-out" onClick={async () => { await post(`/${c.id}/publish`); notify('Đã đăng'); load(); }}>Đăng</button>
          </div>
        )) : <p className="py-4 text-center text-ink-3 text-[14px]">Không có thẻ nháp</p>}
      </div>
    </section>
  );
}
