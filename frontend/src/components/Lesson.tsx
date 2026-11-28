import { Check, RotateCcw, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, type Guide, type Quiz, type ScoreResult } from '../api';
import { useApp } from '../store';
import { MoIcon } from './MoIcon';
import { PetTofu } from './Pet';
import { Tofu } from './Tofu';
import { NavBar } from './ui';

/**
 * The bottom bar of a lesson: "Đã đọc xong" before the quiz, then the best score and a retry.
 * Starts loading the quiz as soon as the lesson opens so it is ready when the reader gets to the end.
 */
export function ReadDoneBar({ lessonId, onQuiz }: { lessonId: string; onQuiz: () => void }) {
  const { progress, putProgress, notify } = useApp();
  const p = progress[lessonId];
  useEffect(() => { api.quiz(lessonId).catch(() => {}); }, [lessonId]);

  async function done() {
    try {
      putProgress(lessonId, await api.markRead(lessonId));
    } catch {
      notify('Không lưu được, vẫn làm trắc nghiệm nhé');
    }
    onQuiz();
  }

  return (
    <div className="actions">
      {p?.best != null ? (
        <button className="btn btn-line" onClick={onQuiz}><RotateCcw size={18} />Làm lại trắc nghiệm · {p.best}/{p.total}</button>
      ) : (
        <button className="btn btn-primary" onClick={done}><Check size={20} strokeWidth={2.6} />Đã đọc xong</button>
      )}
    </div>
  );
}

const PRAISE = ['Chuẩn rồi!', 'Giỏi quá!', 'Đúng luôn!', 'Tofu phục bạn!', 'Chính xác!'];

/** Five multiple-choice questions, one per screen, with the answer and a one-line reason after each pick. */
export function QuizSheet({ lessonId, onClose }: { lessonId: string; onClose: () => void }) {
  const { putProgress, notify, setPet, pet } = useApp();
  const [quiz, setQuiz] = useState<Quiz | null>(null);
  const [picks, setPicks] = useState<number[]>([]);
  const [scored, setScored] = useState<ScoreResult | null>(null);
  const [failed, setFailed] = useState(false);
  const [i, setI] = useState(0);
  const [picked, setPicked] = useState<number | null>(null);
  const [right, setRight] = useState(0);
  const [done, setDone] = useState(false);

  useEffect(() => {
    api.quiz(lessonId).then(setQuiz).catch(() => setFailed(true));
  }, [lessonId]);

  if (failed) {
    return (
      <section className="view flow over !z-50">
        <NavBar back={onClose} />
        <div className="flex-1 flex flex-col items-center justify-center gap-3 text-center">
          <Tofu mood="think" size={96} />
          <p className="text-[15px] text-ink-2">Chưa tải được câu hỏi</p>
          <button className="pill-out" onClick={() => { setFailed(false); api.quiz(lessonId).then(setQuiz).catch(() => setFailed(true)); }}>Thử lại</button>
        </div>
      </section>
    );
  }

  if (!quiz) {
    return (
      <section className="view flow over !z-50">
        <NavBar back={onClose} />
        <div className="flex-1 flex flex-col items-center justify-center gap-3">
          <Tofu mood="think" size={96} />
          <div className="bubble flex items-center gap-2">Tofu đang soạn câu hỏi<span className="dots"><i /><i /><i /></span></div>
        </div>
      </section>
    );
  }

  const total = quiz.questions.length;

  if (done) {
    const shown = scored?.correct ?? right;
    const mood = shown === total ? 'happy' : shown >= 3 ? 'calm' : 'think';
    const line = shown === total ? 'Bạn nhớ bài rất chắc!' : shown >= 3 ? 'Khá lắm, xem lại câu sai nhé' : 'Đọc lại bài một lần nữa nhé';
    const xp = scored?.xp;
    return (
      <section className="view flow over !z-50">
        <NavBar back={onClose} />
        <div className="flex-1 flex flex-col items-center justify-center gap-2 text-center">
          {xp?.grewTo && <div className="grow-note">Tofu đã lớn thành <b>{xp.grewTo}</b>!</div>}
          <PetTofu stage={scored?.pet.stage ?? pet?.stage ?? 0} mood={mood} size={128} />
          <div className="quiz-score tabular"><b>{shown}</b>/{total}</div>
          <p className="text-[16px] font-semibold">{line}</p>
          {xp && xp.gained > 0 && (
            <div className="xp-chip">+{xp.gained} KN{xp.doubled && <span>x2 bài hôm nay</span>}</div>
          )}
          {xp && xp.gained === 0 && <p className="text-[13px] text-ink-3">Làm đúng nhiều hơn lần trước để nhận thêm KN</p>}
          {quiz.madeBy === 'ai' && <p className="text-[12.5px] text-ink-3">Câu hỏi do Tofu AI soạn từ bài, đã đối chiếu với nội dung bài</p>}
        </div>
        <div className="actions duo">
          <button className="btn btn-line" onClick={() => { setI(0); setPicked(null); setRight(0); setPicks([]); setScored(null); setDone(false); }}><RotateCcw size={18} />Làm lại</button>
          <button className="btn btn-primary" onClick={onClose}>Xong</button>
        </div>
      </section>
    );
  }

  const q = quiz.questions[i];
  const answered = picked != null;
  const correct = picked === q.answer;

  function pick(k: number) {
    if (answered) return;
    setPicked(k);
    setPicks((p) => [...p, k]);
    if (k === q.answer) setRight((r) => r + 1);
  }

  async function next() {
    if (i < total - 1) {
      setI(i + 1);
      setPicked(null);
      return;
    }
    setDone(true);
    try {
      const r = await api.score(lessonId, picks);
      setScored(r);
      putProgress(lessonId, r.progress);
      setPet(r.pet);
    } catch {
      notify('Không lưu được điểm');
    }
  }

  return (
    <section className="view flow over !z-50" key={i}>
      <div className="navbar">
        <button className="iconbtn" aria-label="Đóng" onClick={onClose}><X size={20} /></button>
        <div className="prog">{quiz.questions.map((_, k) => <i key={k} style={{ background: k < i || (k === i && answered) ? 'var(--color-brand)' : undefined }} />)}</div>
        <span className="text-[14px] font-semibold text-ink-2 tabular px-1">{i + 1}/{total}</span>
      </div>
      <div className="flex items-center gap-2.5 mb-2">
        <Tofu mood={!answered ? 'calm' : correct ? 'happy' : 'think'} size={48} />
        <div className="bubble">{!answered ? 'Chọn một đáp án nhé' : correct ? PRAISE[i % PRAISE.length] : 'Chưa đúng rồi'}</div>
      </div>
      <h2 className="text-[20px] font-bold leading-snug my-3">{q.q}</h2>
      <div className="flex flex-col gap-2.5">
        {q.options.map((o, k) => {
          const state = !answered ? '' : k === q.answer ? 'right' : k === picked ? 'wrong' : 'dim';
          return (
            <button key={k} className={`opt ${state}`} onClick={() => pick(k)} disabled={answered}>
              <span className="opt-key">{'ABCD'[k]}</span>
              <span className="flex-1">{o}</span>
              {state === 'right' && <Check size={20} strokeWidth={3} />}
              {state === 'wrong' && <X size={20} strokeWidth={3} />}
            </button>
          );
        })}
      </div>
      {answered && (
        <div className={`quiz-why ${correct ? 'ok' : 'no'}`}>
          <MoIcon name={correct ? 'check' : 'alert'} size={28} />
          <p>{q.why}</p>
        </div>
      )}
      <div className="flex-1" />
      {answered && (
        <div className="actions">
          <button className="btn btn-primary" onClick={next}>{i < total - 1 ? 'Câu tiếp' : 'Xem kết quả'}</button>
        </div>
      )}
    </section>
  );
}

