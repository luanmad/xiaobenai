#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
小笨AI 题库管理后台 v2（本地部署）
  python3 admin/admin.py --port 8080
浏览器打开 http://localhost:8080/admin ，默认口令 xiaoben2026（可用 --password 或环境变量 ADMIN_PASSWORD 改）

v2 相对 v1 的变化：
  P0-1 与 App 内置 seed 全量对齐（/api/sync_seed），避免发布后把新版内容冲回旧版
  P0-2 考点增加「章节 / 节号」字段，可按人教版小节筛选与统计（sections.json 由 App 端导出）
  P0-3 发布产出「整包 seed」+ 分学科包，版本号统一取 max(日期码, 上次+1, seed+1) 并强制递增
  P0-4 发布/上传回执：逐文件列出公网 URL、sha256、失败原因；未配置上传命令时明确标记「仅本地可用」
  P1-5 Excel/CSV 批量导入：模板下载 → 上传 → 逐行校验预览 → 提交（按批次进审核）
  P1-6 发布前体检：小节覆盖率、每考点题数、题干/选项重复、答案与解析矛盾、符号与公式残留等
  P1-7 审核批量操作：按导入批次分组，整批通过/拒绝，考点与题目并排对照
"""
import argparse, base64, csv, hashlib, io, json, os, re, secrets, sqlite3, subprocess, sys, time
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

ROOT = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.dirname(ROOT)

SUBJECTS = ["数学", "物理", "语文", "英语", "生物", "历史", "地理", "道德与法治"]
SLUG = {"数学": "math", "物理": "physics", "语文": "chinese", "英语": "english",
        "生物": "biology", "历史": "history", "地理": "geography", "道德与法治": "politics"}
TERMS = ["八年级上册", "八年级下册"]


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
SECTIONS_FILE = os.path.join(ROOT, "sections.json")
KIDMAP = {}   # kid -> {sec, chapter, subject, term, title}
CATALOG = {}  # "学科|学期" -> [[章名, 节号, 节名], ...]
FALLBACK_NOTE = ""
CONFIG = {"password": "xiaoben2026", "api_token": "", "aka_cmd": "", "auto_ai": 0.0}
SESSIONS = set()


def sqlite_probe(data_dir):
    """真正写一次 SQLite：外接盘/只读卷/不支持文件锁时，普通 touch 会成功但建库会报 readonly。"""
    try:
        os.makedirs(data_dir, exist_ok=True)
        p = os.path.join(data_dir, ".sqlite_probe.db")
        for f in (p, p + "-journal", p + "-wal"):
            if os.path.exists(f):
                try:
                    os.remove(f)
                except Exception:
                    pass
        c = sqlite3.connect(p)
        c.executescript("CREATE TABLE probe(a); INSERT INTO probe VALUES(1);")
        c.commit()
        c.execute("SELECT * FROM probe").fetchall()
        c.close()
        for f in (p, p + "-journal", p + "-wal"):
            if os.path.exists(f):
                os.remove(f)
        return True, ""
    except Exception as e:
        return False, str(e)


def setup_work(home=None):
    global WORK, DATA_DIR, DB_PATH, DIST, SEED, FALLBACK_NOTE
    if home:
        home = os.path.expanduser(home)
        candidates = [home, os.path.expanduser("~/.xiaoben-admin")]
    elif os.path.exists(os.path.join(ROOT, "seed.json")):
        candidates = [ROOT, BASE, os.path.expanduser("~/.xiaoben-admin")]  # 独立包：就近存放
    else:
        candidates = [BASE, ROOT, os.path.expanduser("~/.xiaoben-admin")]
    chosen = None
    tried = []
    for d in candidates:
        if not d:
            continue
        if not writable(d):
            tried.append((d, "目录不可写"))
            continue
        ok, err = sqlite_probe(os.path.join(d, "data"))
        if not ok:
            tried.append((d, "SQLite 不可写：" + err))
            continue
        chosen = d
        break
    if not chosen:
        msg = ["找不到可用的运行目录（需要能建 SQLite 数据库，外接 exFAT 盘或只读卷可能不支持）："]
        for d, why in tried:
            msg.append("  - %s：%s" % (d, why))
        msg.append("请用 --home 指定本机可写目录，例如：python3 admin/admin.py --home ~/.xiaoben-admin")
        raise SystemExit("\n".join(msg))
    if chosen != (candidates[0] if candidates else None):
        FALLBACK_NOTE = "原目录不可写（%s），已自动切换到 %s" % (
            ", ".join("%s(%s)" % (d, w) for d, w in tried[:2]), chosen)
    WORK = chosen
    DATA_DIR = os.path.join(WORK, "data")
    DB_PATH = os.path.join(DATA_DIR, "xiaoben.db")
    DIST = os.path.join(WORK, "out", "bank")
    os.makedirs(DATA_DIR, exist_ok=True)
    os.makedirs(DIST, exist_ok=True)
    for cand in (os.path.join(DATA_DIR, "seed.json"), os.path.join(ROOT, "seed.json"),
                 os.path.join(BASE, "app", "src", "main", "assets", "seed.json"),
                 os.path.join(BASE, "data", "seed.json")):
        if os.path.exists(cand):
            SEED = cand
            break


def load_sections():
    global KIDMAP, CATALOG
    if os.path.exists(SECTIONS_FILE):
        s = json.load(open(SECTIONS_FILE, encoding="utf-8"))
        KIDMAP = s.get("kidmap", {})
        CATALOG = s.get("catalog", {})
    else:
        KIDMAP, CATALOG = {}, {}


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
      correct INTEGER, correct_arr TEXT DEFAULT '', type TEXT DEFAULT 'single', image TEXT DEFAULT '',
      analysis TEXT, extend TEXT, status TEXT DEFAULT 'published',
      source TEXT DEFAULT 'self', source_url TEXT DEFAULT '', license TEXT DEFAULT 'ok',
      confidence REAL DEFAULT 1.0, updated_at TEXT,
      enabled INTEGER DEFAULT 1, created_at TEXT, published_at TEXT);
    CREATE TABLE IF NOT EXISTS study(
      id TEXT PRIMARY KEY, type TEXT, sort INTEGER, payload TEXT, updated_at TEXT);
    CREATE TABLE IF NOT EXISTS release(
      version INTEGER PRIMARY KEY, created_at TEXT, note TEXT, files TEXT, counts TEXT, is_current INTEGER DEFAULT 0);
    CREATE TABLE IF NOT EXISTS video(
      kid TEXT NOT NULL, url TEXT NOT NULL, title TEXT, author TEXT, likes INTEGER DEFAULT 0,
      status TEXT DEFAULT 'published', updated_at TEXT, PRIMARY KEY(kid, url));
    CREATE TABLE IF NOT EXISTS kv(k TEXT PRIMARY KEY, v TEXT);
    """)
    migrate(c)
    if not c.execute("SELECT COUNT(*) FROM knowledge").fetchone()[0] and os.path.exists(SEED):
        seed(c)
    c.execute("UPDATE question SET created_at=updated_at WHERE created_at IS NULL OR created_at=''")
    c.execute("UPDATE question SET published_at=updated_at WHERE (published_at IS NULL OR published_at='') AND status='published'")
    c.commit()
    c.close()


def migrate(c):
    """P0-2：老库自动补列，不丢数据。"""
    add = {
        "knowledge": [("section_no", "TEXT DEFAULT ''"), ("chapter", "TEXT DEFAULT ''"),
                     ("edition", "TEXT DEFAULT ''")],
        "question": [("batch", "TEXT DEFAULT ''"), ("correct_arr", "TEXT DEFAULT ''"),
                     ("type", "TEXT DEFAULT 'single'"), ("image", "TEXT DEFAULT ''"),
                     ("enabled", "INTEGER DEFAULT 1"), ("created_at", "TEXT DEFAULT ''"),
                     ("published_at", "TEXT DEFAULT ''")],
    }
    for table, cols in add.items():
        exist = {r["name"] for r in c.execute("PRAGMA table_info(%s)" % table).fetchall()}
        for name, typ in cols:
            if name not in exist:
                c.execute("ALTER TABLE %s ADD COLUMN %s %s" % (table, name, typ))
                print("迁移：%s 增加列 %s" % (table, name))
    # 老题补时间：created_at / published_at 缺省回填 updated_at
    c.execute("UPDATE question SET created_at=updated_at WHERE created_at IS NULL OR created_at=''")
    c.execute("UPDATE question SET published_at=updated_at WHERE (published_at IS NULL OR published_at='') AND status='published'")
    # 用 sections.json 回填节号（只在为空时写，避免覆盖人工填写）
    for kid, meta in KIDMAP.items():
        c.execute("UPDATE knowledge SET section_no=?, chapter=? WHERE id=? AND (section_no IS NULL OR section_no='')",
                  (meta.get("sec", ""), meta.get("chapter", ""), kid))


def seed(c):
    s = json.load(open(SEED, encoding="utf-8"))
    for v in (s.get("videos") or []):
        if not v.get("url"):
            continue
        c.execute("INSERT OR REPLACE INTO video(kid,url,title,author,likes,status,updated_at) VALUES(?,?,?,?,?,?,?)",
                  (v.get("kid", ""), v["url"], v.get("title", ""), v.get("author", ""),
                   int(v.get("like", 0) or 0), "published", now()))
    for k in s["knowledge"]:
        meta = KIDMAP.get(k["id"], {})
        c.execute("""INSERT OR REPLACE INTO knowledge
          (id,subject,term,title,level,tags,intro,points,teach,example,ex_solve,extend,mistakes,mastery,status,updated_at,section_no,chapter,edition)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (k["id"], k["subject"], k["term"], k["title"], k["level"], k["tags"], k["intro"],
                   k["points"], k["teach"], k["example"], k["exSolve"], k["extend"], k["mistakes"],
                   k.get("mastery", 60), "published", now(), meta.get("sec", ""), meta.get("chapter", ""), k.get("edition", "")))
    seen = {}
    for q in s["questions"]:
        kid = q.get("kid", "")
        seen[kid] = seen.get(kid, 0) + 1
        qid = q.get("id") or "%s-q%03d" % (kid, seen[kid])
        subj = q.get("subject", "") or KIDMAP.get(kid, {}).get("subject", "")
        corr = q["correct"]
        ca = corr if isinstance(corr, list) else []
        c.execute("""INSERT OR REPLACE INTO question
          (id,kid,subject,level,stem,options,correct,correct_arr,type,image,analysis,extend,status,source,source_url,license,confidence,updated_at,batch)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (qid, kid, subj, q.get("level", "中等"), q["stem"],
                   json.dumps(q["options"], ensure_ascii=False), (ca[0] if ca else corr),
                   json.dumps(ca) if ca else "", q.get("type", "single"), q.get("image", ""),
                   q["analysis"], q.get("extend", ""), "published", "self", "", "ok", 1.0, now(), "seed"))
    for t, rrows in s.get("study", {}).items():
        c.execute("DELETE FROM study WHERE type=?", (t,))
        for i, row in enumerate(rrows):
            c.execute("INSERT OR REPLACE INTO study VALUES(?,?,?,?,?)",
                      ("%s-%03d" % (t, i), t, i, json.dumps(row, ensure_ascii=False), now()))
    c.execute("INSERT OR REPLACE INTO kv VALUES('seed_version', ?)", (str(s.get("version", "")),))
    c.execute("INSERT OR REPLACE INTO kv VALUES('seed_counts', ?)",
              (json.dumps({"knowledge": len(s["knowledge"]), "questions": len(s["questions"])}),))
    if not c.execute("SELECT 1 FROM kv WHERE k='api_token'").fetchone():
        c.execute("INSERT OR REPLACE INTO kv VALUES('api_token', ?)", (secrets.token_hex(16),))


def kv_get(c, k, default=""):
    r = c.execute("SELECT v FROM kv WHERE k=?", (k,)).fetchone()
    return r["v"] if r else default


def kv_set(c, k, v):
    c.execute("INSERT OR REPLACE INTO kv VALUES(?,?)", (k, str(v)))


def rows(c, sql, args=()):
    return [dict(r) for r in c.execute(sql, args).fetchall()]


# 只去空白与纯标点，保留 + - × ÷ = < > 等运算符（否则「√8×√2」与「√8+√2」会被误判重复）
STOP_PUNCT = re.compile(r"[^\w\u4e00-\u9fa5+\-×÷*/=<>≤≥%√°²³^]")


def norm_stem(x):
    """题干归一化：去空白与标点、统一大小写，用于查重。"""
    return STOP_PUNCT.sub("", (x or "")).lower()


def dup_index(c, exclude_id=""):
    """返回 {归一化题干: 已存在的题 ID}"""
    idx = {}
    for r in c.execute("SELECT id, stem FROM question").fetchall():
        if exclude_id and r["id"] == exclude_id:
            continue
        k = norm_stem(r["stem"])
        if k:
            idx.setdefault(k, r["id"])
    return idx


def edition_of(kid, kmap):
    if kid and not kid.startswith("@"):
        k = kmap.get(kid)
        return (k.get("edition") if k else "") or ""
    if kid and kid.startswith("@bm"):
        return "北师大版"
    if kid and kid.startswith("@he"):
        return "沪教版"
    return ""


def public_q(r):
    r["options"] = json.loads(r["options"]) if isinstance(r["options"], str) else r["options"]
    ca = r.get("correct_arr") or ""
    try:
        r["correctArr"] = json.loads(ca) if ca else []
    except Exception:
        r["correctArr"] = []
    if not r.get("type"):
        r["type"] = "multi" if len(r.get("correctArr") or []) > 1 else "single"
    r["image"] = r.get("image") or ""
    return r


def seed_q(r):
    """后台行 → App seed.json 的题目口径。"""
    q = {"id": r["id"], "kid": r.get("kid", ""), "subject": r.get("subject", ""),
         "level": r.get("level", "中等"), "stem": r["stem"], "options": r["options"],
         "correct": r["correct"], "analysis": r.get("analysis", ""), "extend": r.get("extend", "")}
    if r.get("image"):
        q["image"] = r["image"]
    t = r.get("type") or "single"
    ca = r.get("correctArr") or []
    if t == "multi" and ca:
        q["type"] = "multi"
        q["correct"] = ca
    elif t == "judge":
        q["type"] = "judge"
        q["correct"] = ca[0] if ca else r["correct"]
    return q


# ---------------- 发布前体检 P1-6 ----------------
CN_MIX = re.compile(r"[\u4e00-\u9fa5][,.;:?!]")


