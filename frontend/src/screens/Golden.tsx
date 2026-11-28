import { ArrowLeft, Copy, FileText, FolderDown } from 'lucide-react';
import { ShareCase } from '../components/Report';
import { useRef, useState } from 'react';
import { api, ApiError, readImage, type RecoveryCase } from '../api';
import { MoIcon } from '../components/MoIcon';
import { Tofu } from '../components/Tofu';
import { useApp } from '../store';

const STEP_ICONS: Record<string, string> = { stop: 'stop', bank: 'phone', evidence: 'folder', police: 'doc', lock: 'lock', again: 'shield' };

/** Giờ vàng: describe what happened (or send the receipt), then one step per screen. */
export function Golden() {
  const { go, notify } = useApp();
  const [c, setC] = useState<RecoveryCase | null>(null);
  const [i, setI] = useState(0);
  const [story, setStory] = useState('');
  const [img, setImg] = useState<{ base64: string; type: string; preview: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const [showReport, setShowReport] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);

  const copy = async (t: string, msg: string) => { try { await navigator.clipboard.writeText(t); notify(msg); } catch { notify('Không chép được'); } };

  async function start() {
    setBusy(true);
    try {
      setC(await api.recover({ text: story.trim(), imageBase64: img?.base64, imageType: img?.type }));
      setI(0);
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Có lỗi, thử lại nhé');
    } finally {
      setBusy(false);
    }
  }

  async function download() {
    try {
      const blob = await api.evidenceZip(c!.caseId);
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'goi-chung-cu.zip';
      a.click();
      URL.revokeObjectURL(a.href);
      notify('Đã tải gói chứng cứ');
    } catch (e) {
      notify(e instanceof ApiError ? e.message : 'Không tải được');
    }
  }

  if (!c) {
    return (
      <section className="view flow">
        <div className="navbar"><h2>Giờ vàng</h2></div>
        <div className="flex items-center gap-2.5 mb-3.5"><Tofu mood="calm" size={48} /><div className="bubble">Bình tĩnh. Kể ngắn chuyện vừa xảy ra, Tofu soạn sẵn mọi thứ.</div></div>
        <textarea
          className="w-full h-[150px] rounded-2xl border-2 border-line p-3.5 text-[16px] leading-normal resize-none outline-none bg-surface focus:border-brand"
          placeholder="Ví dụ: 21h14 tôi chuyển 15 triệu cho STK… tên… theo lời người xưng công an…"
          value={story}
          onChange={(e) => setStory(e.target.value)}
        />
        <button className="h-16 rounded-[14px] bg-surface shadow-[var(--shadow-card)] flex items-center gap-2.5 px-3.5 font-semibold text-[15px] my-3" onClick={() => fileRef.current?.click()}>
          {img ? <img src={img.preview} alt="" className="w-10 h-10 rounded-lg object-cover" /> : <MoIcon name="image" size={30} />}
          {img ? 'Đã chọn ảnh biên lai' : 'Thêm ảnh biên lai hoặc tin nhắn'}
        </button>
        <input ref={fileRef} type="file" accept="image/*" hidden onChange={async (e) => { const f = e.target.files?.[0]; if (f) setImg(await readImage(f)); e.target.value = ''; }} />
        <div className="actions">
          <button className="btn btn-gold" disabled={busy || (!story.trim() && !img)} onClick={start}>{busy ? 'Tofu đang đọc…' : 'Bắt đầu'}</button>
          <p className="text-[12.5px] text-ink-3 text-center">Hồ sơ chỉ giữ 2 giờ để bạn tải về, không lưu lâu dài</p>
        </div>
      </section>
    );
  }

  const step = c.steps[i]!;
  const f = c.facts;
  return (
    <section className="view flow" key={i}>
      <div className="navbar">
        <button className="iconbtn" aria-label="Quay lại" onClick={() => (i > 0 ? setI(i - 1) : setC(null))}><ArrowLeft size={20} /></button>
        <h2>Giờ vàng</h2>
        <span className="text-[14px] font-semibold text-ink-2 tabular">{i + 1}/6</span>
      </div>
      <div className="flex gap-[5px] -mt-1 mb-4">{c.steps.map((_, k) => <i key={k} className="flex-1 h-1.5 rounded" style={{ background: k < i ? 'var(--color-done)' : k === i ? 'var(--color-gold)' : 'var(--color-line)' }} />)}</div>
      <div className="bg-surface rounded-[24px] p-5 shadow-[var(--shadow-card)] flex flex-col items-center text-center gap-2.5">
        <MoIcon name={STEP_ICONS[step.key] ?? 'alert'} size={64} />
        <h2 className="text-[22px] font-bold leading-snug">{step.title}</h2>
        <p className="text-[15px] text-ink-2">{step.body}</p>
        {step.key === 'bank' && (
          <>
            <div className="w-full bg-brand-soft rounded-2xl p-3.5 text-left text-[15px] leading-relaxed text-[#003F3C]">"{c.bankScript}"</div>
            <button className="btn btn-soft" onClick={() => copy(c.bankScript, 'Đã chép câu cần nói')}><Copy size={18} />Chép câu này</button>
            {(f.receiverAccount || f.amount) && (
              <div className="grid grid-cols-2 gap-2 w-full text-left">
                {[['Số tiền', f.amount], ['Thời gian', f.time], ['TK nhận', f.receiverAccount], ['Tên nhận', f.receiverName]].filter(([, v]) => v).map(([k, v]) => (
                  <div key={k} className="bg-bg rounded-xl px-2.5 py-2"><span className="block text-[11.5px] text-ink-2">{k}</span><b className="text-[14px] tabular break-all">{v}</b></div>
                ))}
              </div>
            )}
            <p className="text-[12px] text-ink-3">Gọi số tổng đài in sau thẻ hoặc trên trang chính thức của ngân hàng. Tofu không tự đưa số điện thoại.</p>
          </>
        )}
        {step.key === 'again' && story.trim() && <ShareCase text={story} source="golden" />}
        {step.key === 'evidence' && <button className="btn btn-soft" onClick={download}><FolderDown size={18} />Tải gói chứng cứ</button>}
        {step.key === 'police' && (
          <>
            <button className="btn btn-soft" onClick={() => setShowReport(!showReport)}><FileText size={18} />{showReport ? 'Ẩn đơn' : 'Xem đơn soạn sẵn'}</button>
            {showReport && (
              <>
                <pre className="w-full text-left text-[12.5px] whitespace-pre-wrap bg-bg rounded-xl p-3 max-h-64 overflow-auto font-sans">{c.policeReport}</pre>
                <button className="btn btn-line" onClick={() => copy(c.policeReport, 'Đã chép đơn')}><Copy size={18} />Chép đơn</button>
              </>
            )}
          </>
        )}
      </div>
      <div className="actions">
        <button className="btn btn-primary" onClick={() => (i < 5 ? setI(i + 1) : (notify('Bạn đã làm đủ 6 bước'), setC(null), go('home')))}>{i < 5 ? 'Xong, bước tiếp' : 'Hoàn tất'}</button>
      </div>
    </section>
  );
}