/** An after-scam guide: short sections of points, then "Đã đọc xong" and its quiz. */
export function GuideDetail({ guide, onClose }: { guide: Guide; onClose: () => void }) {
  const [quiz, setQuiz] = useState(false);
  return (
    <>
      <section className="view over !z-40">
        <NavBar back={onClose} title="" />
        <div className="flex items-center gap-3 mb-4">
          <MoIcon name={guide.icon} size={48} />
          <div>
            <span className="tag tag-g">Lỡ bị lừa · {guide.minutes} phút đọc</span>
            <h1 className="text-[20px] font-bold leading-snug mt-1">{guide.title}</h1>
          </div>
        </div>
        {guide.sections.map((s) => (
          <div key={s.title} className="card">
            <h3 className={`text-[16px] font-bold mb-2 ${s.title === 'Đừng' ? 'text-danger' : ''}`}>{s.title}</h3>
            <ul className="flex flex-col gap-2">
              {s.points.map((pt, k) => (
                <li key={k} className="flex gap-2.5 text-[14.5px]">
                  <span className={`w-6 h-6 rounded-full text-[12px] font-bold grid place-items-center flex-none ${s.title === 'Đừng' ? 'bg-danger-soft text-danger' : 'bg-brand-soft text-brand-ink'}`}>{s.title === 'Đừng' ? '✕' : k + 1}</span>
                  {pt}
                </li>
              ))}
            </ul>
          </div>
        ))}
        <p className="text-[12.5px] text-ink-3 text-center px-4 mb-2">Đội Dừng 30 Giây tổng hợp từ các hướng dẫn phòng chống lừa đảo</p>
        <ReadDoneBar lessonId={guide.id} onQuiz={() => setQuiz(true)} />
      </section>
      {quiz && <QuizSheet lessonId={guide.id} onClose={() => setQuiz(false)} />}
    </>
  );
}
