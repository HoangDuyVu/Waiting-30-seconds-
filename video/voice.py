"""Narration for one episode: a Vietnamese narrator (VieNeu-TTS) and a native English voice (Kokoro).

    python voice.py episodes/spect.json [line,ids,to,read,again]

Each line is read in one go, the way a person would say it ({braces} only mark the English words).
Whisper then transcribes the take: if a word is missing or the text drifts, the line is read again
(VieNeu samples, so takes differ), up to TRIES times. Whisper's word timestamps also say where every
English word sits, which the captions use. A line that never passes falls back to snippet-by-snippet
reading in the same voice.

Marks in `say`: {word} is English the narrator reads inside the Vietnamese sentence (no voice change);
{{English}} is read by the English voice: whole sentences, and key words the narrator cannot
pronounce (short words like "far" come out Vietnamese-sounding). Neighbouring {{...}} parts are read in
one breath. It is ("voice": {"en": ...}, a Kokoro voice, default
am_michael), so learners hear it said natively.

Writes out/<id>/voice.wav (48 kHz mono) and out/<id>/timing.json:
    { "duration": s, "lines": { id: { "start", "end", "segments": [{ "lang", "text", "start", "end" }] } } }
Takes are cached by a hash of (voice, text) in out/<id>/cache. Needs `pip install vieneu numpy
faster-whisper` and ffmpeg on PATH.
"""
import difflib, hashlib, json, re, subprocess, sys, unicodedata
from pathlib import Path

import numpy as np

SR = 48000
TRIES = 4
HERE = Path(__file__).resolve().parent
GAP_LINE = 0.45

ep = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
out = HERE / "out" / ep["id"]
cache = out / "cache"
cache.mkdir(parents=True, exist_ok=True)
vi_voice = ep["voice"]["vi"]
REDO = set(sys.argv[2].split(",")) if len(sys.argv) > 2 and sys.argv[2] else set()   # line ids to read again
en_voice = ep["voice"].get("en", "am_michael")
RUN_GAP = 0.28   # between the narrator and an English sentence inside one line
WORD_GAP = 0.12  # around a single English word or short phrase


def segments(say: str):
    """'Vì {spect} là gốc. {{Look!}}' -> [('vi','Vì'), ('en','spect'), ('vi','là gốc.'), ('EN','Look!')].
    'en' = English the narrator reads, 'EN' = a sentence for the English voice; trailing punctuation stays
    with the part before it."""
    parts = []
    for m in re.finditer(r"\{\{(.+?)\}\}|\{(.+?)\}|([^{}]+)", say):
        if m.group(1):
            lang, text = "EN", m.group(1).strip()
        elif m.group(2):
            lang, text = "en", m.group(2).strip()
        else:
            lang, text = "vi", m.group(3).strip()
            if parts and re.match(r"^[,.;:!?]", text):
                parts[-1] = (parts[-1][0], parts[-1][1] + text[0])
                text = text[1:].strip()
        if re.search(r"\w", text):
            parts.append((lang, text))
    return parts


def norm(s: str) -> str:
    s = unicodedata.normalize("NFC", s.lower())
    return " ".join(re.sub(r"[^\w\s]", " ", s).split())


def ratio(a, b):
    return difflib.SequenceMatcher(None, norm(a), norm(b)).ratio()


def trim(a: np.ndarray, thr=0.012) -> np.ndarray:
    idx = np.where(np.abs(a) > thr)[0]
    if len(idx) == 0:
        return a
    pad = int(0.03 * SR)
    return a[max(0, idx[0] - pad): idx[-1] + pad]


def load(path) -> np.ndarray:
    p = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"],
                       check=True, capture_output=True)
    return np.frombuffer(p.stdout, dtype=np.float32).copy()


_tts = _asr = None
SPEAK = [(r"Tofu", "Tô Phu"), (r"AI", "ây ai"), (r"[Aa]gent", "ê giần"), (r"MoMo", "Mô Mô"),
         (r"KN", "kinh nghiệm"), (r"OTP", "ô tê pê"), (r"STK", "số tài khoản"), (r"reel", "riu"),
         (r"web", "quép"), (r"email", "i meo"), (r"code", "cốt"), (r"Claude", "Clốt")]


def spoken(text: str) -> str:
    for a, b in SPEAK:
        text = re.sub(a, b, text)
    return text


def tts(text) -> np.ndarray:
    text = spoken(text)
    global _tts
    if _tts is None:
        from vieneu import Vieneu
        _tts = Vieneu()
    return trim(np.asarray(_tts.infer(text, voice=vi_voice), dtype=np.float32).reshape(-1))


