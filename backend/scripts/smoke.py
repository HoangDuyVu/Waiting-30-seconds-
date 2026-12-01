"""End-to-end smoke test of the running backend: python scripts/smoke.py [base_url]"""
import json
import sys
import urllib.request

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8787") + "/api"


def call(method, path, body=None, token=None, raw=False):
    req = urllib.request.Request(BASE + path, method=method, data=None if body is None else json.dumps(body).encode("utf-8"))
    req.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=180) as res:
            data = res.read()
            return data if raw else json.loads(data.decode("utf-8") or "null")
    except urllib.error.HTTPError as e:
        print("HTTP", e.code, path, e.read().decode("utf-8"))
        raise


def sse(path, body, token):
    req = urllib.request.Request(BASE + path, method="POST", data=json.dumps(body).encode("utf-8"))
    req.add_header("Content-Type", "application/json; charset=utf-8")
    req.add_header("Authorization", "Bearer " + token)
    events, name = [], None
    with urllib.request.urlopen(req, timeout=180) as res:
        for line in res:
            line = line.decode("utf-8").rstrip("\n")
            if line.startswith("event:"):
                name = line[6:]
            elif line.startswith("data:"):
                events.append((name, json.loads(line[5:])))
    return events


token = call("POST", "/auth/guest")["token"]
print("guest ok")

a = call("POST", "/profile", {"answers": {"role": ["Sinh viên"], "city": ["TP.HCM"], "apps": ["Zalo", "Telegram"], "past": ["Suýt bị lừa"], "want": ["Việc làm thêm", "Vay tiền"]}}, token)
print("profile:", a["levelLabel"], a["score"], a["reasons"], [c["title"] for c in a["topScams"]])

cases = {
    "police": "Tôi là cán bộ Công an quận 5. Tài khoản của em liên quan đến đường dây rửa tiền. Em phải chuyển 15.000.000đ vào tài khoản tạm giữ 000012345678 để xác minh trong 30 phút, nếu không sẽ bị khởi tố. Không được nói với gia đình.",
    "friend": "Ê mày ơi cho tao mượn 500k tới thứ 6 tao trả nha, tháng này tao kẹt quá.",
}
for name, text in cases.items():
    events = sse("/checks", {"text": text}, token)
    steps = [e[1]["label"] for e in events if e[0] == "step"]
    ready = next(e[1] for e in events if e[0] in ("ready", "error"))
    print(f"[{name}] steps:", steps)
    print(f"[{name}] evidence:", [e["code"] for e in ready.get("evidence", [])], "questions:", [q["id"] for q in ready.get("questions", [])], "cards:", [c["id"] for c in ready.get("cards", [])])
    answers = {q["id"]: q["options"][0]["id"] for q in ready["questions"]}
    r = call("POST", f"/checks/{ready['checkId']}/answers", {"answers": answers}, token)
    print(f"[{name}] RESULT:", r["label"], "points", r["points"], [s["code"] for s in r["signals"]], "|", r["advice"]["headline"], "| mode", r["mode"], "| tokens", r["usage"])

rec = call("POST", "/recover", {"text": "Lúc 21:14 ngày 27/11 tôi chuyển 15.000.000đ cho tài khoản 0123456789012 tên NGUYEN VAN A ngân hàng Techcombank theo lời một người xưng công an gọi từ số 0901234567."}, token)
print("recover facts:", rec["facts"])
print("bank script:", rec["bankScript"])
z = call("GET", f"/recover/{rec['caseId']}/evidence.zip", token=token, raw=True)
print("evidence.zip bytes:", len(z))

try:
    d = call("POST", "/drills", {"scenarioId": "cong-an"}, token)
    print("drill opener:", d["lines"][0]["text"])
    # The first messages look normal; refusing them is "early". Ask, then stop once a signal shows.
    for text in ["Dạ đúng ạ, có chuyện gì vậy anh?", "Em sinh năm 2005 ạ.", "Không, mình sẽ hỏi bố mẹ và đến công an phường."]:
        d = call("POST", f"/drills/{d['id']}/reply", {"text": text}, token)
        if d["done"]:
            break
    print("drill done:", d["done"], "outcome:", d["debrief"]["outcome"], "first signal at", d["debrief"]["flagTurn"], [s["code"] for s in d["debrief"]["signals"]], "xp", d.get("xp"))
except Exception as e:  # the guest quota is 3 actions/day; the drill may hit it
    print("drill skipped:", e)

me = call("GET", "/me", token=token)
print("me usage:", me["usage"], "history:", [(h["title"], h["level"]) for h in me["history"]])
print("cards forMe:", [c["id"] for c in call("GET", "/cards?forMe=true", token=token)][:3])
print("search:", [c["id"] for c in call("GET", "/cards?q=" + urllib.parse.quote("nạp tiền làm nhiệm vụ"))][:3])
print("stats:", call("GET", "/stats/ai"))