def health():
    """返回 errors（阻断发布）/ warnings（可发布但需注意）/ 覆盖统计。"""
    c = conn()
    kn = rows(c, "SELECT * FROM knowledge WHERE status='published'")
    kn_all = rows(c, "SELECT * FROM knowledge")
    qs = [public_q(x) for x in rows(c, "SELECT * FROM question WHERE status='published' AND enabled=1")]
    vcount = c.execute("SELECT COUNT(*) FROM video WHERE status='published'").fetchone()[0]
    seed_ver = kv_get(c, "seed_version", "")
    seed_counts = kv_get(c, "seed_counts", "{}")
    c.close()

    errors, warns = [], []
    kids = {k["id"]: k for k in kn}
    kids_all = {k["id"]: k for k in kn_all}

    # 1) 题目自身
    seen_stem = {}
    q_by_kid = {}
    chapter_kids = {}
    for q in qs:
        kid = q["kid"] or ""
        if kid.startswith("@"):                      # 章节测试题：kid=@ckey，不对应考点
            chapter_kids[kid[1:]] = chapter_kids.get(kid[1:], 0) + 1
            if not (q.get("subject") or "").strip():
                errors.append("题目 %s 是章节题但缺学科，发布后无法归入学科包" % q["id"])
        else:
            q_by_kid[kid] = q_by_kid.get(kid, 0) + 1
        opts = q["options"]
        tag = "题目 %s" % q["id"]
        if kid.startswith("@"):
            pass
        elif kid not in kids_all:
            errors.append("%s 的考点 %s 不存在" % (tag, q["kid"]))
        elif q["kid"] not in kids:
            warns.append("%s 的考点 %s 仍是草稿，发布后会被过滤" % (tag, q["kid"]))
        qtype = q.get("type") or "single"
        ca = q.get("correctArr") or []
        if len(opts) < 2:
            errors.append("%s 选项少于 2 个" % tag)
        if qtype == "multi":
            if len(ca) < 2:
                errors.append("%s 是多选题但正确项少于 2 个" % tag)
            elif any((not isinstance(i, int)) or i < 0 or i >= len(opts) for i in ca):
                errors.append("%s 多选答案索引越界" % tag)
        elif qtype == "judge":
            if len(opts) != 2:
                errors.append("%s 是判断题但选项不是 2 个" % tag)
            if not ca and (not isinstance(q["correct"], int) or q["correct"] not in (0, 1)):
                errors.append("%s 判断题答案必须是 0 或 1" % tag)
        elif not isinstance(q["correct"], int) or q["correct"] < 0 or q["correct"] >= len(opts):
            errors.append("%s 答案索引越界" % tag)
        img = (q.get("image") or "").strip()
        if img and not (img.startswith("http://") or img.startswith("https://") or img.startswith("fig/")):
            warns.append("%s 的配图既不是 http(s) 地址也不是 fig/ 内置路径，App 可能加载不到" % tag)
        an = (q["analysis"] or "").strip()
        if len(an) < 10:
            errors.append("%s 解析过短（%d 字）" % (tag, len(an)))
        norm = re.sub(r"\s+", "", q["stem"] or "")
        if norm in seen_stem:
            errors.append("%s 与 %s 题干重复" % (tag, seen_stem[norm]))
        else:
            seen_stem[norm] = q["id"]
        if len(set(o.strip() for o in opts)) != len(opts):
            errors.append("%s 选项有重复" % tag)
        m = re.findall(r"故选\s*([A-D])|答案\s*[:：]?\s*([A-D])", an)
        if m and qtype == "single":
            pick = (m[-1][0] or m[-1][1] or "").strip()
            if pick and "ABCD".index(pick) != q["correct"] and q["correct"] < 4:
                errors.append("%s 解析写「%s」，但答案索引是 %s" % (tag, pick, "ABCD"[q["correct"]]))
        if "$" in (q["stem"] or "") or "\\(" in (q["stem"] or ""):
            warns.append("%s 题干里有 LaTeX 残留" % tag)
        if CN_MIX.search(q["stem"] or ""):
            warns.append("%s 中文里混了半角标点" % tag)
        if len(opts) > 4:
            warns.append("%s 选项 %d 个，App 只展示前 4 个" % (tag, len(opts)))

    # 2) 考点自身
    for k in kn:
        if not k.get("section_no"):
            warns.append("考点 %s（%s）未归到小节，App 目录页会落到章级" % (k["id"], k["title"]))
        if len((k.get("teach") or "").strip()) < 40:
            warns.append("考点 %s 讲解过短，详情页会显得空" % k["id"])

    # 3) 小节覆盖（只对有目录的学科×学期）
    sec_ok, sec_total = 0, 0
    sec_points = {}
    for k in kn:
        sec_points.setdefault((k["subject"], k["term"], k.get("section_no") or ""), []).append(k)
    for key, rrows in CATALOG.items():
        parts = key.split("|")
        for row in rrows:
            chapter, no, title = row[0], row[1], row[2]
            sec_total += 1
            pts = sec_points.get((parts[0], parts[1], no), [])
            if not pts:
                errors.append("%s %s %s %s 没有考点" % (parts[0], parts[1], no, title))
                continue
            sec_ok += 1
            if sum(1 for k in pts if q_by_kid.get(k["id"], 0) > 0) == 0:
                errors.append("%s %s %s 的 %d 个考点都没有配套题目" % (parts[0], no, title, len(pts)))

    # 3.5) 章节测试题：题目脚本校验
    for ck, n in chapter_kids.items():
        if n < 3:
            warns.append("章节 %s 只有 %d 道测试题，App 里会显得单薄（建议 >=3）" % (ck, n))

    # 4) 与 App 内置版本的一致性（P0-1）
    try:
        sc = json.loads(seed_counts) if seed_counts else {}
    except Exception:
        sc = {}
    if sc and (sc.get("knowledge", 0) != len(kn) or sc.get("questions", 0) != len(qs)):
        warns.append("后台已发布 %d 考点 / %d 题，与 App 内置 seed（%s 考点 / %s 题）数量不一致；"
                     "发布前请确认后台是全量，否则 App 会被整体替换成后台这一份"
                     % (len(kn), len(qs), sc.get("knowledge"), sc.get("questions")))

    return {"errors": errors, "warnings": warns,
            "counts": {"knowledge": len(kn), "questions": len(qs),
                       "section_total": sec_total, "section_filled": sec_ok,
                       "chapter_total": len(chapter_kids),
                       "chapter_questions": sum(chapter_kids.values()),
                       "section_questions": len(qs) - sum(chapter_kids.values()),
                       "chapter_min": min(chapter_kids.values()) if chapter_kids else 0,
                       "videos": vcount},
            "seed_version": seed_ver, "seed_counts": sc,
            "chapters": sorted([{"ckey": k, "n": v} for k, v in chapter_kids.items()], key=lambda x: x["ckey"])}


# ---------------- 发布 P0-3 / P0-4 ----------------
def next_version(c, want=None):
    last_seed = kv_get(c, "seed_version", "0")
    try:
        seed_int = int(re.sub(r"[^0-9]", "", last_seed) or 0)
    except Exception:
        seed_int = 0
    cur = c.execute("SELECT MAX(version) FROM release").fetchone()[0] or 0
    if want:
        want = int(want)
        if want <= max(cur, seed_int):
            return None, "版本号 %d 必须大于当前发布版本 %d 与 App 内置版本 %d" % (want, cur, seed_int)
        return want, ""
    auto = max(int(datetime.now().strftime("%Y%m%d")) * 100 + 1, cur + 1, seed_int + 1)
    return auto, ""


def publish(note="", version=None, force=False):
    h = health()
    if h["errors"]:
        return {"ok": False, "problems": h["errors"], "warnings": h["warnings"]}

    c = conn()
    ver, err = next_version(c, version)
    if not ver:
        c.close()
        return {"ok": False, "problems": [err], "warnings": h["warnings"]}
    kn = rows(c, "SELECT * FROM knowledge WHERE status='published' ORDER BY subject, term, section_no, id")
    qs = [public_q(x) for x in rows(c, "SELECT * FROM question WHERE status='published' AND enabled=1 ORDER BY kid, id")]
    st = rows(c, "SELECT * FROM study ORDER BY type, sort")

    os.makedirs(DIST, exist_ok=True)
    vd = [{"kid": r["kid"], "title": r["title"], "author": r["author"], "like": r["likes"], "url": r["url"]}
          for r in rows(c, "SELECT * FROM video WHERE status='published' ORDER BY kid")]
    kid2subj = {k["id"]: k["subject"] for k in kn}
    for q in qs:
        if not q.get("subject"):
            q["subject"] = kid2subj.get(q["kid"], "")
    files = []
    for subj in SUBJECTS:
        skeys = [{k: v for k, v in x.items() if k not in ("status", "updated_at", "batch")}
                 for x in kn if x["subject"] == subj]
        sq = [seed_q(x) for x in qs if (x["subject"] or "") == subj]
        if not skeys and not sq:
            continue
        name = "bank-%s-%s.json" % (ver, SLUG[subj])
        sv = [x for x in vd if (x["kid"] in kid2subj and kid2subj[x["kid"]] == subj)]
        payload = {"version": ver, "subject": subj, "knowledge": skeys, "questions": sq, "videos": sv}
        write_json(os.path.join(DIST, name), payload)
        files.append({"subject": subj, "file": name, "sha256": sha256(os.path.join(DIST, name)),
                      "knowledge": len(skeys), "questions": len(sq), "url": ""})

    study_rows = {}
    for r in st:
        study_rows.setdefault(r["type"], []).append(json.loads(r["payload"]))
    sname = "bank-%s-study.json" % ver
    write_json(os.path.join(DIST, sname), {"version": ver, "study": study_rows})
    study_meta = {"file": sname, "sha256": sha256(os.path.join(DIST, sname)), "url": ""}

    # P0-3：整包（可直接替换 App 的 assets/seed.json）
    seed_payload = {"version": ver, "generated_at": now(), "knowledge": [
        {"id": x["id"], "subject": x["subject"], "term": x["term"], "title": x["title"], "level": x["level"],
         "tags": x["tags"], "intro": x["intro"], "points": x["points"], "teach": x["teach"],
         "example": x["example"], "exSolve": x["ex_solve"], "extend": x["extend"],
         "mistakes": x["mistakes"], "mastery": x["mastery"],
         "edition": x.get("edition", "")} for x in kn],
        "questions": [seed_q(x) for x in qs],
        "study": study_rows, "videos": vd}
    whole_name = "seed-%s.json" % ver
    write_json(os.path.join(DIST, whole_name), seed_payload)
    whole_meta = {"file": whole_name, "sha256": sha256(os.path.join(DIST, whole_name)),
                  "knowledge": len(kn), "questions": len(qs), "url": ""}

    index = {"version": ver, "generated_at": now(),
             "knowledge": len(kn), "questions": len(qs), "subjects": files,
             "whole": whole_name, "videos": len(vd), "warnings": len(h["warnings"])}
    write_json(os.path.join(DIST, "index.json"), index)

    manifest = {"version": ver, "generated_at": now(), "force": bool(force),
                "study": study_meta, "files": files, "whole": whole_meta}
    write_json(os.path.join(DIST, "manifest.json"), manifest)

    c.execute("UPDATE release SET is_current=0")
    c.execute("INSERT OR REPLACE INTO release VALUES(?,?,?,?,?,1)",
              (ver, now(), note, json.dumps(files + [study_meta, whole_meta], ensure_ascii=False),
               json.dumps({"knowledge": len(kn), "questions": len(qs)})))
    kv_set(c, "last_publish", now())
    c.commit()
    c.close()

    aka_cmd = CONFIG.get("aka_cmd") or os.environ.get("AKA_CMD", "")
    if aka_cmd:
        report = upload(aka_cmd)
    else:
        report = [{"file": f["file"], "ok": False, "url": "",
                   "error": "未配置上传命令（--aka-cmd / AKA_CMD），仅本地可用"}
                  for f in files + [study_meta, whole_meta]]
    return {"ok": True, "version": ver, "files": files, "study": study_meta, "whole": whole_meta,
            "knowledge": len(kn), "questions": len(qs), "warnings": h["warnings"],
            "upload_configured": bool(aka_cmd), "upload": report}


def upload(cmd):
    """逐文件调用上传命令，返回回执：文件 / 是否成功 / URL / 失败原因。"""
    man_path = os.path.join(DIST, "manifest.json")
    man = json.load(open(man_path, encoding="utf-8"))
    report = []
    targets = man["files"] + [man["study"]] + ([man["whole"]] if man.get("whole") else [])
    for f in targets:
        path = os.path.join(DIST, f["file"])
        url, emsg = "", ""
        try:
            out = subprocess.run(cmd.replace("{}", path), shell=True, capture_output=True,
                                 text=True, timeout=300)
            cand = (out.stdout or "").strip().splitlines()
            url = cand[-1] if cand else ""
            if not url.startswith("http"):
                emsg = "命令未返回 http 链接：" + ((out.stderr or out.stdout or "").strip()[:160] or "无输出")
                url = ""
        except Exception as e:
            emsg = "上传异常：%s" % e
        f["url"] = url
        report.append({"file": f["file"], "ok": bool(url), "url": url, "error": emsg})
    write_json(man_path, man)
    return report


def write_json(path, obj):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(tmp, path)


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


# ---------------- 导入 P1-5 ----------------
ALIAS = {
    "学科": "subject", "学期": "term", "节号": "section_no", "小节": "section_no",
    "kid": "kid", "考点id": "kid", "考点": "kid", "考点标题": "k_title", "知识点": "k_title",
    "题干": "stem", "题目": "stem",
    "选项a": "A", "a": "A", "选项b": "B", "b": "B", "选项c": "C", "c": "C", "选项d": "D", "d": "D",
    "答案": "answer", "正确答案": "answer", "难度": "level", "解析": "analysis",
    "举一反三": "extend", "变式": "extend",
    "题型": "type", "配图": "image", "图片": "image", "图片地址": "image",
}


def norm_header(h):
    return str(h or "").strip().replace(" ", "").replace("　", "").lower()


def parse_table(data, filename):
    """CSV / TSV / XLSX → (headers, body)。"""
    lower = (filename or "").lower()
    if lower.endswith((".xlsx", ".xlsm")):
        import openpyxl
        wb = openpyxl.load_workbook(io.BytesIO(data), data_only=True)
        ws = wb.active
        table = [[("" if c is None else str(c).strip()) for c in r] for r in ws.iter_rows(values_only=True)]
        table = [r for r in table if any(c for c in r)]
    else:
        raw = data.decode("utf-8-sig", errors="replace")
        if raw.count("\t") > raw.count(","):
            table = [r for r in csv.reader(io.StringIO(raw), delimiter="\t")]
        else:
            table = [r for r in csv.reader(io.StringIO(raw))]
        table = [[str(c).strip() for c in r] for r in table if any(str(c).strip() for c in r)]
    if not table:
        return [], []
    return [norm_header(h) for h in table[0]], [r for r in table[1:] if any(str(c).strip() for c in r)]


def map_columns(headers):
    idx = {}
    for i, h in enumerate(headers):
        key = ALIAS.get(h.lower()) or ALIAS.get(h)
        if key and key not in idx:
            idx[key] = i
    return idx


def dedup_report():
    c = conn()
    g = {}
    for r in c.execute("SELECT id,kid,stem,status FROM question ORDER BY id").fetchall():
        g.setdefault(norm_stem(r["stem"]), []).append(r)
    c.close()
    groups = []
    for k, items in g.items():
        if len(items) > 1:
            groups.append({"stem": items[0]["stem"], "count": len(items),
                           "items": [{"id": x["id"], "kid": x["kid"], "status": x["status"]} for x in items]})
    return {"groups": groups, "dup_groups": len(groups),
            "dup_questions": sum(x["count"] for x in groups)}


def preview_import(data, filename):
    """把表格转成「逐行校验结果」，不写库。"""
    headers, body = parse_table(data, filename)
    idx = map_columns(headers)
    c = conn()
    exist_norm = dup_index(c)
    c.close()
    seen_norm = {}
    res = []
    for n, r in enumerate(body, start=2):
        def cell(k):
            i = idx.get(k)
            return (str(r[i]).strip() if i is not None and i < len(r) else "") or ""
        opts = [cell(x) for x in ("A", "B", "C", "D")]
        opts = [o for o in opts if o]
        ans_raw = cell("answer").strip().upper().replace("、", ",").replace("，", ",").replace(" ", "")
        correct, correct_arr, qtype = None, [], (cell("type") or "single").lower()
        if re.fullmatch(r"[A-D](,[A-D])+", ans_raw):
            correct_arr = ["ABCD".index(c) for c in ans_raw.split(",")]
            correct = correct_arr[0]
            qtype = "multi"
        elif ans_raw in ("A", "B", "C", "D"):
            correct = "ABCD".index(ans_raw)
        elif re.fullmatch(r"[1-4]", ans_raw):
            correct = int(ans_raw) - 1
        issues = []
        if not cell("stem"):
            issues.append("缺题干")
        if len(opts) < 2:
            issues.append("选项不足 2 个")
        if correct is None:
            issues.append("答案需填 A/B/C/D 或 1-4")
        elif correct >= len(opts):
            issues.append("答案超出选项范围")
        if opts and len(set(opts)) != len(opts):
            issues.append("选项重复")
        if len(cell("analysis")) < 10:
            issues.append("解析少于 10 字")
        kid = cell("kid")
        meta = KIDMAP.get(kid, {})
        if kid.startswith("@") and not (cell("subject") or meta.get("subject")):
            issues.append("章节题（kid 以 @ 开头）必须填学科")
        nk = norm_stem(cell("stem"))
        dup_of = ""
        if nk:
            if nk in seen_norm:
                dup_of = seen_norm[nk]
                issues.append("与第 %s 行题干重复" % dup_of)
            elif nk in exist_norm:
                dup_of = exist_norm[nk]
                issues.append("与库内已有题目重复（%s）" % dup_of)
            else:
                seen_norm[nk] = n
        res.append({
            "row": n, "ok": not issues, "issues": issues,
            "subject": cell("subject") or meta.get("subject", ""),
            "term": cell("term") or meta.get("term", ""),
            "section_no": cell("section_no") or meta.get("sec", ""),
            "kid": kid, "k_title": cell("k_title") or meta.get("title", ""),
            "stem": cell("stem"), "options": opts, "correct": correct,
            "correct_arr": correct_arr, "type": qtype, "image": cell("image"),
            "analysis": cell("analysis"), "level": cell("level") or "中等",
            "extend": cell("extend"),
        })
    return {"headers": headers, "mapped": idx, "rows": res,
            "ok_count": sum(1 for x in res if x["ok"]), "bad_count": sum(1 for x in res if not x["ok"])}


