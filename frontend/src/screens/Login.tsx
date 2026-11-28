import { Mail } from 'lucide-react';
import { useState } from 'react';
import { api, ApiError } from '../api';
import { Tofu } from '../components/Tofu';
import { useApp } from '../store';

export function Login() {
  const signIn = useApp((s) => s.signIn);
  const [mode, setMode] = useState<'start' | 'login' | 'register'>('start');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [name, setName] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function run(fn: () => Promise<{ token: string }>) {
    setBusy(true);
    setError(null);
    try {
      await signIn((await fn()).token);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="view flow">
      <div className="wave" />
      <div className="flex-1" />
      <div className="flex flex-col items-center text-center gap-1 mb-4">
        <Tofu mood="happy" size={mode === 'start' ? 112 : 84} />
        {mode === 'start' ? (
          <div className="slogan" aria-label="Người lạ cộng tiền cộng gấp bằng dừng 30 giây">
            <div className="eq" aria-hidden>
              <span>Người lạ</span><i>+</i><span>Tiền</span><i>+</i><span>Gấp</span>
            </div>
            <div className="mark" aria-hidden>
              <span>DỪNG</span><b>30</b><span>GIÂY</span>
            </div>
          </div>
        ) : (
          <>
            <h1 className="text-[24px] font-bold mt-2">{mode === 'register' ? 'Tạo tài khoản' : 'Đăng nhập'}</h1>
            <p className="text-ink-2 text-[15px]">Lưu lịch sử, hồ sơ và người thân</p>
          </>
        )}
      </div>
      {mode !== 'start' && (
        <form
          className="flex flex-col gap-2.5"
          onSubmit={(e) => {
            e.preventDefault();
            run(() => (mode === 'login' ? api.login(email, password) : api.register(email, password, name)));
          }}
        >
          {mode === 'register' && <input className="field" placeholder="Tên của bạn" value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" />}
          <input className="field" type="email" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required />
          <input className="field" type="password" placeholder="Mật khẩu (ít nhất 8 ký tự)" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} required />
          {error && <p className="text-danger text-[14px] text-center">{error}</p>}
          <button className="btn btn-primary mt-1" disabled={busy}>{mode === 'login' ? 'Đăng nhập' : 'Tạo tài khoản'}</button>
          <button type="button" className="btn-text" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
            {mode === 'login' ? 'Chưa có tài khoản? Tạo mới' : 'Đã có tài khoản? Đăng nhập'}
          </button>
        </form>
      )}
      <div className="flex-1" />
      {mode === 'start' && (
        <div className="actions">
          {error && <p className="text-danger text-[14px] text-center">{error}</p>}
          <button className="btn btn-primary" disabled={busy} onClick={() => setMode('register')}>Tạo tài khoản</button>
          <button className="btn btn-line" disabled={busy} onClick={() => setMode('login')}><Mail size={18} />Đăng nhập bằng email</button>
          <button className="btn-text" disabled={busy} onClick={() => run(api.guest)}>Dùng thử không cần tài khoản</button>
        </div>
      )}
      {mode !== 'start' && (
        <div className="actions"><button className="btn-text" onClick={() => setMode('start')}>Quay lại</button></div>
      )}
    </section>
  );
}
