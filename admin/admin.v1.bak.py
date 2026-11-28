#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
小笨AI 题库管理后台（本地部署）
  python3 admin/admin.py --port 8080
浏览器打开 http://localhost:8080/admin ，默认口令 xiaoben2026（可用 --password 或环境变量 ADMIN_PASSWORD 改）

功能：题目/考点/背诵材料增删改、AI 草稿区、审核队列、一键发布（按学科拆分）、
      发布历史与回滚、导出 aka 上传清单、静态分发目录 /bank/。
"""
import argparse, hashlib, json, os, re, secrets, sqlite3, subprocess, sys, time
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

ROOT = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.dirname(ROOT)


def writable(d):
    """探测目录是否可写：外接盘/只读卷/受限权限时给出明确提示。"""
    try:
        os.makedirs(d, exist_ok=True)
        p = os.path.join(d, ".write_test")
        with open(p, "w") as f:
            f.write("ok")
        os.remove(p)
        return True
    except Exception as e:
        print("目录不可写：%s（%s）" % (d, e), file=sys.stderr)
        return False


WORK = None  # 运行目录，main() 里根据 --home 或自动探测确定
DATA_DIR = DB_PATH = DIST = None
SEED = None


def setup_work(home=None):
    global WORK, DATA_DIR, DB_PATH, DIST, SEED
    if home:
        candidates = [home]
    elif os.path.exists(os.path.join(ROOT, "seed.json")):
        candidates = [ROOT, BASE, os.path.expanduser("~/.xiaoben-admin")]  # 独立包：就近存放
    else:
        candidates = [BASE, ROOT, os.path.expanduser("~/.xiaoben-admin")]
    chosen = None
    for d in candidates:
        if d and writable(d):
            chosen = d
            break
    if not chosen:
        raise SystemExit("找不到可写目录，请用 --home 指定一个可写路径，例如 --home ~/.xiaoben-admin")
    WORK = chosen
    DATA_DIR = os.path.join(WORK, "data")
    DB_PATH = os.path.join(DATA_DIR, "xiaoben.db")
    DIST = os.path.join(WORK, "out", "bank")
    os.makedirs(DATA_DIR, exist_ok=True)
    os.makedirs(DIST, exist_ok=True)
    for cand in (os.path.join(DATA_DIR, "seed.json"), os.path.join(ROOT, "seed.json"),
                 os.path.join(BASE, "data", "seed.json")):
        if os.path.exists(cand):
            SEED = cand
            break

SUBJECTS = ["数学", "物理", "语文", "英语", "生物", "历史", "地理", "道德与法治"]
SLUG = {"数学": "math", "物理": "physics", "语文": "chinese", "英语": "english",
        "生物": "biology", "历史": "history", "地理": "geography", "道德与法治": "politics"}

SESSIONS = set()
CONFIG = {}


def now():
    return datetime.now().strftime("%Y-%m-%d %H:%M:%S")


def conn():
    c = sqlite3.connect(DB_PATH)
    c.row_factory = sqlite3.Row
    return c


def init_db():
    os.makedirs(DATA_DIR, exist_ok=True)
    os.makedirs(DIST, exist_ok=True)
    c = conn()
    c.executescript("""
    CREATE TABLE IF NOT EXISTS knowledge(
      id TEXT PRIMARY KEY, subject TEXT, term TEXT, title TEXT, level TEXT, tags TEXT,
      intro TEXT, points TEXT, teach TEXT, example TEXT, ex_solve TEXT, extend TEXT,
      mistakes TEXT, mastery INTEGER DEFAULT 60, status TEXT DEFAULT 'published', updated_at TEXT);
    CREATE TABLE IF NOT EXISTS question(
      id TEXT PRIMARY KEY, kid TEXT, subject TEXT, level TEXT, stem TEXT, options TEXT,
      correct INTEGER, analysis TEXT, extend TEXT, status TEXT DEFAULT 'published',
      source TEXT DEFAULT 'self', source_url TEXT DEFAULT '', license TEXT DEFAULT 'ok',
      confidence REAL DEFAULT 1.0, updated_at TEXT);
    CREATE TABLE IF NOT EXISTS study(
      id TEXT PRIMARY KEY, type TEXT, sort INTEGER, payload TEXT, updated_at TEXT);
    CREATE TABLE IF NOT EXISTS release(
      version INTEGER PRIMARY KEY, created_at TEXT, note TEXT, files TEXT, counts TEXT, is_current INTEGER DEFAULT 0);
    CREATE TABLE IF NOT EXISTS kv(k TEXT PRIMARY KEY, v TEXT);
    """)
    if not c.execute("SELECT COUNT(*) FROM knowledge").fetchone()[0] and os.path.exists(SEED):
        seed(c)
    c.commit()
    c.close()


def seed(c):
    s = json.load(open(SEED, encoding="utf-8"))
    for k in s["knowledge"]:
        c.execute("""INSERT OR REPLACE INTO knowledge VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (k["id"], k["subject"], k["term"], k["title"], k["level"], k["tags"], k["intro"],
                   k["points"], k["teach"], k["example"], k["exSolve"], k["extend"], k["mistakes"],
                   k.get("mastery", 60), "published", now()))
    for q in s["questions"]:
        c.execute("""INSERT OR REPLACE INTO question VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (q["id"], q["kid"], q.get("subject", ""), q.get("level", "中等"), q["stem"],
                   json.dumps(q["options"], ensure_ascii=False), q["correct"], q["analysis"],
                   q.get("extend", ""), "published", "self", "", "ok", 1.0, now()))
    order = 0
    for t, rows in s["study"].items():
        for i, row in enumerate(rows):
            c.execute("INSERT OR REPLACE INTO study VALUES(?,?,?,?,?)",
                      ("%s-%03d" % (t, i), t, i, json.dumps(row, ensure_ascii=False), now()))
            order += 1
    c.execute("INSERT OR REPLACE INTO kv VALUES('api_token', ?)", (secrets.token_hex(16),))


def rows(c, sql, args=()):
    return [dict(r) for r in c.execute(sql, args).fetchall()]


def public_q(r):
    r["options"] = json.loads(r["options"]) if isinstance(r["options"], str) else r["options"]
    return r


# ---------------- 发布 ----------------
def publish(note="", version=None, force=False):
    c = conn()
    nxt = int(datetime.now().strftime("%Y%m%d")) * 100
    cur = c.execute("SELECT MAX(version) FROM release").fetchone()[0]
    if version is None:
        version = max(nxt, (cur or 0) + 1)
    kn = rows(c, "SELECT * FROM knowledge WHERE status='published'")
    qs = rows(c, "SELECT * FROM question WHERE status='published'")
    st = rows(c, "SELECT * FROM study ORDER BY type, sort")

    problems = []
    ids = set(k["id"] for k in kn)
    for q in qs:
        if q["kid"] not in ids:
            problems.append("题目 %s 的知识点 %s 不存在" % (q["id"], q["kid"]))
        opts = json.loads(q["options"]) if isinstance(q["options"], str) else q["options"]
        if len(opts) < 2:
            problems.append("题目 %s 选项少于 2 个" % q["id"])
        if not isinstance(q["correct"], int) or q["correct"] < 0 or q["correct"] >= len(opts):
            problems.append("题目 %s 答案索引越界" % q["id"])
        if not (q["analysis"] or "").strip():
            problems.append("题目 %s 缺少解析" % q["id"])
    if problems:
        c.close()
        return {"ok": False, "problems": problems}

    os.makedirs(DIST, exist_ok=True)
    files = []
    for subj in SUBJECTS:
        skeys = [k for k in kn if k["subject"] == subj]
        sq = [public_q(q) for q in qs if (q["subject"] or "") == subj]
        if not skeys and not sq:
            continue
        name = "bank-%s-%s.json" % (version, SLUG[subj])
        payload = {"version": version, "subject": subj, "knowledge": skeys, "questions": sq}
        write_json(os.path.join(DIST, name), payload)
        files.append({"subject": subj, "file": name, "sha256": sha256(os.path.join(DIST, name)),
                      "knowledge": len(skeys), "questions": len(sq), "url": ""})

    study_rows = {}
    for r in st:
        study_rows.setdefault(r["type"], []).append(json.loads(r["payload"]))
    sname = "bank-%s-study.json" % version
    write_json(os.path.join(DIST, sname), {"version": version, "study": study_rows})
    study_meta = {"file": sname, "sha256": sha256(os.path.join(DIST, sname)), "url": ""}

    index = {"version": version, "generated_at": now(),
             "knowledge": len(kn), "questions": len(qs), "subjects": files}
    write_json(os.path.join(DIST, "index.json"), index)

    manifest = {"version": version, "generated_at": now(), "force": force,
                "study": study_meta, "files": files}
    write_json(os.path.join(DIST, "manifest.json"), manifest)

    c.execute("UPDATE release SET is_current=0")
    c.execute("INSERT OR REPLACE INTO release VALUES(?,?,?,?,?,1)",
              (version, now(), note, json.dumps(files + [study_meta], ensure_ascii=False),
               json.dumps({"knowledge": len(kn), "questions": len(qs)})))
    c.commit()
    c.close()

    aka_cmd = CONFIG.get("aka_cmd") or os.environ.get("AKA_CMD", "")
    if aka_cmd:
        upload(version, aka_cmd)
    return {"ok": True, "version": version, "files": files, "study": study_meta,
            "knowledge": len(kn), "questions": len(qs), "manifest": "/bank/manifest.json"}


def upload(version, cmd):
    """逐文件调用上传命令（命令里 {} 会替换为本地文件路径，最后一行 stdout 视为公网 URL）。"""
    man = json.load(open(os.path.join(DIST, "manifest.json"), encoding="utf-8"))
    for f in man["files"] + [man["study"]]:
        path = os.path.join(DIST, f["file"])
        try:
            out = subprocess.run(cmd.replace("{}", path), shell=True, capture_output=True,
                                 text=True, timeout=300)
            url = (out.stdout or "").strip().splitlines()[-1] if out.stdout.strip() else ""
            if url.startswith("http"):
                f["url"] = url
        except Exception as e:
            print("上传失败 %s: %s" % (f["file"], e), file=sys.stderr)
    write_json(os.path.join(DIST, "manifest.json"), man)


def write_json(path, obj):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(tmp, path)


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(65536), b""):
            h.update(b)
    return h.hexdigest()


# ---------------- HTTP ----------------
class H(BaseHTTPRequestHandler):
    server_version = "XiaobenAdmin/1.0"

    def log_message(self, fmt, *a):
        pass

    def send(self, code, body, ctype="application/json; charset=utf-8", extra=None):
        if isinstance(body, (dict, list)):
            body = json.dumps(body, ensure_ascii=False).encode("utf-8")
        elif isinstance(body, str):
            body = body.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type,X-Api-Token")
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def body(self):
        n = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(n) if n else b"{}"
        try:
            return json.loads(raw.decode("utf-8"))
        except Exception:
            return {}

    def authed(self):
        token = self.headers.get("X-Api-Token") or ""
        if token and token == CONFIG.get("api_token"):
            return True
        cookie = self.headers.get("Cookie") or ""
        m = re.search(r"sid=([a-f0-9]+)", cookie)
        return bool(m and m.group(1) in SESSIONS)

    def static_bank(self, path):
        name = os.path.basename(path)
        full = os.path.join(DIST, name)
        if not os.path.exists(full) or not name.endswith(".json"):
            return self.send(404, {"error": "not found"})
        data = open(full, "rb").read()
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        u = urlparse(self.path)
        q = parse_qs(u.query)
        p = u.path
        if p.startswith("/bank/"):
            return self.static_bank(p)
        if p == "/" :
            self.send_response(302); self.send_header("Location", "/admin"); self.end_headers(); return
        if p == "/admin":
            return self.send(200, PAGE if self.authed() else LOGIN, "text/html; charset=utf-8")
        if not self.authed():
            return self.send(401, {"error": "unauthorized"})
        if p == "/api/stats":
            c = conn()
            st = {
                "knowledge": c.execute("SELECT COUNT(*) FROM knowledge").fetchone()[0],
                "questions": c.execute("SELECT COUNT(*) FROM question").fetchone()[0],
                "draft_q": c.execute("SELECT COUNT(*) FROM question WHERE status='draft'").fetchone()[0],
                "draft_k": c.execute("SELECT COUNT(*) FROM knowledge WHERE status='draft'").fetchone()[0],
                "study": c.execute("SELECT COUNT(*) FROM study").fetchone()[0],
                "releases": c.execute("SELECT COUNT(*) FROM release").fetchone()[0],
            }
            c.close(); return self.send(200, st)
        if p == "/api/knowledge":
            c = conn(); r = rows(c, "SELECT * FROM knowledge ORDER BY subject, id"); c.close()
            return self.send(200, r)
        if p == "/api/questions":
            c = conn()
            subj = q.get("subject", [""])[0]
            st = q.get("status", [""])[0]
            kw = q.get("q", [""])[0]
            sql, args = "SELECT * FROM question", []
            cond = []
            if subj: cond.append("subject=?"); args.append(subj)
            if st: cond.append("status=?"); args.append(st)
            if kw: cond.append("stem LIKE ?"); args.append("%" + kw + "%")
            if cond: sql += " WHERE " + " AND ".join(cond)
            sql += " ORDER BY kid, id"
            r = [public_q(x) for x in rows(c, sql, tuple(args))]
            c.close(); return self.send(200, r)
        if p == "/api/study":
            c = conn(); r = rows(c, "SELECT * FROM study ORDER BY type, sort"); c.close()
            for x in r: x["payload"] = json.loads(x["payload"])
            return self.send(200, r)
        if p == "/api/releases":
            c = conn(); r = rows(c, "SELECT * FROM release ORDER BY version DESC"); c.close()
            for x in r: x["files"] = json.loads(x["files"]); x["counts"] = json.loads(x["counts"])
            return self.send(200, r)
        if p == "/api/manifest":
            full = os.path.join(DIST, "manifest.json")
            if not os.path.exists(full): return self.send(404, {"error": "尚未发布"})
            return self.send(200, json.load(open(full, encoding="utf-8")))
        if p == "/api/token":
            return self.send(200, {"token": CONFIG.get("api_token")})
        return self.send(404, {"error": "no route"})

    def do_POST(self):
        u = urlparse(self.path)
        p = u.path
        d = self.body()
        if p == "/api/login":
            if d.get("password") == CONFIG["password"]:
                sid = secrets.token_hex(12)
                SESSIONS.add(sid)
                return self.send(200, {"ok": True}, "application/json; charset=utf-8",
                                 {"Set-Cookie": "sid=%s; Path=/; HttpOnly" % sid})
            return self.send(403, {"ok": False, "error": "口令错误"})
        if not self.authed():
            return self.send(401, {"error": "unauthorized"})
        if p == "/api/knowledge":
            return self.save_knowledge(d)
        if p == "/api/questions":
            return self.save_question(d)
        if p == "/api/study":
            return self.save_study(d)
        if p == "/api/draft":
            return self.import_draft(d)
        if p == "/api/publish":
            return self.send(200, publish(d.get("note", ""), d.get("version"), d.get("force", False)))
        if p == "/api/review":
            return self.review(d)
        if p == "/api/seturl":
            return self.set_url(d)
        if p == "/api/aka":
            return self.send(200, self.aka_upload(d))
        return self.send(404, {"error": "no route"})

    def do_DELETE(self):
        if not self.authed():
            return self.send(401, {"error": "unauthorized"})
        u = urlparse(self.path)
        q = parse_qs(u.query)
        c = conn()
        if u.path == "/api/knowledge":
            c.execute("DELETE FROM knowledge WHERE id=?", (q.get("id", [""])[0],))
        elif u.path == "/api/questions":
            c.execute("DELETE FROM question WHERE id=?", (q.get("id", [""])[0],))
        elif u.path == "/api/study":
            c.execute("DELETE FROM study WHERE id=?", (q.get("id", [""])[0],))
        else:
            c.close(); return self.send(404, {"error": "no route"})
        c.commit(); c.close()
        return self.send(200, {"ok": True})

    # ---- 保存 ----
    def save_knowledge(self, d):
        if not d.get("id"): return self.send(400, {"error": "缺少 id"})
        status = "draft" if d.get("draft") else "published"
        c = conn()
        c.execute("""INSERT OR REPLACE INTO knowledge VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (d["id"], d.get("subject", ""), d.get("term", ""), d.get("title", ""), d.get("level", "中等"),
                   d.get("tags", ""), d.get("intro", ""), d.get("points", ""), d.get("teach", ""),
                   d.get("example", ""), d.get("ex_solve", ""), d.get("extend", ""), d.get("mistakes", ""),
                   int(d.get("mastery", 60)), status, now()))
        c.commit(); c.close()
        return self.send(200, {"ok": True, "status": status})

    def save_question(self, d):
        if not d.get("stem"): return self.send(400, {"error": "缺少题干"})
        kid = d.get("kid", "")
        opts = d.get("options") or []
        status = "draft" if d.get("draft") else "published"
        qid = d.get("id") or "%s-q%03d" % (kid, int(time.time()) % 1000)
        c = conn()
        subj = d.get("subject") or ""
        if not subj and kid:
            r = c.execute("SELECT subject FROM knowledge WHERE id=?", (kid,)).fetchone()
            subj = r[0] if r else ""
        c.execute("""INSERT OR REPLACE INTO question VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (qid, kid, subj, d.get("level", "中等"), d["stem"], json.dumps(opts, ensure_ascii=False),
                   int(d.get("correct", 0)), d.get("analysis", ""), d.get("extend", ""), status,
                   d.get("source", "self"), d.get("source_url", ""), d.get("license", "ok"),
                   float(d.get("confidence", 1.0)), now()))
        c.commit(); c.close()
        return self.send(200, {"ok": True, "id": qid, "status": status})

    def save_study(self, d):
        c = conn()
        t = d["type"]; payload = d.get("payload", [])
        c.execute("DELETE FROM study WHERE type=?", (t,))
        for i, row in enumerate(payload):
            c.execute("INSERT OR REPLACE INTO study VALUES(?,?,?,?,?)",
                      ("%s-%03d" % (t, i), t, i, json.dumps(row, ensure_ascii=False), now()))
        c.commit(); c.close()
        return self.send(200, {"ok": True, "count": len(payload)})

    def import_draft(self, d):
        """AI / 外部批量导入：默认进草稿区，按 license + 自动校验决定是否可直发。"""
        c = conn()
        added, auto, review, rejected = 0, [], [], []
        for q in d.get("questions", []):
            if not q.get("stem") or not isinstance(q.get("options"), list) or len(q["options"]) < 2:
                rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "格式不全"})
                continue
            if not isinstance(q.get("correct"), int) or not (0 <= q["correct"] < len(q["options"])):
                rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "答案索引越界"})
                continue
            if not (q.get("analysis") or "").strip():
                rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "缺少解析"})
                continue
            kid = q.get("kid", "")
            if kid and not c.execute("SELECT 1 FROM knowledge WHERE id=?", (kid,)).fetchone():
                rejected.append({"stem": q["stem"][:30], "reason": "知识点 %s 不存在" % kid})
                continue
            lic = q.get("license", "unknown")
            conf = float(q.get("confidence", 0.5))
            qid = q.get("id") or "%s-q%03d" % (kid or "x", int(time.time() * 1000) % 100000)
            subj = q.get("subject", "")
            if not subj and kid:
                r = c.execute("SELECT subject FROM knowledge WHERE id=?", (kid,)).fetchone()
                subj = r[0] if r else ""
            direct = (lic == "ok" and q.get("source") == "self")
            if not direct and CONFIG.get("auto_ai") and lic == "ok" and conf >= float(CONFIG.get("auto_ai")):
                direct = True
            status = "published" if direct else "draft"
            c.execute("""INSERT OR REPLACE INTO question VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                      (qid, kid, subj, q.get("level", "中等"), q["stem"],
                       json.dumps(q["options"], ensure_ascii=False), q["correct"], q["analysis"],
                       q.get("extend", ""), status, q.get("source", "ai"), q.get("source_url", ""),
                       lic, conf, now()))
            added += 1
            if direct:
                auto.append(qid)
            else:
                review.append(qid)
        for k in d.get("knowledge", []):
            if not k.get("id") or not k.get("title"):
                continue
            c.execute("""INSERT OR REPLACE INTO knowledge VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                      (k["id"], k.get("subject", ""), k.get("term", ""), k["title"], k.get("level", "中等"),
                       k.get("tags", ""), k.get("intro", ""), k.get("points", ""), k.get("teach", ""),
                       k.get("example", ""), k.get("ex_solve", ""), k.get("extend", ""), k.get("mistakes", ""),
                       int(k.get("mastery", 60)), "draft", now()))
            review.append(k["id"])
        c.commit(); c.close()
        return self.send(200, {"ok": True, "added": added, "auto_publishable": auto,
                               "need_review": review, "rejected": rejected})

    def review(self, d):
        c = conn()
        qid = d.get("id"); action = d.get("action")
        table = d.get("table", "question")
        if table not in ("question", "knowledge"):
            c.close(); return self.send(400, {"error": "table"})
        if action == "approve":
            c.execute("UPDATE %s SET status='published', updated_at=? WHERE id=?" % table, (now(), qid))
        elif action == "reject":
            c.execute("DELETE FROM %s WHERE id=?" % table, (qid,))
        elif action == "draft":
            c.execute("UPDATE %s SET status='draft', updated_at=? WHERE id=?" % table, (now(), qid))
        c.commit(); c.close()
        return self.send(200, {"ok": True})

    def set_url(self, d):
        full = os.path.join(DIST, "manifest.json")
        if not os.path.exists(full): return self.send(404, {"error": "尚未发布"})
        man = json.load(open(full, encoding="utf-8"))
        name, url = d.get("file"), d.get("url", "")
        for f in man["files"] + [man["study"]]:
            if f["file"] == name: f["url"] = url
        write_json(full, man)
        return self.send(200, {"ok": True, "manifest": man})

    def aka_upload(self, d):
        cmd = CONFIG.get("aka_cmd") or os.environ.get("AKA_CMD", "")
        if not cmd:
            return {"ok": False, "error": "未配置上传命令（启动时 --aka-cmd 或环境变量 AKA_CMD）"}
        man = os.path.join(DIST, "manifest.json")
        if not os.path.exists(man): return {"ok": False, "error": "尚未发布"}
        upload(None, cmd)
        return {"ok": True, "manifest": json.load(open(man, encoding="utf-8"))}


LOGIN = """<!doctype html><meta charset="utf-8"><title>小笨AI 题库后台</title>
<style>body{font-family:-apple-system,"PingFang SC",sans-serif;background:#f5f6fa;display:flex;align-items:center;justify-content:center;height:100vh;margin:0}
.box{background:#fff;padding:32px;border-radius:16px;box-shadow:0 8px 24px rgba(0,0,0,.06);width:300px}
h2{margin:0 0 18px;font-size:18px}input{width:100%;padding:11px;border:1px solid #e6e9f0;border-radius:10px;font-size:14px;box-sizing:border-box}
button{width:100%;margin-top:14px;padding:11px;border:0;border-radius:10px;background:#2f6bff;color:#fff;font-size:14px;cursor:pointer}
p{color:#8b909a;font-size:12px;margin-top:14px}</style>
<div class="box"><h2>小笨AI · 题库后台</h2>
<input id="pwd" type="password" placeholder="管理口令" onkeydown="if(event.key==='Enter')go()">
<button onclick="go()">进入</button><p>仅限本机/局域网访问</p></div>
<script>async function go(){const r=await fetch('/api/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({password:document.getElementById('pwd').value})});
if(r.ok)location.reload();else alert('口令错误');}</script>"""


PAGE = r"""<!doctype html><html><meta charset="utf-8"><title>小笨AI 题库后台</title>
<style>
*{box-sizing:border-box}
body{margin:0;font-family:-apple-system,"PingFang SC",sans-serif;background:#f5f6fa;color:#1b1d22;font-size:17px;line-height:1.65}
header{background:#fff;padding:14px 24px;display:flex;align-items:center;gap:12px;border-bottom:1px solid #edeff3}
h1{font-size:20px;margin:0;flex:1}
nav{display:flex;gap:8px;padding:14px 24px 0;flex-wrap:wrap}
nav button{border:0;background:#fff;padding:11px 18px;border-radius:10px;cursor:pointer;color:#4a4f59;font-size:16px}
nav button.on{background:#2f6bff;color:#fff}
main{padding:18px 24px 80px}
.card{background:#fff;border-radius:14px;padding:18px 20px;margin-bottom:14px;box-shadow:0 1px 3px rgba(0,0,0,.04)}
table{width:100%;border-collapse:collapse}
th,td{padding:11px 8px;border-bottom:1px solid #f0f2f6;text-align:left;font-size:15.5px;vertical-align:top}
th{color:#8b909a;font-weight:500;font-size:15px}
.btn{border:1px solid #dfe4ee;background:#fff;border-radius:9px;padding:8px 14px;cursor:pointer;font-size:15px}
.btn.pri{background:#2f6bff;color:#fff;border-color:#2f6bff}
.btn.danger{color:#f5533d;border-color:#ffd7d1}
.grid{display:flex;gap:10px;flex-wrap:wrap}
.grid>div{flex:1;min-width:140px}
.stats{display:flex;gap:12px;flex-wrap:wrap;margin-bottom:6px}
.stat{background:#fff;border-radius:12px;padding:18px 22px;flex:1;min-width:130px}
.stat b{display:block;font-size:28px;margin-bottom:6px}
.stat span{color:#8b909a;font-size:14.5px}
label{display:block;color:#8b909a;font-size:14px;margin:12px 0 6px}
input,textarea,select{width:100%;padding:11px 13px;border:1px solid #e6e9f0;border-radius:9px;font-size:15.5px;font-family:inherit;line-height:1.6}
textarea{min-height:96px}
.mask{position:fixed;inset:0;background:rgba(0,0,0,.4);display:none;align-items:center;justify-content:center;padding:24px}
.mask.on{display:flex}
.modal{background:#fff;border-radius:14px;padding:22px;width:min(760px,100%);max-height:88vh;overflow:auto}
.tag{display:inline-block;padding:3px 9px;border-radius:7px;background:#eef3ff;color:#2f6bff;font-size:13.5px;margin-right:5px}
.tag.g{background:#e9fbf2;color:#15b26b}.tag.r{background:#ffedee;color:#f5533d}
.hint{color:#7c828d;font-size:15px;line-height:1.85}
code{background:#f3f4f8;padding:2px 7px;border-radius:5px;font-size:14.5px}
</style>
<header><h1>小笨AI · 题库后台 <span class="hint" id="ver"></span></h1>
<button class="btn" onclick="loadAll()">刷新</button></header>
<nav>
<button class="on" data-t="home" onclick="tab('home')">概览</button>
<button data-t="q" onclick="tab('q')">题目</button>
<button data-t="k" onclick="tab('k')">考点</button>
<button data-t="study" onclick="tab('study')">背诵材料</button>
<button data-t="imp" onclick="tab('imp')">导入</button>
<button data-t="review" onclick="tab('review')">草稿与审核</button>
<button data-t="pub" onclick="tab('pub')">发布</button>
<button data-t="rel" onclick="tab('rel')">历史</button>
</nav>
<main id="main"></main>
<div class="mask" id="mask" onclick="if(event.target===this)closeModal()"><div class="modal" id="modal"></div></div>
<script>
let S={}, curTab='home', F={subject:'',status:'',kw:''};
const api=async(p,o={})=>{const r=await fetch(p,Object.assign({headers:{'Content-Type':'application/json'}},o));if(r.status===401){location.reload();return null}return r.json()};
const esc=s=>String(s==null?'':s).replace(/[&<>]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;'}[c]));
async function readFile(inp){const f=inp.files[0];if(!f)return;document.getElementById('impjson').value=await f.text()}
function fillTpl(){document.getElementById('impjson').value=JSON.stringify({questions:[{kid:"m1",stem:"（示例）下列条件中不能判定三角形全等的是（　）",options:["A. 三边对应相等","B. 两边及夹角对应相等","C. 两边及其中一边的对角对应相等","D. 两角及夹边对应相等"],correct:2,analysis:"C 为边边角（SSA），不能唯一确定三角形，故选 C。",extend:"若已知两角一边，用 AAS 或 ASA。",level:"中等",source:"ai",license:"unknown",confidence:0.8}]},null,1)}
async function showToken(){const r=await api('/api/token');if(!r)return;
 document.getElementById('curlhint').innerHTML='<code>curl -X POST http://localhost:端口/api/draft \\\n -H "X-Api-Token: '+r.token+'" \\\n -H "Content-Type: application/json" \\\n -d @questions.json</code>';}
async function doImport(){
 let raw=document.getElementById('impjson').value.trim();
 if(!raw){alert('先粘贴内容');return}
 let body;
 try{const v=JSON.parse(raw); body=Array.isArray(v)?{questions:v}:(v.questions?v:{questions:[v]})}catch(e){alert('JSON 解析失败：'+e.message);return}
 const r=await api('/api/draft',{method:'POST',body:JSON.stringify(body)});
 const o=document.getElementById('impout');if(!r){return}
 if(r.error){o.innerHTML='<b style="color:#f5533d">'+esc(r.error)+'</b>';return}
 o.innerHTML='<b style="color:#15b26b">已导入 '+r.added+' 题</b><br>直接发布：'+(r.auto_publishable.length||'无')+
  '<br>进审核队列：'+(r.need_review.length||'无')+
  (r.rejected.length?'<br><b style="color:#f5533d">拒收 '+r.rejected.length+'：</b><br>'+r.rejected.map(x=>esc(x.reason)+' — '+esc(x.stem)).join('<br>'):'');
 loadAll();
}
function tab(t){curTab=t;document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('on',b.dataset.t===t));render()}
async function loadAll(){S.stats=await api('/api/stats');S.k=await api('/api/knowledge');S.q=await api('/api/questions');S.st=await api('/api/study');S.rel=await api('/api/releases');render()}
function render(){
 const m=document.getElementById('main');
 if(curTab==='home'){
  m.innerHTML=`<div class="stats">
   <div class="stat"><b>${S.stats.questions}</b><span>题目总数</span></div>
   <div class="stat"><b>${S.stats.knowledge}</b><span>考点</span></div>
   <div class="stat"><b>${S.stats.draft_q+S.stats.draft_k}</b><span>待审草稿</span></div>
   <div class="stat"><b>${S.stats.releases}</b><span>发布次数</span></div></div>
  <div class="card"><b>怎么用</b><div class="hint">
  1. 「题目 / 考点」里直接改，改完状态是 <code>published</code>，重新点一次发布即可让 App 拿到（不用重装）。<br>
  2. 豆包/外部批量导入走 <code>POST /api/draft</code>（请求头 <code>X-Api-Token</code>），来源不明或 AI 生成会进「草稿与审核」，人工点通过后才发布。<br>
  3. 发布产物在 <code>out/bank/</code>，按学科拆成 <code>bank-版本-math.json</code> 等文件，另有 <code>manifest.json</code> 给 App 判断版本。<br>
  4. 公网分发：把 <code>out/bank/</code> 整个目录上传（aka 或其他静态空间），回到「发布」页把每个文件的 URL 填上，App 就能拉。<br>
  5. 手机调试：App「我的 → 设置 → 题库服务器地址」填 <code>http://电脑局域网IP:端口</code>。</div></div>`;
 } else if(curTab==='q'){
  const subs=[...new Set(S.q.map(q=>q.subject).filter(Boolean))];
  const list=S.q.filter(q=>(!F.subject||q.subject===F.subject)&&(!F.status||q.status===F.status)&&(!F.kw||q.stem.includes(F.kw)));
  m.innerHTML=`<div class="card"><b style="flex:1">题目 ${list.length} / ${S.q.length} 道</b>
   <button class="btn pri" onclick="editQ(null)">新增题目</button></div>
  <div class="card"><div class="grid">
   <div><label>学科</label><select onchange="F.subject=this.value;render()"><option value="">全部学科</option>${subs.map(x=>`<option ${F.subject===x?'selected':''}>${x}</option>`).join('')}</select></div>
   <div><label>状态</label><select onchange="F.status=this.value;render()"><option value="">全部</option><option value="published" ${F.status==='published'?'selected':''}>已发布</option><option value="draft" ${F.status==='draft'?'selected':''}>未发布</option></select></div>
   <div style="flex:2"><label>搜索题干</label><input value="${esc(F.kw)}" placeholder="输入关键词，回车搜索" onchange="F.kw=this.value.trim();render()"></div>
  </div></div>
  <div class="card"><table><tr><th style="width:110px">ID</th><th style="width:90px">学科</th><th>题干</th><th style="width:90px">难度</th><th style="width:110px">状态</th><th style="width:150px">操作</th></tr>`+
  list.map(q=>`<tr style="cursor:pointer" onclick="qDetail('${q.id}')">
   <td class="hint">${esc(q.id)}</td><td>${esc(q.subject)}</td>
   <td><b>${esc(q.stem.slice(0,48))}${q.stem.length>48?'…':''}</b></td>
   <td>${esc(q.level)}</td>
   <td><span class="tag ${q.status==='draft'?'r':'g'}">${q.status==='draft'?'未发布':'已发布'}</span></td>
   <td onclick="event.stopPropagation()"><button class="btn" onclick="qDetail('${q.id}')">预览</button>
   <button class="btn" onclick="editQ('${q.id}')">编辑</button></td></tr>`).join('')+`</table>
   ${list.length?'':'<div class="hint" style="padding:12px 0">没有匹配的题目</div>'}</div>`;
  } else if(curTab==='k'){
  m.innerHTML=`<div class="card" style="display:flex;align-items:center"><b style="flex:1">考点 ${S.k.length} 个</b>
   <button class="btn pri" onclick="editK(null)">新增考点</button></div>
  <div class="card"><table><tr><th style="width:80px">ID</th><th style="width:100px">学科</th><th>标题</th><th style="width:120px">学期</th><th style="width:80px">题目</th><th style="width:110px">状态</th><th style="width:150px">操作</th></tr>`+
  S.k.map(k=>{const n=S.q.filter(q=>q.kid===k.id).length;return `<tr style="cursor:pointer" onclick="kDetail('${k.id}')">
   <td class="hint">${esc(k.id)}</td><td>${esc(k.subject)}</td><td><b>${esc(k.title)}</b></td>
   <td class="hint">${esc(k.term)}</td><td>${n} 道</td>
   <td><span class="tag ${k.status==='draft'?'r':'g'}">${k.status==='draft'?'未发布':'已发布'}</span></td>
   <td onclick="event.stopPropagation()"><button class="btn" onclick="kDetail('${k.id}')">预览</button>
   <button class="btn" onclick="editK('${k.id}')">编辑</button></td></tr>`}).join('')+`</table></div>`;
  } else if(curTab==='study'){
  const names={words:'单词',poems:'古诗文',dictation:'词语听写',writing:'写作要点'};
  m.innerHTML=['words','poems','dictation','writing'].map(t=>{const rows=S.st.filter(x=>x.type===t);
   return `<div class="card"><div style="display:flex;align-items:center"><b style="flex:1">${names[t]} · ${rows.length} 条</b>
   <button class="btn" onclick="editStudy('${t}')">批量编辑</button></div>
   <div style="margin-top:10px">`+rows.slice(0,10).map((r,i)=>`<div style="padding:7px 0;border-bottom:1px solid #f4f5f8;cursor:pointer" onclick="sDetail('${t}',${i})">
    <span class="hint">${i+1}.</span> <b>${esc(r.payload[0])}</b> <span class="hint">${esc((r.payload[1]||'').slice(0,26))}</span></div>`).join('')+
   (rows.length>10?`<div class="hint" style="padding-top:8px">还有 ${rows.length-10} 条，点「批量编辑」查看全部</div>`:'')+`</div></div>`}).join('');
  } else if(curTab==='imp'){
  m.innerHTML=`<div class="card"><b>从豆包/外部导入题目</b>
  <div class="hint">把豆包产出的 JSON 粘贴进来，或选择 .json 文件。导入后默认进「草稿与审核」；来源填 self 且 license=ok 才直接发布。</div>
  <label>① 粘贴 JSON（支持单题对象、题目数组、或 {"questions":[…]})</label>
  <textarea id="impjson" style="min-height:240px" placeholder='{"questions":[{"kid":"m1","stem":"…","options":["A. …","B. …"],"correct":1,"analysis":"…","source":"ai","license":"unknown","confidence":0.8}]}'></textarea>
  <label>② 或选择文件</label><input type="file" accept=".json" onchange="readFile(this)">
  <div style="margin-top:14px" class="grid"><button class="btn pri" onclick="doImport()">导入</button>
  <button class="btn" onclick="fillTpl()">填入示例模板</button><button class="btn" onclick="showToken()">查看接口 Token</button></div>
  <div id="impout" class="hint" style="margin-top:12px"></div></div>
  <div class="card"><b>curl 方式（自动化用）</b><div class="hint" id="curlhint">点「查看接口 Token」后这里会显示可直接复制的命令。</div></div>`;
 } else if(curTab==='review'){
  const dq=S.q.filter(q=>q.status==='draft'), dk=S.k.filter(k=>k.status==='draft');
  m.innerHTML=`<div class="card"><b>待审题目 ${dq.length}</b><div class="hint">来源不明或 AI 生成默认进这里，人工确认后点「通过发布」。</div></div>`+
  dq.map(q=>`<div class="card"><div><span class="tag">${esc(q.kid)}</span><span class="tag ${q.license==='ok'?'g':'r'}">license:${esc(q.license)}</span>
  <span class="tag">置信度 ${q.confidence}</span>${q.source_url?`<a class="tag" href="${esc(q.source_url)}" target="_blank">来源</a>`:''}</div>
  <div style="margin:8px 0;font-weight:600">${esc(q.stem)}</div>
  <div class="hint">${q.options.map((o,i)=>`${q.correct===i?'✅ ':'　'}${esc(o)}`).join('<br>')}</div>
  <div class="hint" style="margin-top:6px">${esc(q.analysis)}</div>
  <div style="margin-top:10px" class="grid"><button class="btn pri" onclick="act('${q.id}','approve')">通过发布</button>
  <button class="btn" onclick="editQ('${q.id}')">先修改</button><button class="btn danger" onclick="act('${q.id}','reject')">拒绝删除</button></div></div>`).join('')+
  (dk.length?`<div class="card"><b>待审考点 ${dk.length}</b></div>`+dk.map(k=>`<div class="card"><b>${esc(k.id)} ${esc(k.title)}</b>
  <div class="grid" style="margin-top:8px"><button class="btn pri" onclick="act('${k.id}','approve','knowledge')">通过发布</button>
  <button class="btn danger" onclick="act('${k.id}','reject','knowledge')">拒绝</button></div></div>`).join(''):'');
 } else if(curTab==='pub'){
  m.innerHTML=`<div class="card"><b>发布题库</b>
  <div class="grid"><div><label>版本备注</label><input id="note" placeholder="例如：补充一次函数 2 题"></div>
  <div><label>版本号（留空自动生成，需大于手机当前版本）</label><input id="ver" placeholder="如 2026112601"></div></div>
  <label>强制更新</label><select id="force"><option value="">否</option><option value="1">是（忽略版本号，App 强制更新）</option></select>
  <div style="margin-top:12px"><button class="btn pri" onclick="publish()">校验并发布</button>
  <button class="btn" onclick="aka()" style="margin-left:8px">调用上传命令（aka）</button></div>
  <div class="hint" style="margin-top:10px">发布会校验：知识点引用、选项数、答案索引、解析非空。任一不过则整体不发布。</div>
  <div class="hint" style="margin-top:8px;background:#f7f8fb;padding:10px;border-radius:9px">
  <b>发布后手机怎么拿到：</b><br>
  · 局域网调试：手机与电脑同一 Wi-Fi，App「设置 → 题库服务器地址」填 <code>http://电脑IP:端口</code>，本页直链可以留空。<br>
  · 公网分发：把本页每个文件上传到 aka，把链接填进下面清单；App 地址填 <code>manifest.json</code> 的公链。<br>
  · App 只有在「manifest 版本号 &gt; 手机当前版本」或勾选「强制更新」时才会拉新题。</div>
  <div id="pubout" class="hint" style="margin-top:12px"></div></div>
  <div class="card" id="manifestCard"></div>`;
  loadManifest();
 } else if(curTab==='rel'){
  m.innerHTML=`<div class="card"><b>发布历史</b></div>`+S.rel.map(r=>`<div class="card"><div style="display:flex;align-items:center">
  <b style="flex:1">v${r.version} ${r.is_current?'<span class="tag g">当前</span>':''}</b><span class="hint">${esc(r.created_at)} · ${r.counts.questions} 题 / ${r.counts.knowledge} 考点</span></div>
  <div class="hint">${esc(r.note||'')}</div>
  <div class="hint">${r.files.map(f=>esc(f.file)).join(' · ')}</div></div>`).join('');
 }
}
async function loadManifest(){
 const man=await api('/api/manifest');const c=document.getElementById('manifestCard');if(!c)return;
 if(!man||man.error){c.innerHTML='<b>尚未发布</b>';return}
 c.innerHTML=`<b>当前 manifest · v${man.version}</b><div class="hint">App 会先请求这个文件，比对版本后只下载有变化的学科包。</div>
 <table><tr><th>文件</th><th>大小哈希</th><th>题目</th><th>直链</th></tr>`+
 man.files.map(f=>`<tr><td>${esc(f.file)}</td><td class="hint">${f.sha256.slice(0,12)}…</td><td>${f.questions}</td>
 <td>${f.url?`<a href="${esc(f.url)}" target="_blank">已配置</a>`:`<input placeholder="粘贴公网 URL" value="" onchange="setUrl('${f.file}',this.value)" style="max-width:260px">`}</td></tr>`).join('')+
 `<tr><td>${esc(man.study.file)}</td><td class="hint">${man.study.sha256.slice(0,12)}…</td><td>背诵</td>
 <td>${man.study.url?`<a href="${esc(man.study.url)}" target="_blank">已配置</a>`:`<input placeholder="粘贴公网 URL" onchange="setUrl('${man.study.file}',this.value)" style="max-width:260px">`}</td></tr></table>`;
}
async function publish(){
 const verRaw=document.getElementById('ver').value.trim();
 const r=await api('/api/publish',{method:'POST',body:JSON.stringify({note:document.getElementById('note').value,version:verRaw?parseInt(verRaw,10):null,force:!!document.getElementById('force').value})});
 const o=document.getElementById('pubout');
 if(!r)return;
 if(!r.ok){o.innerHTML='<b style="color:#f5533d">发布被拦截：</b><br>'+r.problems.map(esc).join('<br>');return}
 o.innerHTML=`<b style="color:#15b26b">已发布 v${r.version}</b>：${r.questions} 题 / ${r.knowledge} 考点<br>`+
 r.files.map(f=>`${esc(f.subject)} → ${esc(f.file)}（${f.questions} 题）`).join('<br>');
 loadAll();loadManifest();
}
async function aka(){
 const r=await api('/api/aka',{method:'POST',body:'{}'});
 const o=document.getElementById('pubout');
 if(!r)return; o.innerHTML=r.ok?'上传命令已执行，回到下面清单查看直链':(''+ (r.error||'失败'));
 loadManifest();
}
async function setUrl(file,url){await api('/api/seturl',{method:'POST',body:JSON.stringify({file,url})});loadManifest()}
async function act(id,action,table){await api('/api/review',{method:'POST',body:JSON.stringify({id,action,table:table||'question'})});loadAll()}
async function del(t,id){if(!confirm('确认删除 '+id+'？'))return;await api('/api/'+t+'?id='+encodeURIComponent(id),{method:'DELETE'});loadAll()}
function closeModal(){document.getElementById('mask').classList.remove('on')}
function openModal(html){document.getElementById('modal').innerHTML=html;document.getElementById('mask').classList.add('on')}
function qDetail(id){
 const q=S.q.find(x=>x.id===id);if(!q)return;
 const k=S.k.find(x=>x.id===q.kid);
 openModal(`<div style="display:flex;align-items:center;gap:8px;margin-bottom:6px">
  <span class="tag">${esc(q.subject)}</span><span class="tag">${esc(q.level)}</span>
  <span class="tag ${q.status==='draft'?'r':'g'}">${q.status==='draft'?'未发布':'已发布'}</span>
  <span class="tag">${esc(q.source)} / ${esc(q.license)}</span></div>
 <div style="font-size:18px;font-weight:600;line-height:1.7;margin:10px 0">${esc(q.stem)}</div>
 ${q.options.map((o,i)=>`<div style="padding:9px 12px;margin-bottom:8px;border-radius:9px;${i===q.correct?'background:#e9fbf2;border:1px solid #15b26b':'border:1px solid #edeff3'}">
   ${i===q.correct?'✅ ':''}${esc(o)}</div>`).join('')}
 <label>分步解析</label><div class="hint" style="white-space:pre-wrap;background:#f7f8fb;padding:12px;border-radius:9px">${esc(q.analysis)}</div>
 ${q.extend?`<label>举一反三</label><div class="hint" style="white-space:pre-wrap;background:#fffaf0;padding:12px;border-radius:9px">${esc(q.extend)}</div>`:''}
 ${k?`<label>所属考点</label><div><a href="javascript:void(0)" onclick="closeModal();kDetail('${k.id}')" style="color:#2f6bff">${esc(k.subject)} · ${esc(k.title)}</a>
  <span class="hint">（该考点共 ${S.q.filter(x=>x.kid===k.id).length} 道题）</span></div>`:'<div class="hint">⚠️ 该知识点不存在</div>'}
 <div style="margin-top:16px" class="grid">
  <button class="btn pri" onclick="closeModal();editQ('${q.id}')">编辑这道题</button>
  ${q.status==='draft'?`<button class="btn" onclick="act('${q.id}','approve');closeModal()">通过发布</button>`:''}
  <button class="btn danger" onclick="del('questions','${q.id}');closeModal()">删除</button></div>`);
}
function kDetail(id){
 const k=S.k.find(x=>x.id===id);if(!k)return;const qs=S.q.filter(x=>x.kid===k.id);
 openModal(`<div><span class="tag">${esc(k.subject)}</span><span class="tag">${esc(k.term)}</span><span class="tag">${esc(k.level)}</span></div>
 <div style="font-size:19px;font-weight:600;margin:10px 0 6px">${esc(k.title)}</div>
 <div class="hint">${esc(k.intro)}</div>
 <label>考点清单</label><div class="hint" style="white-space:pre-wrap;background:#f7f8fb;padding:12px;border-radius:9px">${esc(k.points)}</div>
 <label>详细讲解</label><div class="hint" style="white-space:pre-wrap;background:#f7f8fb;padding:12px;border-radius:9px">${esc(k.teach)}</div>
 <label>典型例题</label><div style="font-weight:600;margin-bottom:4px">${esc(k.example)}</div>
 <div class="hint" style="white-space:pre-wrap;background:#e9fbf2;padding:12px;border-radius:9px">${esc(k.ex_solve||'')}</div>
 <label>举一反三</label><div class="hint" style="white-space:pre-wrap;background:#fffaf0;padding:12px;border-radius:9px">${esc(k.extend)}</div>
 <label>易错点</label><div class="hint" style="white-space:pre-wrap;background:#ffefed;padding:12px;border-radius:9px">${esc(k.mistakes)}</div>
 <div style="margin-top:16px" class="grid">
  <button class="btn pri" onclick="closeModal();F={subject:'',status:'',kw:''};tab('q');F.subject=k.subject;F.kw='';render();showKid('${k.id}')">看这 ${qs.length} 道题</button>
  <button class="btn" onclick="closeModal();editK('${k.id}')">编辑考点</button></div>`);
}
function showKid(kid){const list=S.q.filter(q=>q.kid===kid);
 openModal(`<b>${esc(kid)} 的题目 · ${list.length} 道</b>`+list.map(q=>`<div style="padding:10px 0;border-bottom:1px solid #f4f5f8;cursor:pointer" onclick="qDetail('${q.id}')">
  <b>${esc(q.stem.slice(0,52))}</b> <span class="tag ${q.status==='draft'?'r':'g'}">${q.status==='draft'?'未发布':'已发布'}</span></div>`).join(''));}
function sDetail(t,i){
 const row=S.st.filter(x=>x.type===t)[i];if(!row)return;
 openModal(`<b>${esc(row.payload[0])}</b><div class="hint" style="margin-top:10px;white-space:pre-wrap">${esc(row.payload.slice(1).join('\n'))}</div>
 <div style="margin-top:14px"><button class="btn" onclick="closeModal()">关闭</button></div>`);
}
function editQ(id){
 const q=id?S.q.find(x=>x.id===id):{id:'',kid:'m1',subject:'数学',level:'中等',stem:'',options:['',''],correct:0,analysis:'',extend:'',status:'published'};
 openModal(`<b>${id?'编辑题目':'新增题目'}</b>
 <div class="grid"><div><label>ID（留空自动生成）</label><input id="qid" value="${esc(q.id)}"></div>
 <div><label>知识点 kid</label><input id="qkid" value="${esc(q.kid)}"></div></div>
 <label>题干</label><textarea id="qstem">${esc(q.stem)}</textarea>
 <label>选项（每行一个，不要写 A. 前缀）</label><textarea id="qopts">${esc(q.options.join('\n'))}</textarea>
 <div class="grid"><div><label>正确答案序号（从 1 开始）</label><input id="qc" type="number" value="${q.correct+1}"></div>
 <div><label>难度</label><select id="qlv">${['简单','中等','较难'].map(l=>`<option ${q.level===l?'selected':''}>${l}</option>`).join('')}</select></div></div>
 <label>解析</label><textarea id="qan">${esc(q.analysis)}</textarea>
 <label>举一反三</label><textarea id="qex">${esc(q.extend||'')}</textarea>
 <div style="margin-top:14px" class="grid"><button class="btn pri" onclick="saveQ('${id||''}')">保存并发布</button>
 <button class="btn" onclick="saveQ('${id||''}',1)">保存为草稿</button><button class="btn danger" onclick="closeModal()">取消</button></div>`);
}
async function saveQ(id,draft){
 const options=document.getElementById('qopts').value.split('\n').map(s=>s.trim()).filter(Boolean);
 const r=await api('/api/questions',{method:'POST',body:JSON.stringify({id:document.getElementById('qid').value||id,
  kid:document.getElementById('qkid').value,stem:document.getElementById('qstem').value,options,
  correct:parseInt(document.getElementById('qc').value,10)-1,level:document.getElementById('qlv').value,
  analysis:document.getElementById('qan').value,extend:document.getElementById('qex').value,draft:!!draft,source:'self',license:'ok'})});
 if(r&&r.ok){closeModal();loadAll()}else alert(r&&r.error||'保存失败');
}
function editK(id){
 const k=id?S.k.find(x=>x.id===id):{id:'',subject:'数学',term:'八年级上册',title:'',level:'中等',tags:'',intro:'',points:'',teach:'',example:'',ex_solve:'',extend:'',mistakes:'',mastery:60};
 openModal(`<b>${id?'编辑考点':'新增考点'}</b>
 <div class="grid"><div><label>ID</label><input id="kid" value="${esc(k.id)}"></div>
 <div><label>学科</label><select id="ksub">${['数学','物理','语文','英语','生物','历史','地理','道德与法治'].map(x=>`<option ${k.subject===x?'selected':''}>${x}</option>`).join('')}</select></div>
 <div><label>学期</label><input id="kter" value="${esc(k.term)}"></div></div>
 <label>标题</label><input id="kti" value="${esc(k.title)}">
 <label>标签（顿号分隔）</label><input id="ktag" value="${esc(k.tags)}">
 <label>一句话定位</label><textarea id="kin">${esc(k.intro)}</textarea>
 <label>考点清单</label><textarea id="kpt">${esc(k.points)}</textarea>
 <label>详细讲解</label><textarea id="kte">${esc(k.teach)}</textarea>
 <label>例题</label><textarea id="kex">${esc(k.example)}</textarea>
 <label>例题解析</label><textarea id="kes">${esc(k.ex_solve)}</textarea>
 <label>举一反三</label><textarea id="kec">${esc(k.extend)}</textarea>
 <label>易错点</label><textarea id="kmi">${esc(k.mistakes)}</textarea>
 <div style="margin-top:14px" class="grid"><button class="btn pri" onclick="saveK('${id||''}')">保存并发布</button>
 <button class="btn danger" onclick="closeModal()">取消</button></div>`);
}
async function saveK(id){
 const r=await api('/api/knowledge',{method:'POST',body:JSON.stringify({id:document.getElementById('kid').value||id,
  subject:document.getElementById('ksub').value,term:document.getElementById('kter').value,title:document.getElementById('kti').value,
  level:'中等',tags:document.getElementById('ktag').value,intro:document.getElementById('kin').value,
  points:document.getElementById('kpt').value,teach:document.getElementById('kte').value,example:document.getElementById('kex').value,
  ex_solve:document.getElementById('kes').value,extend:document.getElementById('kec').value,mistakes:document.getElementById('kmi').value})});
 if(r&&r.ok){closeModal();loadAll()}else alert(r&&r.error||'保存失败');
}
function editStudy(type){
 const rows=S.st.filter(x=>x.type===type).map(x=>x.payload);
 openModal(`<b>批量编辑：${type}</b><div class="hint">每行一个数组，格式：${type==='words'?'["单词","音标","释义","例句"]':type==='poems'?'["篇目","原文","考点"]':type==='dictation'?'["词语","拼音","释义"]':'["标题","内容"]'}</div>
 <textarea id="stj" style="min-height:420px">${esc(rows.map(r=>JSON.stringify(r)).join('\n'))}</textarea>
 <div style="margin-top:12px" class="grid"><button class="btn pri" onclick="saveS('${type}')">保存</button><button class="btn danger" onclick="closeModal()">取消</button></div>`);
}
async function saveS(type){
 try{
  const payload=document.getElementById('stj').value.split('\n').map(s=>s.trim()).filter(Boolean).map(s=>JSON.parse(s));
  await api('/api/study',{method:'POST',body:JSON.stringify({type,payload})});closeModal();loadAll();
 }catch(e){alert('JSON 格式错误：'+e.message)}
}
api('/api/stats').then(s=>{document.getElementById('ver').textContent='共 '+(s?s.questions:0)+' 题'});
loadAll();
</script></html>"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8080)
    ap.add_argument("--password", default=os.environ.get("ADMIN_PASSWORD", "xiaoben2026"))
    ap.add_argument("--aka-cmd", default=os.environ.get("AKA_CMD", ""))
    ap.add_argument("--auto-ai", type=float, default=float(os.environ.get("AUTO_AI_CONF", "0")),
                    help="AI/外部题自动发布置信度阈值（0 表示全部人工审核，建议 ≥0.95）")
    ap.add_argument("--home", default=os.environ.get("ADMIN_HOME", ""),
                    help="运行目录（数据库与发布产物），默认自动选择可写目录")
    a = ap.parse_args()
    setup_work(a.home or None)
    db = sqlite3.connect(DB_PATH)
    if not db.execute("SELECT COUNT(*) FROM sqlite_master WHERE type='table'").fetchone()[0] and             not os.access(DB_PATH, os.W_OK):
        raise SystemExit("数据库文件不可写：" + DB_PATH)
    db.close()
    init_db()
    c = conn()
    CONFIG["api_token"] = c.execute("SELECT v FROM kv WHERE k='api_token'").fetchone()["v"]
    c.close()
    CONFIG["password"] = a.password
    CONFIG["aka_cmd"] = a.aka_cmd
    CONFIG["auto_ai"] = a.auto_ai
    if a.auto_ai:
        print("自动发布已开启：license=ok 且置信度 ≥ %.2f 的题目跳过人工审核" % a.auto_ai)
    srv = ThreadingHTTPServer(("0.0.0.0", a.port), H)
    print("种子文件:  %s" % SEED)
    print("管理后台:  http://localhost:%d/admin   (口令 %s)" % (a.port, a.password))
    print("题目接口:  POST http://localhost:%d/api/draft   请求头 X-Api-Token: %s" % (a.port, CONFIG["api_token"]))
    print("运行目录:  %s" % WORK)
    print("分发目录:  %s" % DIST)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