def commit_rows(payload, batch=None):
    """把校验通过的行写库：缺考点则按行内标题补建（草稿），题目按批次进审核。"""
    batch = batch or datetime.now().strftime("imp-%Y%m%d-%H%M%S")
    created_k, added_q, skipped, dup_skipped = 0, 0, [], 0
    c = conn()
    exist_norm = dup_index(c)
    for x in payload.get("rows", []):
        if not x.get("ok"):
            skipped.append({"row": x.get("row"), "issues": x.get("issues")})
            continue
        nk = norm_stem(x.get("stem", ""))
        if nk and nk in exist_norm:
            dup_skipped += 1
            skipped.append({"row": x.get("row"), "issues": ["重复题目，已跳过（库里已有 %s）" % exist_norm[nk]]})
            continue
        if nk:
            exist_norm[nk] = "新导入第%s行" % x.get("row")
        kid = x["kid"] or ("k-%s" % secrets.token_hex(4))
        is_chapter = kid.startswith("@")
        if not is_chapter and not c.execute("SELECT 1 FROM knowledge WHERE id=?", (kid,)).fetchone():
            meta = KIDMAP.get(kid, {})
            subj = x["subject"] or meta.get("subject", "")
            term = x["term"] or meta.get("term", "")
            title = x["k_title"] or x["stem"][:16]
            sec = x["section_no"] or meta.get("sec", "")
            chapter = meta.get("chapter", "")
            for key, rrow in CATALOG.items():
                parts = key.split("|")
                if parts[0] == subj and parts[1] == term:
                    for row in rrow:
                        if row[1] == sec:
                            chapter = row[0]
            c.execute("""INSERT OR REPLACE INTO knowledge
              (id,subject,term,title,level,tags,intro,points,teach,example,ex_solve,extend,mistakes,mastery,status,updated_at,section_no,chapter,edition)
              VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                      (kid, subj, term, title, "中等", "", "导入时补建，待补充讲解", "",
                       "导入时补建，待补充详细讲解", "", "", "", "", 60, "draft", now(), sec, chapter))
            created_k += 1
        qid = "%s-q%s" % (kid, secrets.token_hex(2))
        subj = x["subject"] or ""
        if not subj:
            r = c.execute("SELECT subject FROM knowledge WHERE id=?", (kid,)).fetchone()
            subj = r["subject"] if r else ""
        c.execute("""INSERT OR REPLACE INTO question
          (id,kid,subject,level,stem,options,correct,correct_arr,type,image,analysis,extend,status,source,source_url,license,confidence,updated_at,batch)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (qid, kid, subj, x["level"] or "中等", x["stem"],
                   json.dumps(x["options"], ensure_ascii=False), x["correct"],
                   json.dumps(x.get("correct_arr", [])) if x.get("correct_arr") else "",
                   x.get("type", "single"), x.get("image", ""), x["analysis"],
                   x.get("extend", ""), "draft", "import", "", "unknown", 0.8, now(), batch))
        added_q += 1
    c.commit()
    c.close()
    return {"ok": True, "batch": batch, "questions": added_q, "knowledge_created": created_k,
            "duplicates_skipped": dup_skipped, "skipped": skipped}


def template_rows():
    header = ["学科", "学期", "节号", "kid", "考点标题", "题干", "选项A", "选项B", "选项C", "选项D",
              "答案", "解析", "难度", "举一反三"]
    example = ["数学", "八年级上册", "11.2", "m28", "三角形的高、中线与角平分线",
               "在 △ABC 中，AD 是 BC 边上的高，则（　）", "AD ⊥ BC", "AD 平分 ∠BAC", "BD = DC", "AD = BC",
               "A", "高与对边垂直，所以 AD ⊥ BC；中线才满足 BD = DC，角平分线平分角。", "基础",
               "变式：钝角三角形有两条高落在形外。"]
    return header, example


def template_csv():
    buf = io.StringIO()
    w = csv.writer(buf)
    for r in template_rows():
        w.writerow(r)
    return buf.getvalue()


def template_xlsx():
    import openpyxl
    from openpyxl.styles import Font
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "题目"
    header, example = template_rows()
    ws.append(header)
    ws.append(example)
    for c in ws[1]:
        c.font = Font(bold=True)
    widths = [10, 14, 8, 10, 30, 60, 16, 16, 16, 16, 8, 60, 8, 30]
    for i, w in enumerate(widths):
        ws.column_dimensions[chr(65 + i)].width = w
    ws2 = wb.create_sheet("说明")
    for line in ["列名说明",
                 "学科：数学/物理/语文/英语/生物/历史/地理/道德与法治",
                 "学期：八年级上册 / 八年级下册",
                 "节号：如 11.2（可留空，会按 kid 自动带出）",
                 "kid：考点 id，如 m28；kid 不存在时按「考点标题」自动补建一个草稿考点",
                 "答案：A/B/C/D 或 1-4",
                 "难度：基础/中等/较难",
                 "导入后题目先进入「草稿与审核」，可整批通过。"]:
        ws2.append([line])
    ws2.column_dimensions["A"].width = 80
    out = io.BytesIO()
    wb.save(out)
    return out.getvalue()


# ---------------- HTTP ----------------
LOGIN = """<!doctype html><meta charset="utf-8"><title>小笨AI 题库后台</title>
<style>body{font-family:-apple-system,"PingFang SC",sans-serif;background:radial-gradient(1000px 500px at 20% 0%,rgba(47,123,255,.28),transparent 60%),linear-gradient(180deg,#070b16,#0a1020);display:flex;align-items:center;justify-content:center;height:100vh;margin:0;color:#e6efff}
.box{background:linear-gradient(180deg,rgba(20,32,58,.95),rgba(9,16,30,.95));border:1px solid rgba(120,170,255,.22);padding:30px;border-radius:16px;box-shadow:0 20px 60px rgba(0,0,0,.5);width:310px}
h2{margin:0 0 18px;font-size:18px;letter-spacing:.5px}h2 b{background:linear-gradient(90deg,#6ea8ff,#37e6ff);-webkit-background-clip:text;background-clip:text;color:transparent}
input{width:100%;padding:11px;border:1px solid rgba(120,170,255,.28);border-radius:10px;font-size:14px;box-sizing:border-box;background:rgba(8,14,28,.8);color:#e9f2ff;outline:none}
input:focus{border-color:#37e6ff;box-shadow:0 0 0 3px rgba(55,230,255,.1)}
button{width:100%;margin-top:14px;padding:11px;border:0;border-radius:10px;background:linear-gradient(135deg,#2f7bff,#15b9ff);color:#fff;font-size:14px;cursor:pointer;box-shadow:0 8px 24px rgba(47,123,255,.35)}
p{color:#8ea3c4;font-size:12px;margin-top:14px}</style>
<div class="box"><h2><b>小笨AI</b> · 题库后台 v3.6.2</h2>
<input id="pwd" type="password" placeholder="管理口令" onkeydown="if(event.key==='Enter')go()">
<button onclick="go()">进入</button><p>仅限本机/局域网访问</p></div>
<script>async function go(){const r=await fetch('/api/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({password:document.getElementById('pwd').value})});
if(r.ok)location.reload();else alert('口令错误');}</script>"""