def heard(a: np.ndarray, lang: str):
    """Whisper's words for a take: [(word, start, end)]."""
    global _asr
    if _asr is None:
        from faster_whisper import WhisperModel
        _asr = WhisperModel("small", device="cpu", compute_type="int8")
    pcm16 = a[: len(a) // 3 * 3].reshape(-1, 3).mean(axis=1)   # 48 kHz -> 16 kHz (box filter)
    segs, _ = _asr.transcribe(pcm16.astype(np.float32), language=lang, beam_size=5, word_timestamps=True)
    return [(w.word.strip(), w.start, w.end) for s in segs for w in (s.words or [])]


def locate(parts, words):
    """Where each English part sits in the take, or None if one is missing."""
    found, k, worst = {}, 0, 1.0
    toks = [norm(w) for w, _, _ in words]
    for i, (lang, text) in enumerate(parts):
        if lang != "en":
            continue
        want, n = norm(text), len(norm(text).split())
        best = (0.0, None)
        for j in range(k, len(words)):
            for m in (n - 1, n, n + 1):
                if m < 1 or j + m > len(words):
                    continue
                r = difflib.SequenceMatcher(None, want.replace(" ", ""), "".join(toks[j:j + m]).replace(" ", "")).ratio()
                if r > best[0]:
                    best = (r, (j, j + m))
        need = 0.86 if n >= 3 else 0.72          # a whole English sentence must come out nearly word for word
        if best[0] < need:
            return None, best[0]
        j, e = best[1]
        found[i] = (words[j][1], words[e - 1][2])
        worst = min(worst, best[0])
        k = e
    return found, worst


def take_line(lid, parts):
    """A run of parts read by the narrator in one go and checked: (audio, segments) or None."""
    text = " ".join(t for _, t in parts)
    only_en = all(l == "en" for l, _ in parts)
    key = hashlib.sha1(f"line|{vi_voice}|{text}".encode()).hexdigest()[:16]
    a_path, j_path = cache / f"{key}.f32", cache / f"{key}.json"
    if a_path.exists() and lid not in REDO:
        return np.frombuffer(a_path.read_bytes(), dtype=np.float32), json.loads(j_path.read_text(encoding="utf-8"))
    best, best_score, ok = None, -1.0, False
    for attempt in range(TRIES):
        a = tts(text)
        words = heard(a, "en" if only_en else "vi")
        transcript = " ".join(w for w, _, _ in words)
        where, en_score = locate(parts, words)
        score = ratio(transcript, spoken(text))
        ok = where is not None and score >= (0.8 if only_en else 0.72)
        print(f"  {'ok ' if ok else 'try'} {lid:7} {score:.2f}/{en_score:.2f} | {transcript}")
        if where is not None and score + en_score > best_score:
            best, best_score = (a, where), score + en_score
        if ok:
            break
    if best is None:   # no take found every English word
        return None
    if not ok:
        print(f"  kept the best of {TRIES} takes for {lid}: listen to it")
    a, where = best
    dur = len(a) / SR
    segs, prev = [], 0.0
    en_idx = [i for i, (l, _) in enumerate(parts) if l == "en"]
    for i, (lang, t) in enumerate(parts):
        if lang == "en":
            s, e = where[i]
        else:   # Vietnamese fills the time between the English words around it
            s = prev
            nxt = next((where[j][0] for j in en_idx if j > i), None)
            e = nxt if nxt is not None else dur
        segs.append({"lang": lang, "text": t, "start": round(max(0, s), 3), "end": round(min(dur, e), 3)})
        prev = e
    a_path.write_bytes(a.astype(np.float32).tobytes())
    j_path.write_text(json.dumps(segs, ensure_ascii=False), encoding="utf-8")
    return a, segs


def english(text) -> np.ndarray:
    """A whole English sentence in the native voice (Kokoro), cached."""
    p = cache / f"en_{hashlib.sha1(f'{en_voice}|{text}'.encode()).hexdigest()[:16]}.mp3"
    if not p.exists():
        jf = cache / "jobs.json"
        jf.write_text(json.dumps([{"text": text, "voice": en_voice, "out": str(p)}]), encoding="utf-8")
        subprocess.run(["node", str(HERE / "kokoro.mjs"), str(jf)], check=True)
    return trim(load(p))


def level(a: np.ndarray, target=0.1) -> np.ndarray:
    """Match loudness between the two voices (RMS of the voiced samples)."""
    v = a[np.abs(a) > 0.02]
    if len(v) == 0:
        return a
    g = target / float(np.sqrt(np.mean(v ** 2)))
    return np.clip(a * g, -0.99, 0.99)


def take_snippets(parts):
    """Fallback: every part on its own, in the narrator's voice."""
    chunks, segs, at = [], [], 0.0
    for i, (lang, t) in enumerate(parts):
        a = tts(t)
        segs.append({"lang": lang, "text": t, "start": round(at, 3), "end": round(at + len(a) / SR, 3)})
        chunks.append(a); at += len(a) / SR
        if i < len(parts) - 1:
            g = np.zeros(int(0.12 * SR), dtype=np.float32); chunks.append(g); at += len(g) / SR
    return np.concatenate(chunks), segs


track, at, timing = [np.zeros(int(0.35 * SR), dtype=np.float32)], 0.35, {}
for ln in ep["lines"]:
    # split the line into runs: narrator runs, and whole English sentences for the English voice
    runs = []
    for lang, t in segments(ln["say"]):
        if lang == "EN":
            if runs and runs[-1][0] == "EN":          # one breath for neighbouring English parts
                runs[-1][1].append(("en", t))
            else:
                runs.append(("EN", [("en", t)]))
        elif runs and runs[-1][0] == "vi":
            runs[-1][1].append((lang, t))
        else:
            runs.append(("vi", [(lang, t)]))
    pieces, segs, t0 = [], [], 0.0
    for k, (who, parts) in enumerate(runs):
        if who == "EN":
            said = " ".join(t for _, t in parts)
            a = english(said)
            dur, at_c, rs = len(a) / SR, 0, []
            for _, t in parts:                         # each part's time, by its share of the letters
                s0, at_c = at_c, at_c + len(t) + 1
                rs.append({"lang": "en", "text": t, "start": round(dur * s0 / (len(said) + 1), 3),
                           "end": round(dur * min(1, at_c / (len(said) + 1)), 3)})
            print(f"  en  {ln['id']:7} {en_voice}: {said}")
        else:
            got = take_line(ln["id"], parts)
            if got is None:
                print(f"  snippets {ln['id']}")
                got = take_snippets(parts)
            a, rs = got
        a = level(a)
        segs += [{**x, "start": round(t0 + x["start"], 3), "end": round(t0 + x["end"], 3)} for x in rs]
        pieces.append(a); t0 += len(a) / SR
        if k < len(runs) - 1:
            short = any(w == "EN" and sum(len(t.split()) for _, t in p) < 3 for w, p in (runs[k], runs[k + 1]))
            g = WORD_GAP if short else RUN_GAP
            pieces.append(np.zeros(int(g * SR), dtype=np.float32)); t0 += g
    a = np.concatenate(pieces)
    timing[ln["id"]] = {"start": round(at, 3), "end": round(at + len(a) / SR, 3),
                        "segments": [{**s, "start": round(at + s["start"], 3), "end": round(at + s["end"], 3)} for s in segs]}
    track.append(a.astype(np.float32)); at += len(a) / SR
    g = np.zeros(int((GAP_LINE + ln.get("pauseAfter", 0)) * SR), dtype=np.float32)
    track.append(g); at += len(g) / SR
track.append(np.zeros(int(0.8 * SR), dtype=np.float32)); at += 0.8

# "tempo": 1.08 speeds the whole narration up (pitch kept); every timing shrinks to match.
tempo = float(ep.get("tempo", 1))
if tempo != 1:
    at = at / tempo
    for rec in timing.values():
        rec["start"], rec["end"] = round(rec["start"] / tempo, 3), round(rec["end"] / tempo, 3)
        for sg in rec["segments"]:
            sg["start"], sg["end"] = round(sg["start"] / tempo, 3), round(sg["end"] / tempo, 3)
raw = out / "voice.f32"
raw.write_bytes(np.concatenate(track).tobytes())
af = (f"atempo={tempo}," if tempo != 1 else "") + "loudnorm=I=-16:TP=-1.5:LRA=11"
subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", str(raw),
                "-af", af, "-ar", str(SR), "-c:a", "pcm_s16le", str(out / "voice.wav")], check=True)
raw.unlink()
(out / "timing.json").write_text(json.dumps({"duration": round(at, 3), "lines": timing}, ensure_ascii=False, indent=1),
                                 encoding="utf-8")
print(f"voice -> {out / 'voice.wav'}  ({at:.1f}s)")
