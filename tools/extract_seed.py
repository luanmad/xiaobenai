#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 Java 源码抽取题库/考点/背诵材料，生成 data/seed.json（管理后台与 App 内置兜底共用）。"""
import json, re, os, sys

SRC = "app/src/main/java/com/gglai/android/xiaoben/"

def unescape(s):
    out, i = [], 0
    while i < len(s):
        c = s[i]
        if c == '\\' and i + 1 < len(s):
            n = s[i+1]
            if n == 'n': out.append('\n')
            elif n == 't': out.append('\t')
            elif n == 'r': out.append('\r')
            elif n == '"': out.append('"')
            elif n == "'": out.append("'")
            elif n == '\\': out.append('\\')
            elif n == 'u':
                out.append(chr(int(s[i+2:i+6], 16))); i += 6; continue
            else: out.append(n)
            i += 2
        else:
            out.append(c); i += 1
    return ''.join(out)

def parse_args(src, start):
    """start 指向 '(' 之后；返回 (args, 结束位置)"""
    args, depth, i, buf, instr = [], 0, start, '', False
    while i < len(src):
        c = src[i]
        if instr:
            buf += c
            if c == '\\':
                buf += src[i+1]; i += 2; continue
            if c == '"': instr = False
            i += 1; continue
        if c == '"':
            instr = True; buf += c; i += 1; continue
        if c in '({[':
            depth += 1; buf += c; i += 1; continue
        if c in ')}]':
            if depth == 0 and c == ')':
                args.append(buf); return args, i
            depth -= 1; buf += c; i += 1; continue
        if c == ',' and depth == 0:
            args.append(buf); buf = ''; i += 1; continue
        buf += c; i += 1
    raise ValueError("unclosed call")

def to_val(a):
    a = a.strip()
    if a.startswith('"'):
        return unescape(a[1:-1])
    if a.startswith('new String[]'):
        body = a[a.index('{')+1:a.rindex('}')]
        items, i, buf, instr = [], 0, '', False
        while i < len(body):
            c = body[i]
            if instr:
                buf += c
                if c == '\\': buf += body[i+1]; i += 2; continue
                if c == '"': instr = False
                i += 1; continue
            if c == '"': instr = True; buf += c; i += 1; continue
            if c == ',':
                items.append(buf); buf = ''; i += 1; continue
            buf += c; i += 1
        items.append(buf)
        return [unescape(x.strip()[1:-1]) for x in items if x.strip()]
    m = re.search(r'-?\d+', a)
    return int(m.group()) if m else a

def calls(src, marker):
    out, i = [], 0
    while True:
        i = src.find(marker, i)
        if i < -1 or i == -1: break
        p = src.find('(', i)
        args, end = parse_args(src, p + 1)
        out.append([to_val(a) for a in args])
        i = end
    return out

def _skip_ws(src, i):
    while i < len(src) and src[i] in ' \t\r\n,':
        i += 1
    return i

def _parse_value(src, i):
    i = _skip_ws(src, i)
    if i >= len(src): raise ValueError("eof")
    if src[i] == '{':
        i += 1
        items = []
        while True:
            i = _skip_ws(src, i)
            if i < len(src) and src[i] == '}':
                return items, i + 1
            v, i = _parse_value(src, i)
            items.append(v)
    if src[i] == '"':
        i += 1
        buf = []
        while src[i] != '"' or src[i-1] == '\\':
            if src[i] == '\\':
                buf.append(src[i]); buf.append(src[i+1]); i += 2; continue
            buf.append(src[i]); i += 1
        return unescape(''.join(buf)), i + 1
    raise ValueError("bad value at %d: %s" % (i, src[i:i+20]))

def arrays(src, name):
    i = src.find('[][] ' + name + ' =')
    if i == -1: return []
    p = src.index('{', i)
    val, _ = _parse_value(src, p)
    return [r for r in val if isinstance(r, list)]

k_src = open(SRC + "Knowledge.java", encoding="utf-8").read()
KNOWN = ["id","subject","term","title","level","tags","intro","points","teach","example","exSolve","extend","mistakes","mastery"]
knowledge = []
for a in calls(k_src, "new Knowledge("):
    d = dict(zip(KNOWN, a))
    knowledge.append(d)

b_src = open(SRC + "Bank.java", encoding="utf-8").read()
questions = []
for a in calls(b_src, "\n        add("):
    if len(a) != 7 or not isinstance(a[0], str) or not isinstance(a[4], str): continue
    if not isinstance(a[2], int): continue
    stem, opts, correct, analysis, kid, level, extend = a
    questions.append({"id": "%s-q%03d" % (kid, 1), "kid": kid, "stem": stem, "options": opts,
                      "correct": correct, "analysis": analysis, "level": level, "extend": extend})

# 题号按 kid 顺序编号
seen = {}
for q in questions:
    n = seen.get(q["kid"], 0) + 1
    seen[q["kid"]] = n
    q["id"] = "%s-q%03d" % (q["kid"], n)
    q["subject"] = next((k["subject"] for k in knowledge if k["id"] == q["kid"]), "")

st_src = open(SRC + "StudyActivity.java", encoding="utf-8").read()
study = {
    "words": arrays(st_src, "WORDS"),
    "poems": arrays(st_src, "POEMS"),
    "dictation": arrays(st_src, "DICT"),
    "writing": arrays(st_src, "WRITE"),
}

seed = {"version": 2026112501, "generated_at": "2026-11-25",
        "knowledge": knowledge, "questions": questions, "study": study}
os.makedirs("data", exist_ok=True)
json.dump(seed, open("data/seed.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("knowledge", len(knowledge), "questions", len(questions),
      "words", len(study["words"]), "poems", len(study["poems"]),
      "dict", len(study["dictation"]), "writing", len(study["writing"]))