PAGE = r"""<!doctype html><html><meta charset="utf-8"><title>小笨AI 题库后台</title>
<style>
:root{--bg:#070b16;--bg2:#0b1224;--line:rgba(120,170,255,.14);--txt:#e6efff;--sub:#8ea3c4;--pri:#2f7bff;--cyan:#37e6ff;--green:#2ee6a8;--red:#ff5f74;--amber:#ffbf47}
*{box-sizing:border-box}
body{margin:0;font-family:-apple-system,"PingFang SC",sans-serif;background:
 radial-gradient(1200px 600px at 10% -10%,rgba(47,123,255,.25),transparent 60%),
 radial-gradient(900px 500px at 100% 0%,rgba(55,230,255,.12),transparent 55%),
 linear-gradient(180deg,#070b16,#0a1020 60%,#070b16);color:var(--txt);font-size:16px;line-height:1.62;min-height:100vh}
header{position:sticky;top:0;z-index:6;background:rgba(8,14,28,.82);backdrop-filter:blur(14px);padding:14px 22px;display:flex;align-items:center;gap:14px;border-bottom:1px solid var(--line)}
h1{font-size:19px;margin:0;flex:1;letter-spacing:.5px}
h1 b{background:linear-gradient(90deg,#6ea8ff,#37e6ff);-webkit-background-clip:text;background-clip:text;color:transparent}
nav{display:flex;gap:8px;padding:14px 22px 0;flex-wrap:wrap}
nav button{border:1px solid transparent;background:rgba(255,255,255,.04);padding:9px 16px;border-radius:10px;cursor:pointer;color:#b7c7e2;font-size:15px;transition:.15s}
nav button:hover{border-color:rgba(55,230,255,.35);color:#fff}
nav button.on{background:linear-gradient(135deg,var(--pri),#18b6ff);color:#fff;box-shadow:0 6px 22px rgba(47,123,255,.35)}
main{padding:18px 22px 90px;max-width:1500px;margin:0 auto}
.card{background:linear-gradient(180deg,rgba(18,28,50,.92),rgba(12,20,38,.92));border:1px solid var(--line);border-radius:14px;padding:16px 18px;margin-bottom:14px;box-shadow:0 10px 30px rgba(0,0,0,.25)}
.card b{color:#fff}
table{width:100%;border-collapse:collapse}
th,td{padding:10px 8px;border-bottom:1px solid rgba(120,170,255,.12);text-align:left;font-size:14px;vertical-align:middle}
th{color:#9fb3d4;font-weight:600;font-size:13px;white-space:nowrap;background:rgba(10,18,34,.6)}
th.sort{cursor:pointer;user-select:none}
th.sort:hover{color:#fff}
th.sort.on{color:#6ee7ff}
.btn{border:1px solid rgba(120,170,255,.3);background:rgba(255,255,255,.05);color:#dce9ff;border-radius:9px;padding:8px 13px;cursor:pointer;font-size:14px;transition:.15s}
.btn:hover{border-color:var(--cyan);color:#fff;box-shadow:0 0 0 3px rgba(55,230,255,.08)}
.btn.pri{background:linear-gradient(135deg,#2f7bff,#15b9ff);border-color:transparent;color:#fff}
.btn.good{background:rgba(46,230,168,.14);border-color:rgba(46,230,168,.45);color:#7ff0c8}
.btn.danger{color:#ff9aa8;border-color:rgba(255,95,116,.35);background:rgba(255,95,116,.08)}
.btn.sm{padding:5px 9px;font-size:13px;border-radius:7px}
.grid{display:flex;gap:10px;flex-wrap:wrap}
.grid>div{flex:1;min-width:140px}
.stats{display:flex;gap:12px;flex-wrap:wrap;margin-bottom:6px}
.stat{background:linear-gradient(180deg,rgba(20,32,58,.95),rgba(11,19,36,.95));border:1px solid var(--line);border-radius:12px;padding:16px 20px;flex:1;min-width:130px}
.stat b{display:block;font-size:26px;margin-bottom:4px;color:#eaf3ff}
.stat span{color:var(--sub);font-size:13.5px}
label{display:block;color:var(--sub);font-size:13px;margin:12px 0 6px}
input,textarea,select{width:100%;padding:9px 11px;border:1px solid rgba(120,170,255,.22);border-radius:9px;font-size:14.5px;font-family:inherit;line-height:1.55;background:rgba(8,14,28,.75);color:#e9f2ff}
input::placeholder{color:#65799a}
input:focus,textarea:focus,select:focus{outline:none;border-color:var(--cyan);box-shadow:0 0 0 3px rgba(55,230,255,.1)}
textarea{min-height:92px}
.mask{position:fixed;inset:0;background:rgba(2,6,14,.7);backdrop-filter:blur(4px);display:none;align-items:center;justify-content:center;padding:22px;z-index:9}
.mask.on{display:flex}
.modal{background:linear-gradient(180deg,#111c34,#0b1426);border:1px solid rgba(120,170,255,.25);border-radius:16px;padding:20px;width:min(860px,100%);max-height:90vh;overflow:auto;color:var(--txt)}
.tag{display:inline-block;padding:2px 8px;border-radius:6px;background:rgba(47,123,255,.16);color:#8fbcff;font-size:12.5px;margin-right:5px;border:1px solid rgba(47,123,255,.25);white-space:nowrap}
.tag.g{background:rgba(46,230,168,.14);color:#71e8bd;border-color:rgba(46,230,168,.3)}
.tag.r{background:rgba(255,95,116,.14);color:#ff96a4;border-color:rgba(255,95,116,.3)}
.tag.y{background:rgba(255,191,71,.14);color:#ffcf7a;border-color:rgba(255,191,71,.32)}
.tag.ed{background:rgba(160,120,255,.16);color:#c3a6ff;border-color:rgba(160,120,255,.3)}
.tag.off{background:rgba(140,152,175,.12);color:#9aa8bf;border-color:rgba(140,152,175,.25)}
.hint{color:var(--sub);font-size:13.5px;line-height:1.8}
.nowrap{white-space:nowrap}
code{background:rgba(120,170,255,.12);padding:2px 7px;border-radius:5px;font-size:13.5px;color:#bcd4ff}
.err{color:#ff8a99}.ok{color:#61e8b8}
.row{display:flex;gap:10px;align-items:center;flex-wrap:wrap}
.bar{height:6px;background:rgba(120,170,255,.12);border-radius:4px;overflow:hidden;margin-top:6px}
.bar i{display:block;height:100%;background:linear-gradient(90deg,#2f7bff,#37e6ff)}
.qwrap{overflow:auto;max-height:calc(100vh - 300px);border:1px solid var(--line);border-radius:12px}
.qwrap table{min-width:1160px}
.qwrap th{position:sticky;top:0;z-index:2}
.filters th{padding:4px 4px 8px;background:rgba(9,16,30,.75)}
.filters input,.filters select{padding:5px 7px;font-size:12px;border-radius:6px;width:100%;box-sizing:border-box;min-width:70px}
.qwrap th:last-child,.qwrap td:last-child{position:sticky;right:0;background:#0b1424;box-shadow:-10px 0 14px rgba(0,0,0,.35);z-index:3}
.qwrap thead th:last-child{z-index:5}
@media (max-width:1400px){.qwrap th:last-child,.qwrap td:last-child{position:static;box-shadow:none}}
.chk{width:16px;height:16px;accent-color:#37e6ff}
.tbl-tools{display:flex;gap:8px;align-items:center;flex-wrap:wrap;margin-bottom:10px}
.pill{padding:4px 10px;border-radius:99px;border:1px solid var(--line);font-size:12.5px;color:var(--sub)}

/* 白底主题：?theme=light */
body.light{background:#f5f8fc;color:#1b2738}
body.light header{background:rgba(255,255,255,.92);border-bottom:1px solid rgba(30,60,120,.14)}
body.light h1 b{background:none;color:#155eef}
body.light nav button{background:#fff;border-color:rgba(30,60,120,.12);color:#33455f}
body.light nav button:hover{border-color:#2f7bff;color:#0f3d91}
body.light nav button.on{background:#2f7bff;color:#fff;box-shadow:0 6px 18px rgba(47,123,255,.25)}
body.light .card{background:#fff;border-color:rgba(30,60,120,.12);box-shadow:0 6px 18px rgba(18,40,80,.06)}
body.light .card b{color:#101c2e}
body.light th,body.light td{border-bottom-color:rgba(30,60,120,.1)}
body.light th{background:#f1f5fb;color:#41546f}
body.light th.sort:hover{color:#0f3d91}
body.light th.sort.on{color:#155eef}
body.light .btn{background:#fff;border-color:rgba(30,60,120,.18);color:#20334d}
body.light .btn:hover{border-color:#2f7bff;color:#0f3d91;box-shadow:0 0 0 3px rgba(47,123,255,.08)}
body.light .btn.good{background:#eafaf3;border-color:#a9e8cf;color:#0f7a55}
body.light .btn.danger{background:#fff0f2;border-color:#ffc4cd;color:#c22b40}
body.light .stat{background:#fff;border-color:rgba(30,60,120,.12)}
body.light .stat b{color:#101c2e}
body.light input,body.light textarea,body.light select{background:#fff;border-color:rgba(30,60,120,.2);color:#152238}
body.light input::placeholder{color:#9aa9bf}
body.light .mask{background:rgba(20,35,60,.35)}
body.light .modal{background:#fff;border-color:rgba(30,60,120,.15);color:#1b2738}
body.light .tag{background:#eef4ff;color:#2456a8;border-color:#cfe0ff}
body.light .tag.g{background:#e9faf2;color:#0f7a55;border-color:#b5ead3}
body.light .tag.r{background:#fff0f2;color:#c22b40;border-color:#ffc9d1}
body.light .tag.y{background:#fff8e8;color:#9a6a00;border-color:#ffe2a9}
body.light .tag.ed{background:#f4efff;color:#6340c9;border-color:#ddd0ff}
body.light .tag.off{background:#f2f4f8;color:#7c889c;border-color:#dde3ec}
body.light code{background:#eef4ff;color:#2456a8}
body.light .filters th{background:#f7f9fd}
body.light .qwrap th:last-child,body.light .qwrap td:last-child{background:#fff;box-shadow:-8px 0 12px rgba(18,40,80,.08)}
body.light .pill{border-color:rgba(30,60,120,.15);color:#5a6b83}
</style></style>
<header><h1><b>小笨AI</b> · 题库后台 <span class="hint" id="hd"></span></h1>
<span class="hint" id="viewTip"></span>
<button class="btn" id="themeBtn" onclick="toggleTheme()">白底</button>
<button class="btn sm" onclick="stepZoom(-5)">A−</button>
<button class="btn sm" onclick="stepZoom(5)">A+</button>
<button class="btn" onclick="loadAll()">刷新数据</button></header>
<nav>
<button class="on" data-t="home" onclick="tab('home')">概览</button>
<button data-t="health" onclick="tab('health')">一致性 / 体检</button>
<button data-t="q" onclick="tab('q')">题目</button>
<button data-t="k" onclick="tab('k')">考点</button>
<button data-t="study" onclick="tab('study')">背诵材料</button>
<button data-t="imp" onclick="tab('imp')">导入</button>
<button data-t="review" onclick="tab('review')">审核</button>
<button data-t="pub" onclick="tab('pub')">发布</button>
<button data-t="rel" onclick="tab('rel')">历史</button>
</nav>
<main id="main"></main>
<div class="mask" id="mask" onclick="if(event.target===this)closeModal()"><div class="modal" id="modal"></div></div>
<script>
const VIEW={theme:null,zoom:100};
function applyView(){
 const t=VIEW.theme||'dark', z=VIEW.zoom||100;
 document.body.classList.toggle('light',t==='light');
 document.body.style.zoom=(z/100).toFixed(2);
 const b=document.getElementById('themeBtn'); if(b)b.textContent=t==='light'?'深色':'白底';
 const tip=document.getElementById('viewTip'); if(tip)tip.textContent=`主题 ${t==='light'?'白底':'深色'} · 字号 ${z}%`;
}
function toggleTheme(){VIEW.theme=VIEW.theme==='light'?'dark':'light';localStorage.setItem('xb_theme',VIEW.theme);applyView();}
function stepZoom(d){VIEW.zoom=Math.min(150,Math.max(85,(VIEW.zoom||100)+d));localStorage.setItem('xb_zoom',VIEW.zoom);applyView();}
(function initView(){
 const q=new URLSearchParams(location.search);
 const t=q.get('theme')||localStorage.getItem('xb_theme')||'light';
 const z=parseInt(q.get('zoom')||localStorage.getItem('xb_zoom')||'105',10);
 VIEW.theme=t==='light'?'light':'dark'; VIEW.zoom=Number.isFinite(z)?z:100;
 const qz=q.get('zoom'); if(qz)localStorage.setItem('xb_zoom',VIEW.zoom);
 const qt=q.get('theme'); if(qt)localStorage.setItem('xb_theme',VIEW.theme);
 if(document.body)applyView(); else document.addEventListener('DOMContentLoaded',applyView);
})();
let S={}, curTab='home', F={term:'',subject:'',status:'',kw:'',edition:'',enabled:'',kedition:'',ksub:'',kkw:''}, PRE=null;
const api=async(p,o={})=>{const r=await fetch(p,Object.assign({headers:{'Content-Type':'application/json'}},o));if(r.status===401){location.reload();return null}const t=r.headers.get('content-type')||'';return t.includes('json')?r.json():r.text()};
const esc=s=>String(s==null?'':s).replace(/[&<>]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;'}[c]));
const pct=(a,b)=>b?Math.round(a*100/b):0;

async function loadAll(){
 S.stats=await api('/api/stats'); S.k=await api('/api/knowledge'); S.q=await api('/api/questions');
 S.st=await api('/api/study'); S.rel=await api('/api/releases'); S.sections=await api('/api/sections');
 if(curTab==='health'||curTab==='home') S.h=await api('/api/health');
 document.getElementById('hd').textContent=S.stats?('内置 v'+(S.stats.seed_version||'?')+' · 后台 '+S.stats.knowledge+' 考点 / '+S.stats.questions+' 题'):'';
 render();
}
function tab(t){curTab=t;document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('on',b.dataset.t===t));render()}
function render(){
 const m=document.getElementById('main');
 if(curTab==='home'){ const h=S.h||{counts:{},errors:[],warnings:[]};
  let sc={}; try{sc=JSON.parse(S.stats.seed_counts||'{}')}catch(e){}
  const same=(sc.knowledge===S.stats.knowledge&&sc.questions===S.stats.questions);
  m.innerHTML=`<div class="stats">
   <div class="stat"><b>${S.stats.questions}</b><span>题目</span></div>
   <div class="stat"><b>${S.stats.knowledge}</b><span>考点</span></div>
   <div class="stat"><b>${S.stats.draft_q+S.stats.draft_k}</b><span>待审草稿</span></div>
   <div class="stat"><b>${h.counts.section_filled||0}/${h.counts.section_total||0}</b><span>小节有精讲</span></div>
   <div class="stat"><b>${h.counts.chapter_questions||0}</b><span>章节测试题（${h.counts.chapter_total||0} 章）</span></div>
   <div class="stat"><b>${S.stats.releases}</b><span>发布次数</span></div></div>
  <div class="card"><div class="row"><b style="flex:1">数据一致性</b>
   <span class="tag ${same?'g':'r'}">${same?'与 seed 一致':'与 seed 不一致'}</span>
   <span class="hint">seed ${sc.knowledge||0} 考点 / ${sc.questions||0} 题</span></div>
   <div class="hint">后台已发布与 App 内置 seed 数量一致才安全；不一致时发布会把 App 内容整体替换成后台这份。</div>
   <div class="row" style="margin-top:10px"><button class="btn pri" onclick="tab('health')">去体检</button>
   <button class="btn" onclick="syncSeed()">以 seed 全量对齐</button></div></div>
  <div class="card"><b>待审核</b><div class="hint">题目草稿 ${S.stats.draft_q} 条 · 考点草稿 ${S.stats.draft_k} 条</div></div>`;
 } else if(curTab==='health'){
  const h=S.h||{errors:[],warnings:[],counts:{}};
  m.innerHTML=`<div class="card"><div class="row"><b style="flex:1">体检结果</b>
   <span class="tag ${h.errors.length?'r':'g'}">error ${h.errors.length}</span>
   <span class="tag ${h.warnings.length?'y':'g'}">warning ${h.warnings.length}</span>
   <button class="btn sm" onclick="tab('health');loadAll()">重新体检</button></div>
   <div class="grid" style="margin-top:12px">
    <div><div class="hint">已发布考点 / 题</div><b>${h.counts.knowledge||0} / ${h.counts.questions||0}</b></div>
    <div><div class="hint">小节覆盖</div><b>${h.counts.section_filled||0} / ${h.counts.section_total||0}</b>
     <div class="bar"><i style="width:${pct(h.counts.section_filled,h.counts.section_total)}%"></i></div></div>
    <div><div class="hint">章节测试</div><b>${h.counts.chapter_questions||0} 题 / ${h.counts.chapter_total||0} 章</b>
     <div class="hint">最少 ${h.counts.chapter_min||0} 题/章</div></div>
    <div><div class="hint">App 内置 seed</div><b>v${h.seed_version||'?'}</b></div></div></div></div>
  ${h.errors.length?`<div class="card"><b class="err">阻断发布（${h.errors.length}）</b><div class="hint">${h.errors.map(x=>'• '+esc(x)).join('<br>')}</div></div>`:''}
  ${h.warnings.length?`<div class="card"><b style="color:#c88400">提醒（${h.warnings.length}）</b><div class="hint">${h.warnings.slice(0,80).map(x=>'• '+esc(x)).join('<br>')}${h.warnings.length>80?'<br>… 其余 '+(h.warnings.length-80)+' 条':''}</div></div>`:''}
  <div class="card"><b>数据同步</b><div class="hint">把后台库整体重建为 App 内置 seed（${(h.seed_counts||{}).knowledge||0} 考点 / ${(h.seed_counts||{}).questions||0} 题，含章节测试），会清空后台自建内容。</div>
   <div class="row" style="margin-top:10px"><button class="btn pri" onclick="syncSeed()">以 seed 全量对齐</button>
   <a class="btn" href="/api/export_seed">导出当前库为 seed.json</a></div></div>`;
 } else if(curTab==='q'){
  const subs=['','数学','物理','语文','英语','生物','历史','地理','道德与法治'];
  m.innerHTML=`<div class="card"><div class="row">
   <span class="hint">教材版本</span>
   ${['','人教版','北师大版','沪教版'].map(e=>`<button class="btn sm ${F.edition===e?'pri':''}" onclick="F.edition='${e}';render()">${e||'全部'}</button>`).join('')}
   <span style="flex:1"></span>
   <select style="max-width:120px" onchange="F.term=this.value;render()">${['','八上','八下'].map(s=>`<option value="${s}" ${F.term===s?'selected':''}>${s||'全部学期'}</option>`).join('')}</select>
   <select style="max-width:150px" onchange="F.subject=this.value;render()">${subs.map(s=>`<option value="${s}" ${F.subject===s?'selected':''}>${s||'全部学科'}</option>`).join('')}</select>
   <select style="max-width:140px" onchange="F.status=this.value;render()">${['','draft','published'].map(s=>`<option value="${s}" ${F.status===s?'selected':''}>${s?({draft:'草稿',published:'已发布'})[s]:'全部状态'}</option>`).join('')}</select>
   <select style="max-width:140px" onchange="F.enabled=this.value;render()">${['','1','0'].map(s=>`<option value="${s}" ${F.enabled===s?'selected':''}>${s==='1'?'仅启用':s==='0'?'仅停用':'启用状态'}</option>`).join('')}</select>
   <button class="btn ghost" onclick="clearQF()">清空筛选</button>
   <button class="btn" onclick="dedupScan()">全库查重</button>
   <button class="btn pri" onclick="editQ()">新增题目</button></div></div>
   <div class="card"><div class="tbl-tools">
    <b>题目库</b><span class="pill" id="qcount"></span>
    <span style="flex:1"></span>
    <button class="btn sm ghost" onclick="QSEL.clear();renderQTable()">清空选择</button>
    <button class="btn sm good" onclick="qBatch(1)">批量启用</button>
    <button class="btn sm" onclick="qBatch(0)">批量停用</button>
    <button class="btn sm danger" onclick="qBatchDel()">批量删除</button></div>
    <div class="qwrap"><div id="qtable"></div></div>
    <div class="hint" style="margin-top:8px">停用的题不会进入发布包、也不计入体检题量；启用后重新发布才会上线。</div></div>`;
  renderQTable();
 } else if(curTab==='k'){
  const subs=['','数学','物理','语文','英语','生物','历史','地理','道德与法治'];
  m.innerHTML=`<div class="card"><div class="row">
   <span class="hint">教材版本</span>
   ${['','人教版','北师大版','沪教版'].map(e=>`<button class="btn sm ${F.kedition===e?'pri':''}" onclick="F.kedition='${e}';render()">${e||'全部'}</button>`).join('')}
   <span style="flex:1"></span>
   <select style="max-width:150px" onchange="F.ksub=this.value;render()">${subs.map(s=>`<option value="${s}" ${F.ksub===s?'selected':''}>${s||'全部学科'}</option>`).join('')}</select>
   <input placeholder="标题 / kid" style="max-width:200px" value="${esc(F.kkw||'')}" onchange="F.kkw=this.value;render()">
   <button class="btn pri" onclick="editK()">新增考点</button></div>
   <div class="hint">共 ${S.k.length} 个考点；未归节 ${S.k.filter(k=>!k.section_no).length} 个 · 点表头可排序，筛选行可按任意列查</div></div>
   <div class="card"><div class="qwrap"><div id="ktable"></div></div></div>`;
  renderKTable();
 } else if(curTab==='study'){
  m.innerHTML=`<div class="card"><div class="row"><b style="flex:1">背诵材料</b>
   <button class="btn pri" onclick="editStudy('')">新增</button></div>
   <div class="hint">类型：list（清单）/ text（段落）</div></div>
   <div class="card"><table><tr><th>类型</th><th>内容</th><th></th></tr>
   ${S.st.map((r,i)=>`<tr><td>${esc(r.type)}</td><td onclick="sDetail('${r.type}',${i})" style="cursor:pointer">${esc((r.payload||[]).join(' / ').slice(0,70))}</td>
    <td><button class="btn sm" onclick="editStudy('${r.id}')">编辑</button>
    <button class="btn sm danger" onclick="del('study','${r.id}')">删</button></td></tr>`).join('')}</table></div>`;
 } else if(curTab==='imp'){
  m.innerHTML=`<div class="card"><b>Excel / CSV 批量导入</b>
   <div class="hint">先下模板，按列填；上传后逐行校验，只写通过的行，题目进「审核」按批次处理。</div>
   <div class="row" style="margin-top:10px">
    <a class="btn" href="/api/template.xlsx">下载 xlsx 模板</a>
    <a class="btn" href="/api/template.csv">下载 csv 模板</a>
    <a class="btn" href="/api/export_seed">导出整包 seed.json</a></div>
   <label>选择文件（.xlsx / .csv）</label>
   <input type="file" id="impfile" accept=".xlsx,.csv" onchange="doPreview(this)"></div>
   <div id="previewCard"></div>
   <div class="card"><b>JSON 直接入库（AI 批量）</b><div class="hint">POST /api/draft，带 X-Api-Token 可在外部脚本调用。</div>
   <label>JSON</label><textarea id="impjson" placeholder='{"questions":[{"kid":"m1","stem":"…","options":["A","B","C","D"],"correct":0,"analysis":"…"}]}'></textarea>
   <div class="row" style="margin-top:10px"><button class="btn pri" onclick="doImport()">导入 JSON</button>
   <button class="btn" onclick="fillTpl()">填入示例</button>
   <button class="btn" onclick="showToken()">查看 API Token</button></div>
   <div id="curlhint" class="hint" style="margin-top:10px"></div>
   <div id="impout" class="hint" style="margin-top:10px"></div></div>`;
 } else if(curTab==='review'){
  const dq=S.q.filter(q=>q.status==='draft');
  const dk=S.k.filter(k=>k.status==='draft');
  const groups={}; dq.forEach(q=>{const b=q.batch||'(无批次)';groups[b]=groups[b]||[];groups[b].push(q)});
  const keys=Object.keys(groups).sort().reverse();
  m.innerHTML=`<div class="card"><b>题目草稿 ${dq.length} 条 · 分 ${keys.length} 批</b>
   <div class="hint">整批通过 = 全部置为已发布；整批拒绝 = 全部删除（不可恢复）。</div></div>`+
  (keys.length?keys.map(b=>`<div class="card"><div class="row"><b style="flex:1">${esc(b)} <span class="hint">${groups[b].length} 题</span></b>
   <button class="btn sm pri" onclick="batchAct('${esc(b)}','approve')">整批通过</button>
   <button class="btn sm danger" onclick="batchAct('${esc(b)}','reject')">整批拒绝</button></div>
   <table><tr><th>考点</th><th>题干</th><th>答案</th><th></th></tr>
   ${groups[b].map(q=>`<tr><td class="hint">${esc(q.kid)}</td><td onclick="qDetail('${q.id}')" style="cursor:pointer">${esc((q.stem||'').slice(0,70))}</td>
    <td>${'ABCD'[q.correct]}</td><td><button class="btn sm" onclick="oneAct('${q.id}','approve')">通过</button>
    <button class="btn sm" onclick="editQ('${q.id}')">改</button>
    <button class="btn sm danger" onclick="oneAct('${q.id}','reject')">删</button></td></tr>`).join('')}</table></div>`).join('')
   :'<div class="card"><div class="hint">没有待审题目。</div></div>')+
  (dk.length?`<div class="card"><b>考点草稿 ${dk.length} 条</b><div class="row" style="margin-top:8px">
   <button class="btn sm pri" onclick="batchActK('approve')">全部通过</button>
   <button class="btn sm danger" onclick="batchActK('reject')">全部删除</button></div>
   ${dk.map(k=>`<div class="row" style="padding:8px 0;border-bottom:1px solid #f4f5f8">
    <span class="tag">${esc(k.subject)}</span><b style="flex:1">${esc(k.title)}</b>
    <button class="btn sm" onclick="editK('${k.id}')">补讲解</button></div>`).join('')}</div>`:'');
 } else if(curTab==='pub'){
  const h=S.h||{};
  m.innerHTML=`<div class="card"><b>发布</b>
   <div class="hint">发布前自动体检：${(h.errors||[]).length?'<span class="err">有 '+(h.errors||[]).length+' 个 error，会被拦截</span>':'<span class="ok">0 error，可发布</span>'} · 提醒 ${(h.warnings||[]).length} 条 · 已停用题不会进入发布包</div>
   <div class="grid"><div><label>版本号（留空自动）</label><input id="ver" placeholder="如 2026112620 或留空"></div>
   <div><label>备注</label><input id="note" placeholder="这次发了什么"></div>
   <div><label>强制更新</label><select id="force"><option value="">否</option><option value="1">是</option></select></div></div>
   <div class="row" style="margin-top:14px"><button class="btn pri" onclick="doPublish()">校验并发布</button>
   <button class="btn" onclick="doAka()">调用上传命令</button>
   <a class="btn" href="/api/export_seed">导出 seed.json</a></div>
   <div class="hint" style="margin-top:10px">未配置 <code>--aka-cmd</code> 时只产出本地文件，回执会标「仅本地可用」。</div>
   <div id="pubout" class="hint" style="margin-top:12px"></div></div>
   <div class="card" id="manCard"></div>`;
  loadManifest();
 } else if(curTab==='rel'){
  m.innerHTML=(S.rel||[]).map(r=>`<div class="card"><div class="row">
   <b style="flex:1">v${r.version} ${r.is_current?'<span class="tag g">当前</span>':''}</b>
   <span class="hint">${esc(r.created_at)} · ${r.counts.questions} 题 / ${r.counts.knowledge} 考点</span></div>
   <div class="hint">${esc(r.note||'')}</div>
   <div class="hint">${(r.files||[]).map(f=>esc(f.file)).join(' · ')}</div></div>`).join('')||'<div class="card"><div class="hint">还没有发布记录。</div></card>';
 }
}
let KS={key:'updated_at',dir:-1}, KF={};
const KEN=k=>k.edition||'人教版';
function kFilter(){
 return (S.k||[]).filter(k=>{
  if(F.kedition && KEN(k)!==F.kedition) return false;
  if(F.ksub && k.subject!==F.ksub) return false;
  if(F.kkw && !((k.title||'')+(k.id||'')).includes(F.kkw)) return false;
  if(KF.edition && KEN(k)!==KF.edition) return false;
  if(KF.subject && k.subject!==KF.subject) return false;
  if(KF.term && !(k.term||'').includes(KF.term)) return false;
  if(KF.chapter && !(k.chapter||'').includes(KF.chapter)) return false;
  if(KF.sec && !(k.section_no||'').includes(KF.sec)) return false;
  if(KF.title && !(k.title||'').includes(KF.title)) return false;
  if(KF.id && !(k.id||'').includes(KF.id)) return false;
  if(KF.status && k.status!==KF.status) return false;
  if(KF.count && String(S.q.filter(q=>q.kid===k.id).length)!==KF.count) return false;
  return true;
 });
}
function kth(key,label){
 const on=KS.key===key?(KS.dir>0?' ▲':' ▼'):'';
 return `<th class="sort ${KS.key===key?'on':''}" onclick="ksort('${key}')">${label}${on}</th>`;
}
function ksort(k){ if(KS.key===k)KS.dir=-KS.dir; else {KS.key=k;KS.dir=1;} renderKTable(); }
function setKF(k,v){ KF[k]=v; renderKTable(); }
function kfIn(k,ph){return `<input value="${esc(KF[k]||'')}" placeholder="${ph}" onchange="setKF('${k}',this.value)" onkeyup="if(event.key==='Enter')setKF('${k}',this.value)">`;}
function kfSe(k,opts){return `<select onchange="setKF('${k}',this.value)">${opts.map(o=>`<option value="${o[0]}" ${KF[k]===o[0]?'selected':''}>${o[1]}</option>`).join('')}</select>`;}
function renderKTable(){
 const box=document.getElementById('ktable'); if(!box)return;
 const arr=kFilter();
 const key=KS.key; arr.sort((a,b)=>{
  let x=a[key], y=b[key];
  if(key==='edition'){x=KEN(a);y=KEN(b);}
  if(key==='count'){x=S.q.filter(q=>q.kid===a.id).length;y=S.q.filter(q=>q.kid===b.id).length;}
  if(typeof x==='number'&&typeof y==='number')return (x-y)*KS.dir;
  return String(x==null?'':x).localeCompare(String(y==null?'':y),'zh')*KS.dir;
 });
 box.innerHTML=`<table style="min-width:1100px"><thead><tr>
  ${kth('id','kid')}${kth('edition','版本')}${kth('subject','学科')}${kth('term','学期')}${kth('chapter','章')}${kth('section_no','节号')}${kth('title','标题')}${kth('count','题量')}${kth('status','状态')}${kth('updated_at','更新时间')}<th>操作</th></tr>
  <tr class="filters"><th>${kfIn('id','kid')}</th>
  <th>${kfSe('edition',[['','全部'],['人教版','人教版'],['北师大版','北师大版'],['沪教版','沪教版']])}</th>
  <th>${kfSe('subject',[['','全部'],['数学','数学'],['物理','物理'],['语文','语文'],['英语','英语'],['生物','生物'],['历史','历史'],['地理','地理'],['道德与法治','道德与法治']])}</th>
  <th>${kfIn('term','八上/八下')}</th><th>${kfIn('chapter','章名')}</th><th>${kfIn('sec','节号')}</th>
  <th>${kfIn('title','标题')}</th><th>${kfIn('count','题量')}</th>
  <th>${kfSe('status',[['','全部'],['published','已发布'],['draft','草稿']])}</th><th></th><th></th></tr></thead>
  <tbody>${arr.map(k=>`<tr><td class="hint">${esc(k.id)}</td>
   <td><span class="tag ${KEN(k)==='人教版'?'':'ed'}">${esc(KEN(k))}</span></td><td>${esc(k.subject)}</td><td class="hint">${esc(k.term)}</td>
   <td class="hint">${esc(k.chapter||'')}</td><td>${k.section_no?esc(k.section_no):'<span class="tag r">未归节</span>'}</td>
   <td onclick="kDetail('${k.id}')" style="cursor:pointer"><b>${esc(k.title)}</b></td>
   <td>${S.q.filter(q=>q.kid===k.id).length}</td>
   <td><span class="tag ${k.status==='draft'?'y':'g'}">${k.status==='draft'?'草稿':'已发布'}</span></td>
   <td class="hint nowrap" title="${esc(k.updated_at||'')}">${esc(shortT(k.updated_at))}</td>
   <td style="white-space:nowrap"><button class="btn sm" onclick="editK('${k.id}')">编辑</button>
    <button class="btn sm danger" onclick="del('knowledge','${k.id}')">删</button></td></tr>`).join('')}</tbody></table>`;
}
let QS={key:'updated_at',dir:-1}, QF={}, QSEL=new Set();
const EDN=q=>q.edition||'人教版';
const TL={'single':'单选','multi':'多选','judge':'判断'};
function qFilter(){
 let arr=(S.q||[]).filter(q=>{
  if(F.edition && EDN(q)!==F.edition) return false;
  if(F.subject && q.subject!==F.subject) return false;
  if(F.term && !(q.term||'').includes(F.term)) return false;
  if(F.status && q.status!==F.status) return false;
  if(F.enabled!=='' && F.enabled!==undefined && String(q.enabled?1:0)!==String(F.enabled)) return false;
  const k=QF;
  if(k.edition && EDN(q)!==k.edition) return false;
  if(k.subject && q.subject!==k.subject) return false;
  if(k.term && !(q.term||'').includes(k.term)) return false;
  if(k.chapter && !((q.chapter||'')+' '+(q.section_no||'')).includes(k.chapter)) return false;
  if(k.stem && !(q.stem||'').toLowerCase().includes(k.stem.toLowerCase())) return false;
  if(k.type && (q.type||'single')!==k.type) return false;
  if(k.answer && !((q.correctArr&&q.correctArr.length?q.correctArr:[q.correct]).map(i=>'ABCD'[i]).join('、')).includes(k.answer.toUpperCase())) return false;
  if(k.status && q.status!==k.status) return false;
  if(k.enabled!=='' && k.enabled!==undefined && String(q.enabled?1:0)!==String(k.enabled)) return false;
  if(k.batch && !(q.batch||'').includes(k.batch)) return false;
  if(k.created && !(q.created_at||'').includes(k.created)) return false;
  if(k.updated && !(q.updated_at||'').includes(k.updated)) return false;
  if(k.published && !(q.published_at||'').includes(k.published)) return false;
  return true;
 });
 const key=QS.key;
 arr.sort((a,b)=>{
  let x=a[key], y=b[key];
  if(key==='edition'){x=EDN(a);y=EDN(b);}
  if(key==='answer'){x=(a.correctArr&&a.correctArr.length?a.correctArr:[a.correct]).join('');y=(b.correctArr&&b.correctArr.length?b.correctArr:[b.correct]).join('');}
  if(key==='enabled'){x=a.enabled?1:0;y=b.enabled?1:0;}
  if(key==='type'){x=TL[a.type||'single'];y=TL[b.type||'single'];}
  if(typeof x==='number'&&typeof y==='number') return (x-y)*QS.dir;
  return String(x==null?'':x).localeCompare(String(y==null?'':y),'zh')*QS.dir;
 });
 return arr;
}
function th(key,label){
 const on=QS.key===key?(QS.dir>0?' ▲':' ▼'):'';
 return `<th class="sort ${QS.key===key?'on':''}" onclick="qsort('${key}')">${label}${on}</th>`;
}
function qsort(k){ if(QS.key===k)QS.dir=-QS.dir; else {QS.key=k;QS.dir=1;} renderQTable(); }
function shortT(s){s=s||'';return s.length>10?s.slice(5,16):s;}
function setQF(k,v){ QF[k]=v; renderQTable(); }
function clearQF(){F={term:'',subject:'',status:'',kw:'',edition:'',enabled:'',kedition:'',ksub:'',kkw:''};QF={};render();}
function qfInput(k,ph){return `<input value="${esc(QF[k]||'')}" placeholder="${ph}" onchange="setQF('${k}',this.value)" onkeyup="if(event.key==='Enter')setQF('${k}',this.value)">`;}
function qfSel(k,opts){return `<select onchange="setQF('${k}',this.value)">${opts.map(o=>`<option value="${o[0]}" ${QF[k]===o[0]?'selected':''}>${o[1]}</option>`).join('')}</select>`;}
function renderQTable(){
 const box=document.getElementById('qtable'); if(!box)return;
 const arr=qFilter();
 const cnt=document.getElementById('qcount'); if(cnt)cnt.textContent=arr.length+' / '+(S.q||[]).length+' 题 · 已选 '+QSEL.size;
 const vis=arr.map(q=>q.id);
 box.innerHTML=`<table><thead><tr>
  <th style="width:34px"><input class="chk" type="checkbox" ${vis.length&&vis.every(id=>QSEL.has(id))?'checked':''} onchange="qselAll(this.checked)"></th>
  ${th('edition','版本')}${th('subject','学科')}${th('chapter','章 / 节')}
  ${th('stem','题干')}${th('type','题型')}${th('answer','答案')}${th('enabled','启用')}${th('status','状态')}
  ${th('created_at','创建时间')}${th('updated_at','更新时间')}${th('published_at','发布时间')}
  <th style="width:178px">操作</th></tr>
  <tr class="filters"><th></th>
  <th>${qfSel('edition',[['','全部'],['人教版','人教版'],['北师大版','北师大版'],['沪教版','沪教版']])}</th>
  <th>${qfSel('subject',[['','全部'],['数学','数学'],['物理','物理'],['语文','语文'],['英语','英语'],['生物','生物'],['历史','历史'],['地理','地理'],['道德与法治','道德与法治']])}</th>
  <th>${qfInput('chapter','章名或节号')}</th>
  <th>${qfInput('stem','题干关键词')}</th>
  <th>${qfSel('type',[['','全部'],['single','单选'],['multi','多选'],['judge','判断']])}</th>
  <th>${qfInput('answer','如 A')}</th>
  <th>${qfSel('enabled',[['','全部'],['1','启用'],['0','停用']])}</th>
  <th>${qfSel('status',[['','全部'],['published','已发布'],['draft','草稿']])}</th>
  <th>${qfInput('created','如 11-27')}</th><th>${qfInput('updated','如 11-27')}</th><th>${qfInput('published','如 11-27')}</th>
  <th></th></tr></thead>
  <tbody>${arr.map(q=>{const ans=(q.correctArr&&q.correctArr.length?q.correctArr:[q.correct]).map(i=>'ABCD'[i]).join('、');
   return `<tr>
   <td><input class="chk" type="checkbox" ${QSEL.has(q.id)?'checked':''} onchange="toggleSel('${q.id}',this.checked)"></td>
   <td><span class="tag ${EDN(q)==='人教版'?'':'ed'}">${esc(EDN(q))}</span></td>
   <td>${esc(q.subject||'')}</td>
   <td class="hint">${esc(q.chapter||'')}<br>${esc(q.section_no||'')}</td>
   <td onclick="qDetail('${q.id}')" style="cursor:pointer;max-width:360px"><b>${esc((q.stem||'').slice(0,56))}</b><div class="hint">${esc(q.kid)}</div></td>
   <td>${TL[q.type||'single']}</td><td>${esc(ans)}</td>
   <td>${q.enabled? '<span class="tag g">启用</span>':'<span class="tag off">停用</span>'}</td>
   <td><span class="tag ${q.status==='draft'?'y':'g'}">${q.status==='draft'?'草稿':'已发布'}</span>${(q.kid||'').charAt(0)==='@'?'<span class="tag">章测试</span>':''}</td>
   <td class="hint nowrap" title="${esc(q.created_at||'')}">${esc(shortT(q.created_at))}</td><td class="hint nowrap" title="${esc(q.updated_at||'')}">${esc(shortT(q.updated_at))}</td><td class="hint nowrap" title="${esc(q.published_at||'')}">${esc(shortT(q.published_at))}</td>
   <td style="white-space:nowrap"><button class="btn sm" onclick="editQ('${q.id}')">编辑</button>
    <button class="btn sm ${q.enabled?'':'good'}" onclick="qOneEnable('${q.id}',${q.enabled?0:1})">${q.enabled?'停用':'启用'}</button>
    <button class="btn sm danger" onclick="del('questions','${q.id}')">删</button></td></tr>`}).join('')}</tbody></table>`;
}
function qselAll(on){ const arr=qFilter(); arr.forEach(q=>{ if(on)QSEL.add(q.id); else QSEL.delete(q.id); }); renderQTable(); }
function toggleSel(id,on){ if(on)QSEL.add(id); else QSEL.delete(id); renderQTable(); }
async function qBatch(en){
 const ids=[...QSEL];
 if(!ids.length){alert('先勾选题目');return}
 const r=await api('/api/qenable',{method:'POST',body:JSON.stringify({ids,enabled:en})});
 if(!r||r.error){alert((r&&r.error)||'操作失败');return}
 S.q=await api('/api/questions'); QSEL.clear(); render();
}
async function qOneEnable(id,en){ await api('/api/qenable',{method:'POST',body:JSON.stringify({ids:[id],enabled:en})}); S.q=await api('/api/questions'); render(); }
async function qBatchDel(){
 const ids=[...QSEL]; if(!ids.length){alert('先勾选题目');return}
 if(!confirm('删除选中的 '+ids.length+' 道题？不可恢复'))return;
 for(const id of ids){await api('/api/questions?id='+encodeURIComponent(id),{method:'DELETE'})}
 S.q=await api('/api/questions'); QSEL.clear(); render();
}
async function refreshQ(){ S.q=await api('/api/questions'); renderQTable(); }
async function loadManifest(){
 const man=await api('/api/manifest');const c=document.getElementById('manCard');if(!c)return;
 if(!man||man.error||typeof man==='string'){c.innerHTML='<b>尚未发布</b>';return}
 const rows=man.files.map(f=>`<tr><td>${esc(f.subject)}</td><td class="hint">${esc(f.file)}<br>${String(f.sha256).slice(0,12)}…</td>
  <td>${f.questions} 题</td><td>${f.url?`<a href="${esc(f.url)}" target="_blank">已配置</a>`:`<input placeholder="粘贴公网 URL" onchange="setUrl('${f.file}',this.value)">`}</td></tr>`).join('')
  +`<tr><td>背诵</td><td class="hint">${esc(man.study.file)}</td><td>—</td><td>${man.study.url?`<a href="${esc(man.study.url)}" target="_blank">已配置</a>`:`<input placeholder="公网 URL" onchange="setUrl('${man.study.file}',this.value)">`}</td></tr>`
  +(man.whole?`<tr><td>整包</td><td class="hint">${esc(man.whole.file)}<br>${man.whole.knowledge} 考点 / ${man.whole.questions} 题</td><td>可直接替换 assets/seed.json</td>
   <td>${man.whole.url?`<a href="${esc(man.whole.url)}" target="_blank">已配置</a>`:`<input placeholder="公网 URL" onchange="setUrl('${man.whole.file}',this.value)">`}</td></tr>`:'');
 c.innerHTML=`<b>当前 manifest · v${man.version}</b><div class="hint">App 比对版本后只下载变化的学科包。</div>
 <table><tr><th>学科</th><th>文件</th><th>题量</th><th>直链</th></tr>${rows}</table>`;
}
async function setUrl(file,url){await api('/api/seturl',{method:'POST',body:JSON.stringify({file,url})});loadManifest()}
async function doPublish(){
 const verRaw=(document.getElementById('ver').value||'').trim();
 const r=await api('/api/publish',{method:'POST',body:JSON.stringify({note:document.getElementById('note').value,version:verRaw?parseInt(verRaw,10):null,force:!!document.getElementById('force').value})});
 const o=document.getElementById('pubout'); if(!r)return;
 if(!r.ok){o.innerHTML='<b class="err">发布被拦截</b><br>'+r.problems.map(x=>'• '+esc(x)).join('<br>');return}
 o.innerHTML=`<b class="ok">已发布 v${r.version}</b>：${r.knowledge} 考点 / ${r.questions} 题，提醒 ${r.warnings.length} 条<br>`+
 (r.files.map(f=>`${esc(f.subject)} → ${esc(f.file)}（${f.questions} 题）`).join('<br>'))+
 `<br><b>整包</b> ${esc(r.whole.file)}（${r.whole.knowledge}/${r.whole.questions}）`+
 `<br><b>上传</b> ${r.upload_configured?'已执行':'未配置上传命令'}<br>`+
 (r.upload||[]).map(u=>`${u.ok?'✅':'⚠️'} ${esc(u.file)} ${u.url?`<a href="${esc(u.url)}" target="_blank">链接</a>`:esc(u.error||'')}`).join('<br>');
 loadAll();loadManifest();
}
async function doAka(){const r=await api('/api/aka',{method:'POST',body:'{}'});const o=document.getElementById('pubout');
 if(!r)return; o.innerHTML=r.ok?('上传已执行：<br>'+r.upload.map(u=>`${u.ok?'✅':'⚠️'} ${esc(u.file)} ${u.url?`<a href="${esc(u.url)}" target="_blank">链接</a>`:esc(u.error||'')}`).join('<br>')):('<span class="err">'+esc(r.error||'失败')+'</span>');loadManifest()}
async function syncSeed(){
 if(!confirm('会用 App 内置 seed 重建后台库（清空后台自建内容），确认？'))return;
 const r=await api('/api/sync_seed',{method:'POST',body:'{}'});
 if(!r){return}
 alert(r.error||('已对齐：'+r.counts.knowledge+' 考点 / '+r.counts.questions+' 题（seed v'+r.seed_version+'）'));
 loadAll();
}
async function doPreview(inp){
 const f=inp.files[0]; if(!f)return;
 const buf=await f.arrayBuffer(); let bin=''; const u8=new Uint8Array(buf);
 for(let i=0;i<u8.length;i++)bin+=String.fromCharCode(u8[i]);
 const b64=btoa(bin);
 const r=await api('/api/import_preview',{method:'POST',body:JSON.stringify({b64,name:f.name})});
 const c=document.getElementById('previewCard'); if(!r){return}
 if(r.error){c.innerHTML='<div class="card"><b class="err">'+esc(r.error)+'</b></div>';return}
 PRE=r;
 const cols=Object.keys(r.mapped||{}).map(k=>k+'→'+r.mapped[k]).join(' ');
 c.innerHTML=`<div class="card"><div class="row"><b style="flex:1">预览：${r.rows.length} 行</b>
  <span class="tag g">通过 ${r.ok_count}</span><span class="tag r">问题 ${r.bad_count}</span>
  <button class="btn pri" onclick="doCommit()">只导入通过的行</button></div>
  <div class="hint">列映射：${esc(cols)}</div>
  <table><tr><th>行</th><th>kid</th><th>节</th><th>题干</th><th>答案</th><th>状态</th></tr>
  ${r.rows.map(x=>`<tr><td>${x.row}</td><td class="hint">${esc(x.kid)}</td><td class="hint">${esc(x.section_no)}</td>
   <td>${esc((x.stem||'').slice(0,60))}</td><td>${x.correct==null?'—':'ABCD'[x.correct]}</td>
   <td>${x.ok?'<span class="tag g">OK</span>':'<span class="tag r">'+esc(x.issues.join('；'))+'</span>'}</td></tr>`).join('')}</table></div>`;
}
async function doCommit(){
 if(!PRE)return;
 const r=await api('/api/import_commit',{method:'POST',body:JSON.stringify({payload:PRE})});
 if(!r){return}
 alert('已写入 '+r.questions+' 题（新建考点 '+r.knowledge_created+'），批次 '+r.batch+'\n跳转到审核页。');
 PRE=null; document.getElementById('previewCard').innerHTML='';
 await loadAll(); tab('review');
}
async function doImport(){
 const raw=(document.getElementById('impjson').value||'').trim(); if(!raw){alert('先粘贴内容');return}
 let body; try{const v=JSON.parse(raw); body=Array.isArray(v)?{questions:v}:(v.questions?v:{questions:[v]})}catch(e){alert('JSON 解析失败：'+e.message);return}
 const r=await api('/api/draft',{method:'POST',body:JSON.stringify(body)}); const o=document.getElementById('impout'); if(!r)return;
 if(r.error){o.innerHTML='<b class="err">'+esc(r.error)+'</b>';return}
 o.innerHTML='<b class="ok">已导入 '+r.added+' 题</b><br>直接发布：'+(r.auto_publishable.length||'无')+
  '<br>进审核：'+(r.need_review.length||'无')+
  (r.rejected.length?'<br><b class="err">拒收 '+r.rejected.length+'</b><br>'+r.rejected.map(x=>esc(x.reason)+' — '+esc(x.stem)).join('<br>'):'');
 loadAll();
}
async function showToken(){const r=await api('/api/token');if(!r)return;
 document.getElementById('curlhint').innerHTML='<code>curl -X POST http://localhost:端口/api/draft -H "X-Api-Token: '+r.token+'" -H "Content-Type: application/json" -d @questions.json</code>';}
function fillTpl(){document.getElementById('impjson').value=JSON.stringify({questions:[{kid:"m1",stem:"（示例）下列条件中不能判定三角形全等的是（　）",options:["三边对应相等","两边及夹角对应相等","两边及其中一边的对角对应相等","两角及夹边对应相等"],correct:2,analysis:"C 为边边角（SSA），不能唯一确定三角形，故选 C。",extend:"若已知两角一边，用 AAS 或 ASA。",level:"中等",source:"ai",license:"unknown",confidence:0.8}]},null,1)}
async function readFile(inp){const f=inp.files[0];if(!f)return;document.getElementById('impjson').value=await f.text()}

async function oneAct(id,action){await api('/api/review',{method:'POST',body:JSON.stringify({ids:[id],action,table:'question'})});loadAll()}
async function batchAct(batch,action){
 if(action==='reject'&&!confirm('整批删除 '+batch+'，不可恢复，确认？'))return;
 const ids=S.q.filter(q=>q.status==='draft'&&((q.batch||'(无批次)')===batch)).map(q=>q.id);
 await api('/api/review',{method:'POST',body:JSON.stringify({ids,action,table:'question'})});loadAll();
}
async function batchActK(action){
 if(action==='reject'&&!confirm('删除全部考点草稿，不可恢复，确认？'))return;
 const ids=S.k.filter(k=>k.status==='draft').map(k=>k.id);
 await api('/api/review',{method:'POST',body:JSON.stringify({ids,action,table:'knowledge'})});loadAll();
}
async function del(t,id){if(!confirm('确认删除 '+id+'？'))return;await api('/api/'+t+'?id='+encodeURIComponent(id),{method:'DELETE'});loadAll()}
function closeModal(){document.getElementById('mask').classList.remove('on')}
function openModal(html){document.getElementById('modal').innerHTML=html;document.getElementById('mask').classList.add('on')}
function qDetail(id){
 const q=S.q.find(x=>x.id===id);if(!q)return; const k=S.k.find(x=>x.id===q.kid);
 const carr=(q.correctArr&&q.correctArr.length)?q.correctArr:[q.correct];
 openModal(`<div class="row"><span class="tag ${EDN(q)==='人教版'?'':'ed'}">${esc(EDN(q))}</span><span class="tag">${esc(q.subject)}</span><span class="tag">${({single:'单选题',multi:'多选题',judge:'判断题'})[q.type||'single']}</span><span class="tag">${esc(q.level)}</span>
  <span class="tag ${q.status==='draft'?'y':'g'}">${q.status==='draft'?'草稿':'已发布'}</span>
  <span class="tag ${q.enabled?'g':'off'}">${q.enabled?'启用':'停用'}</span>
  <span class="tag">${esc(q.source||'')}</span><span class="tag">${esc(q.batch||'')}</span></div>
 <div class="hint">创建 ${esc(q.created_at||'—')} · 更新 ${esc(q.updated_at||'—')} · 发布 ${esc(q.published_at||'—')}</div>
 <div style="font-size:18px;font-weight:600;line-height:1.7;margin:10px 0">${esc(q.stem)}</div>
 ${q.image?`<img src="${esc(q.image)}" style="max-width:100%;border-radius:10px;border:1px solid #edeff3;margin:6px 0">`:''}
 ${(q.options||[]).map((o,i)=>`<div style="padding:9px 12px;margin-bottom:8px;border-radius:9px;${carr.includes(i)?'background:#e9fbf2;border:1px solid #15b26b':'border:1px solid #edeff3'}">
   ${carr.includes(i)?'✅ ':''}${esc(o)}</div>`).join('')}
 <label>分步解析</label><div class="hint" style="white-space:pre-wrap;background:#f7f8fb;padding:12px;border-radius:9px">${esc(q.analysis)}</div>
 ${q.extend?`<label>举一反三</label><div class="hint" style="white-space:pre-wrap;background:#fffaf0;padding:12px;border-radius:9px">${esc(q.extend)}</div>`:''}
 ${k?`<label>所属考点</label><div><a href="javascript:void(0)" onclick="closeModal();kDetail('${k.id}')" style="color:#2f6bff">${esc(k.subject)} · ${esc(k.section_no||'')} ${esc(k.title)}</a>
  <span class="hint">（该考点 ${S.q.filter(x=>x.kid===k.id).length} 题）</span></div>`:'<div class="hint err">⚠️ 该考点不存在</div>'}
 <div style="margin-top:16px" class="grid">
  <button class="btn pri" onclick="closeModal();editQ('${q.id}')">编辑</button>
  ${q.status==='draft'?`<button class="btn" onclick="closeModal();oneAct('${q.id}','approve')">通过发布</button>`:''}
  <button class="btn ${q.enabled?'':'good'}" onclick="closeModal();qOneEnable('${q.id}',${q.enabled?0:1})">${q.enabled?'停用这题':'启用这题'}</button>
  <button class="btn danger" onclick="closeModal();del('questions','${q.id}')">删除</button></div>`);
}
function kDetail(id){
 const k=S.k.find(x=>x.id===id);if(!k)return;const qs=S.q.filter(x=>x.kid===k.id);
 openModal(`<div><span class="tag">${esc(k.subject)}</span><span class="tag">${esc(k.term)}</span>
  <span class="tag">${esc(k.section_no||'未归节')}</span><span class="tag">${esc(k.chapter||'')}</span></div>
 <div style="font-size:19px;font-weight:600;margin:10px 0 6px">${esc(k.title)}</div>
 <div class="hint">${esc(k.intro)}</div>
 <label>考点清单</label><div class="hint" style="white-space:pre-wrap;background:#f7f8fb;padding:12px;border-radius:9px">${esc(k.points)}</div>
 <label>详细讲解</label><div class="hint" style="white-space:pre-wrap;background:#f7f8fb;padding:12px;border-radius:9px">${esc(k.teach)}</div>
 <label>典型例题</label><div style="font-weight:600">${esc(k.example)}</div>
 <div class="hint" style="white-space:pre-wrap;background:#e9fbf2;padding:12px;border-radius:9px">${esc(k.ex_solve||'')}</div>
 <label>举一反三</label><div class="hint" style="white-space:pre-wrap;background:#fffaf0;padding:12px;border-radius:9px">${esc(k.extend)}</div>
 <label>易错点</label><div class="hint" style="white-space:pre-wrap;background:#ffefed;padding:12px;border-radius:9px">${esc(k.mistakes)}</div>
 <div style="margin-top:16px" class="grid">
  <button class="btn pri" onclick="closeModal();F.subject=k.subject;F.status='';F.kw='';tab('q');refreshQ()">看这 ${qs.length} 道题</button>
  <button class="btn" onclick="closeModal();editK('${k.id}')">编辑考点</button></div>`);
}
function showKid(kid){const list=S.q.filter(q=>q.kid===kid);
 openModal(`<b>${esc(kid)} · ${list.length} 道</b>`+list.map(q=>`<div style="padding:10px 0;border-bottom:1px solid #f4f5f8;cursor:pointer" onclick="qDetail('${q.id}')">
  <b>${esc((q.stem||'').slice(0,52))}</b> <span class="tag ${q.status==='draft'?'y':'g'}">${q.status==='draft'?'草稿':'已发布'}</span></div>`).join(''));}
function sDetail(t,i){const row=(S.st||[]).filter(x=>x.type===t)[i];if(!row)return;
 openModal(`<b>${esc(row.payload[0])}</b><div class="hint" style="margin-top:10px;white-space:pre-wrap">${esc(row.payload.slice(1).join('\n'))}</div>
 <div style="margin-top:14px"><button class="btn" onclick="closeModal()">关闭</button></div>`);}
function secOptions(subject,term,cur){
 const cat=(S.sections&&S.sections.catalog)||{};
 const rows=cat[subject+'|'+term]||[];
 return rows.map(r=>`<option value="${esc(r[1])}" ${cur===r[1]?'selected':''}>${esc(r[1])} ${esc(r[2])}</option>`).join('');
}
async function dedupScan(){
 const r=await api('/api/dedup'); if(!r){return}
 if(!r.dup_groups){openModal('<b>查重结果</b><div class="hint" style="margin-top:10px">没有发现完全重复的题干（已忽略空格与标点）。</div><div style="margin-top:12px"><button class="btn" onclick="closeModal()">关闭</button></div>');return}
 openModal(`<b>查重结果：${r.dup_groups} 组 / 共 ${r.dup_questions} 道</b><div class="hint" style="margin-top:8px">题干归一化（去空格标点）后完全相同才算重复；近似重复请看体检页。</div>`+
  r.groups.map(g=>`<div style="padding:10px 0;border-bottom:1px solid #f0f1f4"><b>${esc((g.stem||'').slice(0,52))}</b><div class="hint">${g.items.map(x=>esc(x.id)+' ('+esc(x.kid)+')').join(' · ')}</div></div>`).join('')+
  `<div style="margin-top:12px"><button class="btn" onclick="closeModal()">关闭</button></div>`);
}
function editQ(id){
 const q=id?S.q.find(x=>x.id===id):{id:'',kid:(S.k[0]||{}).id||'',subject:'数学',level:'中等',stem:'',options:['',''],correct:0,analysis:'',extend:'',status:'published'};
 const extra=(q.kid&&q.kid[0]==='@')?`<option value="${esc(q.kid)}" selected>${esc(q.kid)} · 章节测试</option>`:'';
 const boot='<option value="">（空）</option>'+extra+S.k.map(k=>`<option value="${esc(k.id)}" ${q.kid===k.id?'selected':''}>${esc(k.id)} · ${esc(k.section_no||'')} ${esc(k.title)}</option>`).join('');
 openModal(`<b>${id?'编辑题目':'新增题目'}</b>
 <div class="grid"><div><label>ID（留空自动）</label><input id="qid" value="${esc(q.id)}"></div>
 <div><label>所属考点 kid</label><select id="qkid">${boot}</select></div>
 <div><label>难度</label><select id="qlv">${['简单','中等','较难'].map(l=>`<option ${q.level===l?'selected':''}>${l}</option>`).join('')}</select></div></div>
 <label>题干</label><textarea id="qstem">${esc(q.stem)}</textarea>
 <div class="grid"><div><label>题型</label><select id="qt">${[['single','单选题'],['multi','多选题'],['judge','判断题']].map(t=>`<option value="${t[0]}" ${(q.type||'single')===t[0]?'selected':''}>${t[1]}</option>`).join('')}</select></div>
 <div><label>配图地址（http(s):// 或 fig/xxx.png，可空）</label><input id="qimg" value="${esc(q.image||'')}" placeholder="https://... 或 fig/cm12-f1.png"></div></div>
 <label>选项（每行一个，不要写 A. 前缀；判断题请填两行：正确 / 错误）</label><textarea id="qopts">${esc((q.options||[]).join('\n'))}</textarea>
 <div class="grid"><div><label>正确答案（单选填 A；多选填 A、B、D；判断填 A 或 B）</label><input id="qc" value="${((q.correctArr&&q.correctArr.length)?q.correctArr:[(q.correct||0)]).map(i=>'ABCD'[i]).join('、')}"></div>
 <div><label>批次</label><input id="qb" value="${esc(q.batch||'')}" placeholder="留空=手工"></div></div>
 <label>解析（至少 10 字，含「故选 X」时须与答案一致）</label><textarea id="qan">${esc(q.analysis)}</textarea>
 <label>举一反三</label><textarea id="qex">${esc(q.extend||'')}</textarea>
 <div style="margin-top:14px" class="grid"><button class="btn pri" onclick="saveQ('${id||''}')">保存并发布</button>
 <button class="btn" onclick="saveQ('${id||''}',1)">存为草稿</button><button class="btn danger" onclick="closeModal()">取消</button></div>`);
}
async function saveQ(id,draft,force){
 const options=(document.getElementById('qopts').value||'').split('\n').map(s=>s.trim()).filter(Boolean);
 const qtype=document.getElementById('qt').value;
 const ansTxt=(document.getElementById('qc').value||'').toUpperCase().replace(/[^A-D]/g,'');
 let ca=[]; for(const ch of ansTxt){const i='ABCD'.indexOf(ch); if(i>=0&&!ca.includes(i))ca.push(i);}
 const correctArr=qtype==='single'?[]:ca;
 const correct=(qtype==='single'?ca[0]:ca[0]);
 if(correct===undefined){alert('请填写正确答案，如 A 或 A、B、D');return;}
 if(qtype==='multi'&&ca.length<2){alert('多选题至少 2 个正确项');return;}
 const r=await api('/api/questions',{method:'POST',body:JSON.stringify({id:document.getElementById('qid').value||id,
  kid:document.getElementById('qkid').value,stem:document.getElementById('qstem').value,options,
  type:qtype,correct:correct,correctArr:correctArr,image:document.getElementById('qimg').value,
  level:document.getElementById('qlv').value,
  analysis:document.getElementById('qan').value,extend:document.getElementById('qex').value,
  batch:document.getElementById('qb').value,draft:!!draft,source:'self',license:'ok',allow_dup:!!force,subject:(S.q.find(x=>x.id===(document.getElementById('qid').value||id))||{}).subject||''})});
 if(r&&r.ok){closeModal();loadAll()}else if(r&&r.dup_id){if(confirm((r.error||'题干重复')+'\n\n仍要保存吗？')) saveQ(id,draft,1)}else alert((r&&r.error)||'保存失败');
}
function editK(id){
 const k=id?S.k.find(x=>x.id===id):{id:'',subject:'数学',term:'八年级上册',title:'',level:'中等',tags:'',intro:'',points:'',teach:'',example:'',ex_solve:'',extend:'',mistakes:'',mastery:60,section_no:'',chapter:''};
 openModal(`<b>${id?'编辑考点':'新增考点'}</b>
 <div class="grid"><div><label>ID</label><input id="kid" value="${esc(k.id)}" placeholder="如 m16"></div>
 <div><label>学科</label><select id="ksub" onchange="fillSec()">${['数学','物理','语文','英语','生物','历史','地理','道德与法治'].map(x=>`<option ${k.subject===x?'selected':''}>${x}</option>`).join('')}</select></div>
 <div><label>学期</label><select id="kter" onchange="fillSec()">${['八年级上册','八年级下册'].map(x=>`<option ${k.term===x?'selected':''}>${x}</option>`).join('')}</select></div></div>
 <div class="grid"><div><label>节号</label><select id="ksec" onchange="syncChap()">${'<option value="">（空）</option>'}</select></div>
 <div><label>章名（自动回填）</label><input id="kchap" value="${esc(k.chapter||'')}"></div></div>
 <label>标题</label><input id="kti" value="${esc(k.title)}">
 <label>标签（顿号分隔）</label><input id="ktag" value="${esc(k.tags)}">
 <label>一句话定位</label><textarea id="kin">${esc(k.intro)}</textarea>
 <label>考点清单</label><textarea id="kpt">${esc(k.points)}</textarea>
 <label>详细讲解（建议 ≥40 字）</label><textarea id="kte">${esc(k.teach)}</textarea>
 <label>例题</label><textarea id="kex">${esc(k.example)}</textarea>
 <label>例题解析</label><textarea id="kes">${esc(k.ex_solve)}</textarea>
 <label>举一反三</label><textarea id="kec">${esc(k.extend)}</textarea>
 <label>易错点</label><textarea id="kmi">${esc(k.mistakes)}</textarea>
 <label>教材版本（空=人教版）</label><select id="ked"><option value="" ${!k.edition?'selected':''}>人教版（默认）</option><option value="北师大版" ${k.edition==='北师大版'?'selected':''}>北师大版</option><option value="沪教版" ${k.edition==='沪教版'?'selected':''}>沪教版</option></select>
 <label>掌握度 0-100</label><input id="kma" type="number" value="${esc(k.mastery||60)}">
 <div style="margin-top:14px" class="grid"><button class="btn pri" onclick="saveK('${id||''}')">保存并发布</button>
 <button class="btn danger" onclick="closeModal()">取消</button></div>`);
 window.__K=k; fillSec();
}
function fillSec(){
 const sub=document.getElementById('ksub').value, term=document.getElementById('kter').value;
 const cur=(window.__K&&window.__K.section_no)||'';
 document.getElementById('ksec').innerHTML='<option value="">（空）</option>'+secOptions(sub,term,cur);
 syncChap();
}
function syncChap(){
 const sub=document.getElementById('ksub').value, term=document.getElementById('kter').value, sec=document.getElementById('ksec').value;
 const cat=(S.sections&&S.sections.catalog)||{}; const rows=cat[sub+'|'+term]||[];
 const hit=rows.find(r=>r[1]===sec);
 document.getElementById('kchap').value=hit?hit[0]:'';
}
async function saveK(id){
 const r=await api('/api/knowledge',{method:'POST',body:JSON.stringify({id:document.getElementById('kid').value||id,
  subject:document.getElementById('ksub').value,term:document.getElementById('kter').value,title:document.getElementById('kti').value,
  level:'中等',tags:document.getElementById('ktag').value,intro:document.getElementById('kin').value,
  points:document.getElementById('kpt').value,teach:document.getElementById('kte').value,example:document.getElementById('kex').value,
  ex_solve:document.getElementById('kes').value,extend:document.getElementById('kec').value,mistakes:document.getElementById('kmi').value,
  mastery:parseInt(document.getElementById('kma').value,10)||60,
  section_no:document.getElementById('ksec').value,chapter:document.getElementById('kchap').value,
  edition:document.getElementById('ked').value})});
 if(r&&r.ok){closeModal();loadAll()}else alert((r&&r.error)||'保存失败');
}
function editStudy(id){
 const row=id?(S.st||[]).find(x=>x.id===id):{id:'',type:'list',payload:[""]};
 openModal(`<b>${id?'编辑背诵材料':'新增背诵材料'}</b>
 <div class="grid"><div><label>ID（留空自动）</label><input id="sid" value="${esc(row.id)}"></div>
 <div><label>类型（同一类型保存会整体覆盖）</label><select id="stype">${['list','text','formula','poem'].map(t=>`<option ${row.type===t?'selected':''}>${t}</option>`).join('')}</select></div></div>
 <label>该类型第 ${(id?(S.st||[]).filter(x=>x.type===row.type).findIndex(x=>x.id===id):(S.st||[]).filter(x=>x.type===row.type).length)+1} 条内容（JSON 数组）</label>
 <textarea id="spay" style="min-height:160px">${esc(JSON.stringify(row.payload,null,1))}</textarea>
 <div class="hint">保存会写入该类型的整组条目；如需多条目，先导出后统一编辑，或改用 JSON 直接 POST /api/study。</div>
 <div style="margin-top:14px"><button class="btn pri" onclick="saveStudy('${id||''}')">保存</button>
 <button class="btn danger" onclick="closeModal()">取消</button></div>`);
}
async function saveStudy(id){
 let payload;
 try{payload=JSON.parse(document.getElementById('spay').value)}catch(e){alert('JSON 解析失败：'+e.message);return}
 const type=document.getElementById('stype').value;
 const all=(S.st||[]).filter(x=>x.type===type).map(x=>x.payload);
 const idx=id?(S.st||[]).filter(x=>x.type===type).findIndex(x=>x.id===id):-1;
 if(idx>=0)all[idx]=payload; else all.push(payload);
 const r=await api('/api/study',{method:'POST',body:JSON.stringify({type,payload:all})});
 if(r&&r.ok){closeModal();loadAll()}else alert((r&&r.error)||'保存失败');
}
loadAll();
</script></html>
"""


