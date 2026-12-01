import { Calculator, ChevronRight, Share2, X } from 'lucide-react';
import { useState } from 'react';
import type { Card } from '../api';
import { ReactionTests, SourceList } from '../components/Evidence';
import { MoIcon } from '../components/MoIcon';
import { Tofu } from '../components/Tofu';
import { useApp } from '../store';

const PTS: Record<string, string> = { A: 'Nặng', B: '+3', C: '+1' };
const SOURCE: Record<string, string> = { message: 'Trích từ tin nhắn', image: 'Đọc từ ảnh', answer: 'Bạn trả lời', rule: 'Bộ dò phát hiện', reaction: 'Trong câu trả lời của họ' };

/** The full result: level, matched scam, every signal with its quote, the verification step. */
export function Result({ onOpenCard }: { onOpenCard: (c: Card) => void }) {
  const { result: r, go, notify, resultBack } = useApp();
  const [all, setAll] = useState(false);
  if (!r) return <section className="view flow" />;
  const bg = r.level === 3 ? 'bg-danger text-white' : r.level === 2 ? 'bg-warn text-[#3D2800]' : 'bg-info text-white';
  const card = r.cards[0];
  const shown = all ? r.signals : r.signals.slice(0, 3);

  const share = async () => {
    const text = `Dừng 30 Giây: ${r.label}. ${r.advice.headline}. Dấu hiệu: ${r.signals.map((s) => s.name).join('; ')}.`;
    try {
      if (navigator.share) await navigator.share({ title: 'Dừng 30 Giây', text });
      else { await navigator.clipboard.writeText(text); notify('Đã chép kết quả'); }
    } catch { /* cancelled */ }
  };

  return (
    <section className="view flow">
      <div className="navbar">
        <button className="iconbtn" aria-label="Đóng" onClick={() => go(resultBack)}><X size={20} /></button>
        <h2 />
        <button className="iconbtn" aria-label="Chia sẻ" onClick={share}><Share2 size={20} /></button>
      </div>
      <div className={`rounded-[24px] p-[18px] flex gap-2 items-center mb-3 ${bg}`}>
        <div className="flex-1">
          <small className="text-[13px] opacity-90">Mức rủi ro</small>
          <h2 className="text-[26px] font-bold my-0.5">{r.label}</h2>
          <p className="text-[15px] font-semibold">{r.advice.headline}</p>
        </div>
        <Tofu mood={r.level === 3 ? 'alert' : r.level === 2 ? 'think' : 'calm'} size={92} />
      </div>
      {r.verdict && <p className="text-[16px] font-semibold leading-snug mx-1 mb-2">{r.verdict}</p>}
      {r.advice.advice && <p className="text-[15px] text-ink-2 mx-1 mb-3">{r.advice.advice}</p>}

      {card && (
        <button className="card flex items-center gap-3 !py-3 w-full text-left" onClick={() => onOpenCard(card)}>
          <MoIcon name={card.icon} size={36} />
          <span className="flex-1 min-w-0"><small className="block text-[12.5px] text-ink-2">Giống chiêu</small><b className="block text-[15px] font-semibold truncate">{card.title}</b></span>
          <ChevronRight size={18} className="text-ink-3" />
        </button>
      )}

      <div className="card">
        {r.signals.length === 0 && <div><h4 className="text-[15px] font-semibold">Chưa thấy dấu hiệu nào</h4><p className="text-[14px] text-ink-2">Không có nghĩa là an toàn.</p></div>}
        {shown.map((s, i) => (
          <div key={s.code} className={`flex gap-3 py-3 ${i ? 'border-t border-line' : 'pt-0'}`}>
            <span className={`pts ${s.group}`}>{PTS[s.group]}</span>
            <div className="min-w-0">
              <h4 className="text-[15px] font-semibold leading-snug">{s.name}</h4>
              <q className="block mt-1 text-[14px] text-ink-2"><mark>{s.quote}</mark></q>
              <span className="block text-[11.5px] text-ink-3 mt-1">{SOURCE[s.source] ?? s.source}{s.note ? ` · ${s.note}` : ''}</span>
            </div>
          </div>
        ))}
        {r.signals.length > 3 && !all && <button className="text-brand font-semibold text-[14px] min-h-9" onClick={() => setAll(true)}>Xem thêm {r.signals.length - 3} dấu hiệu</button>}
        {r.safetyNet && <p className="text-[13px] text-warn-ink bg-warn-soft rounded-xl px-3 py-2 mt-2">{r.safetyNet}</p>}
        <div className="flex gap-1.5 items-center text-[12.5px] text-ink-3 mt-2">
          <Calculator size={14} />
          Điểm tính bằng luật cố định, không phải AI đoán · {r.mode === 'ai' ? `AI ${r.usage.inputTokens + r.usage.outputTokens} token` : 'bộ dò dự phòng'}
        </div>
      </div>

      {r.sources.length > 0 && <div className="card"><SourceList sources={r.sources} /></div>}

      {r.tests.length > 0 && (
        <div className="card">
          <b className="block text-[15px] mb-1">Thử phản ứng trước khi kết luận</b>
          <ReactionTests tests={r.tests} note={r.testNote} />
        </div>
      )}

      <div className="card flex gap-3 !py-3">
        <MoIcon name="phone" size={36} />
        <span><small className="block text-[12.5px] text-ink-2">Kiểm chứng</small><b className="block text-[15px] font-semibold">{r.advice.verifyStep}</b></span>
      </div>

      <div className="actions duo">
        {r.level === 3 ? (
          <><button className="btn btn-line" onClick={() => go('golden')}>Lỡ chuyển rồi</button><button className="btn btn-primary" onClick={share}>Báo người thân</button></>
        ) : (
          <><button className="btn btn-line" onClick={() => { useApp.getState().setChatResume(null); go('check'); }}>Tin khác</button><button className="btn btn-primary" onClick={share}>Hỏi người thân</button></>
        )}
      </div>
    </section>
  );
}