class H(BaseHTTPRequestHandler):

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

    def download(self, data, name, ctype="application/octet-stream"):
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Disposition", "attachment; filename=%s" % name)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        u = urlparse(self.path)
        q = parse_qs(u.query)
        p = u.path
        if p.startswith("/bank/"):
            return self.static_bank(p)
        if p == "/":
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
                "seed_version": kv_get(c, "seed_version", ""),
                "seed_counts": kv_get(c, "seed_counts", "{}"),
                "upload_configured": bool(CONFIG.get("aka_cmd")),
            }
            c.close(); return self.send(200, st)
        if p == "/api/dedup":
            return self.send(200, dedup_report())
        if p == "/api/knowledge":
            c = conn(); r = rows(c, "SELECT * FROM knowledge ORDER BY subject, term, section_no, id"); c.close()
            return self.send(200, r)
        if p == "/api/questions":
            c = conn()
            subj = q.get("subject", [""])[0]
            st = q.get("status", [""])[0]
            kw = q.get("q", [""])[0]
            batch = q.get("batch", [""])[0]
            sql, args, cond = "SELECT * FROM question", [], []
            if subj: cond.append("subject=?"); args.append(subj)
            if st: cond.append("status=?"); args.append(st)
            if kw: cond.append("stem LIKE ?"); args.append("%" + kw + "%")
            if batch: cond.append("batch=?"); args.append(batch)
            if cond: sql += " WHERE " + " AND ".join(cond)
            sql += " ORDER BY batch DESC, kid, id"
            r = [public_q(x) for x in rows(c, sql, tuple(args))]
            kmap = {x["id"]: x for x in rows(c, "SELECT id, subject, term, title, section_no, chapter, edition FROM knowledge")}
            for q in r:
                q["edition"] = edition_of(q.get("kid", ""), kmap)
                k = kmap.get(q.get("kid", ""))
                if k:
                    q["chapter"] = k.get("chapter") or ""
                    q["section_no"] = k.get("section_no") or ""
                    q["term"] = k.get("term") or ""
            c.close(); return self.send(200, r)
        if p == "/api/videos":
            c = conn(); r = rows(c, "SELECT * FROM video ORDER BY kid, likes DESC"); c.close()
            return self.send(200, r)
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
        if p == "/api/sections":
            return self.send(200, {"kidmap": KIDMAP, "catalog": CATALOG})
        if p == "/api/health":
            return self.send(200, health())
        if p == "/api/template.csv":
            return self.download(template_csv().encode("utf-8-sig"), "xiaoben-import-template.csv",
                                 "text/csv; charset=utf-8")
        if p == "/api/template.xlsx":
            return self.download(template_xlsx(), "xiaoben-import-template.xlsx",
                                 "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        if p == "/api/export_seed":
            c = conn()
            kn = rows(c, "SELECT * FROM knowledge WHERE status='published' ORDER BY subject, term, section_no, id")
            qs = [public_q(x) for x in rows(c, "SELECT * FROM question WHERE status='published' AND enabled=1 ORDER BY kid, id")]
            st = rows(c, "SELECT * FROM study ORDER BY type, sort")
            cur = c.execute("SELECT MAX(version) FROM release").fetchone()[0] or 0
            try:
                seed_int = int(re.sub(r"[^0-9]", "", kv_get(c, "seed_version", "0")) or 0)
            except Exception:
                seed_int = 0
            ver = max(int(datetime.now().strftime("%Y%m%d")) * 100 + 1, cur, seed_int) + 1
            c.close()
            study = {}
            for r in st: study.setdefault(r["type"], []).append(json.loads(r["payload"]))
            payload = {"version": ver, "generated_at": now(),
                       "knowledge": [{"id": x["id"], "subject": x["subject"], "term": x["term"], "title": x["title"],
                                      "level": x["level"], "tags": x["tags"], "intro": x["intro"],
                                      "points": x["points"], "teach": x["teach"], "example": x["example"],
                                      "exSolve": x["ex_solve"], "extend": x["extend"], "mistakes": x["mistakes"],
                                      "mastery": x["mastery"]} for x in kn],
                       "questions": [seed_q(x) for x in qs],
                       "study": study}
            return self.download(json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8"),
                                 "seed-%s.json" % ver, "application/json; charset=utf-8")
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
        if p == "/api/qenable":
            return self.qenable(d)
        if p == "/api/review":
            return self.review(d)
        if p == "/api/seturl":
            return self.set_url(d)
        if p == "/api/aka":
            aka_cmd = CONFIG.get("aka_cmd") or os.environ.get("AKA_CMD", "")
            if not aka_cmd:
                return self.send(200, {"ok": False, "upload": [],
                                       "error": "未配置上传命令（--aka-cmd / AKA_CMD），当前只能本地/局域网使用"})
            return self.send(200, {"ok": True, "upload": upload(aka_cmd)})
        if p == "/api/videos":
            items = d.get("videos") if isinstance(d.get("videos"), list) else [d]
            c = conn(); n = 0
            for v in items:
                if not v.get("url"):
                    continue
                c.execute("INSERT OR REPLACE INTO video(kid,url,title,author,likes,status,updated_at) VALUES(?,?,?,?,?,?,?)",
                          (v.get("kid", ""), v["url"], v.get("title", ""), v.get("author", "抖音"),
                           int(v.get("like", 0) or 0), "published", now()))
                n += 1
            c.commit(); c.close()
            return self.send(200, {"ok": True, "count": n})
        if p == "/api/sync_seed":
            return self.sync_seed(d)
        if p == "/api/dedup":
            return self.send(200, dedup_report())
        if p == "/api/import_preview":
            try:
                if d.get("b64"):
                    data = base64.b64decode(d["b64"])
                    res = preview_import(data, d.get("name", "upload.csv"))
                else:
                    data = (d.get("text") or "").encode("utf-8")
                    res = preview_import(data, d.get("name", "upload.csv"))
                return self.send(200, res)
            except Exception as e:
                return self.send(400, {"error": "解析失败：%s" % e})
        if p == "/api/import_commit":
            return self.send(200, commit_rows(d.get("payload") or d, d.get("batch")))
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
        meta = KIDMAP.get(d["id"], {})
        c.execute("""INSERT OR REPLACE INTO knowledge
          (id,subject,term,title,level,tags,intro,points,teach,example,ex_solve,extend,mistakes,mastery,status,updated_at,section_no,chapter,edition)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (d["id"], d.get("subject", ""), d.get("term", ""), d.get("title", ""), d.get("level", "中等"),
                   d.get("tags", ""), d.get("intro", ""), d.get("points", ""), d.get("teach", ""),
                   d.get("example", ""), d.get("ex_solve", ""), d.get("extend", ""), d.get("mistakes", ""),
                   int(d.get("mastery", 60)), status, now(),
                   d.get("section_no") or meta.get("sec", ""),
                   d.get("chapter") or meta.get("chapter", ""), d.get("edition", "")))
        c.commit(); c.close()
        return self.send(200, {"ok": True, "status": status})

    def save_question(self, d):
        if not d.get("stem"): return self.send(400, {"error": "缺少题干"})
        kid = d.get("kid", "")
        opts = d.get("options") or []
        qtype = (d.get("type") or "single").strip()
        ca = d.get("correctArr")
        if not isinstance(ca, list):
            ca = []
        ca = [int(x) for x in ca if isinstance(x, (int, float)) and 0 <= int(x) < len(opts)]
        if qtype == "multi":
            if len(ca) < 2 or int(d.get("correct", ca[0] if ca else 0)) not in ca:
                ca = ca if len(ca) >= 2 else []
        correct_i = ca[0] if (qtype in ("multi", "judge") and ca) else int(d.get("correct", 0))
        status = "draft" if d.get("draft") else "published"
        qid = d.get("id") or "%s-q%03d" % (kid, int(time.time()) % 1000)
        c = conn()
        if not d.get("allow_dup"):
            nk = norm_stem(d["stem"])
            hit = dup_index(c, qid).get(nk)
            if nk and hit:
                c.close()
                return self.send(409, {"ok": False, "dup_id": hit,
                                       "error": "题干与已有题目 %s 重复（忽略空格标点后一致）；确需保留请点「强制保存」" % hit})

        subj = d.get("subject") or ""
        if not subj and kid.startswith("@"):
            r = c.execute("SELECT subject FROM question WHERE kid=? AND subject<>'' LIMIT 1", (kid,)).fetchone()
            subj = r["subject"] if r else ""
        if not subj and kid:
            r = c.execute("SELECT subject FROM knowledge WHERE id=?", (kid,)).fetchone()
            subj = r["subject"] if r else ""
        old = c.execute("SELECT created_at, published_at, enabled FROM question WHERE id=?", (qid,)).fetchone()
        created = (old["created_at"] if old and old["created_at"] else now())
        published = (old["published_at"] if old and old["published_at"] else "")
        if status == "published" and not published:
            published = now()
        enabled = int(d.get("enabled", old["enabled"] if old else 1) or 0)
        c.execute("""INSERT OR REPLACE INTO question
          (id,kid,subject,level,stem,options,correct,correct_arr,type,image,analysis,extend,status,source,source_url,license,confidence,updated_at,batch,enabled,created_at,published_at)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                  (qid, kid, subj, d.get("level", "中等"), d["stem"], json.dumps(opts, ensure_ascii=False),
                   correct_i, json.dumps(ca) if ca else "", qtype, (d.get("image") or "").strip(),
                   d.get("analysis", ""), d.get("extend", ""), status,
                   d.get("source", "self"), d.get("source_url", ""), d.get("license", "ok"),
                   float(d.get("confidence", 1.0)), now(), d.get("batch", "manual"),
                   enabled, created, published))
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

    def sync_seed(self, d):
        """P0-1：把后台库整体对齐到 App 内置 seed（全量替换，避免发布后内容变少）。"""
        if not SEED or not os.path.exists(SEED):
            return self.send(400, {"error": "找不到 seed.json，请在 admin/ 放一份或先 --home 指向工程目录"})
        c = conn()
        c.execute("DELETE FROM knowledge"); c.execute("DELETE FROM question"); c.execute("DELETE FROM study")
        c.execute("DELETE FROM video")
        seed(c)
        c.commit()
        counts = {"knowledge": c.execute("SELECT COUNT(*) FROM knowledge").fetchone()[0],
                  "questions": c.execute("SELECT COUNT(*) FROM question").fetchone()[0]}
        sv = kv_get(c, "seed_version", "")
        c.close()
        return self.send(200, {"ok": True, "seed": SEED, "counts": counts, "seed_version": sv})

    def import_draft(self, d):
        """AI / 外部批量导入：默认进草稿区，按 license + 自动校验决定是否可直发。"""
        c = conn()
        exist_norm = dup_index(c)
        added, auto, review, rejected, dup = 0, [], [], [], 0
        for q in d.get("questions", []):
            if not q.get("stem") or not isinstance(q.get("options"), list) or len(q["options"]) < 2:
                rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "格式不全"})
                continue
            qtype = q.get("type", "single")
            corr = q.get("correct")
            ca = corr if isinstance(corr, list) else (q.get("correctArr") or [])
            ca = [int(x) for x in ca if isinstance(x, (int, float)) and 0 <= int(x) < len(q["options"])]
            if qtype == "multi":
                if len(ca) < 2:
                    rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "多选题需至少 2 个正确项（correct 传数组）"})
                    continue
                correct_i = ca[0]
            else:
                if isinstance(corr, list):
                    corr = corr[0] if corr else None
                if not isinstance(corr, int) or not (0 <= corr < len(q["options"])):
                    rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "答案索引越界"})
                    continue
                correct_i = corr
            if not (q.get("analysis") or "").strip():
                rejected.append({"stem": (q.get("stem") or "")[:30], "reason": "缺少解析"})
                continue
            kid = q.get("kid", "")
            if kid.startswith("@"):
                if not (q.get("subject") or "").strip():
                    rejected.append({"stem": q["stem"][:30], "reason": "章节题必须带 subject"})
                    continue
            elif kid and not c.execute("SELECT 1 FROM knowledge WHERE id=?", (kid,)).fetchone():
                rejected.append({"stem": q["stem"][:30], "reason": "知识点 %s 不存在" % kid})
                continue
            nk = norm_stem(q.get("stem", ""))
            if nk and nk in exist_norm:
                dup += 1
                rejected.append({"stem": q["stem"][:30], "reason": "重复题目（已有 %s）" % exist_norm[nk]})
                continue
            if nk:
                exist_norm[nk] = "本批新增"
            lic = q.get("license", "unknown")
            conf = float(q.get("confidence", 0.5))
            qid = q.get("id") or "%s-q%03d" % (kid or "x", int(time.time() * 1000) % 100000)
            subj = q.get("subject", "")
            if not subj and kid:
                r = c.execute("SELECT subject FROM knowledge WHERE id=?", (kid,)).fetchone()
                subj = r["subject"] if r else ""
            direct = (lic == "ok" and q.get("source") == "self")
            if not direct and CONFIG.get("auto_ai") and lic == "ok" and conf >= float(CONFIG.get("auto_ai")):
                direct = True
            status = "published" if direct else "draft"
            c.execute("""INSERT OR REPLACE INTO question
              (id,kid,subject,level,stem,options,correct,correct_arr,type,image,analysis,extend,status,source,source_url,license,confidence,updated_at,batch)
              VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                      (qid, kid, subj, q.get("level", "中等"), q["stem"],
                       json.dumps(q["options"], ensure_ascii=False), correct_i,
                       json.dumps(ca) if ca else "", qtype, q.get("image", ""), q["analysis"],
                       q.get("extend", ""), status, q.get("source", "ai"), q.get("source_url", ""),
                       lic, conf, now(), q.get("batch", "api")))
            added += 1
            (auto if direct else review).append(qid)
        for k in d.get("knowledge", []):
            if not k.get("id") or not k.get("title"):
                continue
            meta = KIDMAP.get(k["id"], {})
            c.execute("""INSERT OR REPLACE INTO knowledge
              (id,subject,term,title,level,tags,intro,points,teach,example,ex_solve,extend,mistakes,mastery,status,updated_at,section_no,chapter,edition)
              VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                      (k["id"], k.get("subject", ""), k.get("term", ""), k["title"], k.get("level", "中等"),
                       k.get("tags", ""), k.get("intro", ""), k.get("points", ""), k.get("teach", ""),
                       k.get("example", ""), k.get("ex_solve", ""), k.get("extend", ""), k.get("mistakes", ""),
                       int(k.get("mastery", 60)), "draft", now(),
                       k.get("section_no") or meta.get("sec", ""),
                       k.get("chapter") or meta.get("chapter", ""), k.get("edition", "")))
            review.append(k["id"])
        c.commit(); c.close()
        return self.send(200, {"ok": True, "added": added, "auto_publishable": auto,
                               "need_review": review, "rejected": rejected})

    def qenable(self, d):
        ids = d.get("ids") or []
        enabled = 1 if d.get("enabled") else 0
        if not ids:
            return self.send(400, {"error": "没有选择题目"})
        c = conn()
        for i in ids:
            c.execute("UPDATE question SET enabled=?, updated_at=? WHERE id=?", (enabled, now(), i))
        c.commit(); c.close()
        return self.send(200, {"ok": True, "count": len(ids), "enabled": enabled})

    def review(self, d):
        c = conn()
        ids = d.get("ids") or ([d["id"]] if d.get("id") else [])
        action = d.get("action")
        table = d.get("table", "question")
        if table not in ("question", "knowledge"):
            c.close(); return self.send(400, {"error": "table"})
        if action not in ("approve", "reject", "draft"):
            c.close(); return self.send(400, {"error": "action"})
        done = 0
        for i in ids:
            if action == "approve":
                if table == "question":
                    c.execute("UPDATE question SET status='published', updated_at=?, published_at=COALESCE(NULLIF(published_at,''), ?) WHERE id=?", (now(), now(), i))
                else:
                    c.execute("UPDATE knowledge SET status='published', updated_at=? WHERE id=?", (now(), i))
            elif action == "reject":
                c.execute("DELETE FROM %s WHERE id=?" % table, (i,))
            else:
                c.execute("UPDATE %s SET status='draft', updated_at=? WHERE id=?" % table, (now(), i))
            done += 1
        c.commit(); c.close()
        return self.send(200, {"ok": True, "count": done})

    def set_url(self, d):
        full = os.path.join(DIST, "manifest.json")
        if not os.path.exists(full): return self.send(404, {"error": "尚未发布"})
        man = json.load(open(full, encoding="utf-8"))
        name, url = d.get("file"), d.get("url", "")
        for f in man["files"] + [man["study"]] + ([man["whole"]] if man.get("whole") else []):
            if f.get("file") == name: f["url"] = url
        write_json(full, man)
        return self.send(200, {"ok": True, "manifest": man})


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
    load_sections()
    if FALLBACK_NOTE:
        print("提示：" + FALLBACK_NOTE)
    try:
        init_db()
    except sqlite3.OperationalError as e:
        raise SystemExit("建库失败（%s）：数据库目录不可写，请换 --home 到本机磁盘目录，"
                         "例如 --home ~/.xiaoben-admin\n当前尝试：%s" % (e, DATA_DIR))
    c = conn()
    CONFIG["api_token"] = kv_get(c, "api_token", "")
    if not CONFIG["api_token"]:
        CONFIG["api_token"] = secrets.token_hex(16)
        kv_set(c, "api_token", CONFIG["api_token"])
        c.commit()
    c.close()
    CONFIG["password"] = a.password
    CONFIG["aka_cmd"] = a.aka_cmd
    CONFIG["auto_ai"] = a.auto_ai
    if a.auto_ai:
        print("自动发布已开启：license=ok 且置信度 ≥ %.2f 的题目跳过人工审核" % a.auto_ai)
    srv = ThreadingHTTPServer(("0.0.0.0", a.port), H)
    print("种子文件:  %s" % SEED)
    print("小节映射:  %s（%d 个考点）" % (SECTIONS_FILE, len(KIDMAP)))
    print("管理后台:  http://localhost:%d/admin   (口令 %s)" % (a.port, a.password))
    print("题目接口:  POST http://localhost:%d/api/draft   请求头 X-Api-Token: %s"
          % (a.port, CONFIG["api_token"]))
    print("运行目录:  %s" % WORK)
    print("分发目录:  %s" % DIST)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
