# -*- coding: utf-8 -*-
"""把七年级全科首批内容追加进 seed（幂等：先删除同前缀旧数据再写入）。"""
import json, sys, io, re
sys.path.insert(0, '/home/user/replica-xiaoyuan/tools_tmp/g7data')
import mathdata as M
import chinese as C
import english as E
import others as O
import math_extra as MX
import chinese_extra as CX
import english_extra as EX
import bio_extra as BX
import history_extra as HX
import geo_extra as GX
import politics_extra as PX

TOPICS = M.TOPICS + C.TOPICS + E.TOPICS + O.TOPICS + MX.TOPICS + CX.TOPICS + EX.TOPICS + BX.TOPICS + HX.TOPICS + GX.TOPICS + PX.TOPICS
SEED = '/home/user/replica-xiaoyuan/data/seed.json'
ASSET = '/home/user/replica-xiaoyuan/app/src/main/assets/seed.json'
VERSION = '2026112802'

with io.open(SEED, encoding='utf-8') as f:
    seed = json.load(f)

# 幂等移除旧的七年级内容
seed['knowledge'] = [k for k in seed['knowledge'] if not re.match(r'^g7[mcebhd z]\d', k['id'])]
seed['questions'] = [q for q in seed['questions'] if not re.match(r'^(@)?g7[mcebhd z]\d', q.get('kid', ''))]

new_k = []
new_q = []
for t in TOPICS:
    kid = t['id']
    new_k.append({
        'id': kid, 'subject': t['subject'], 'term': t['term'], 'title': t['title'],
        'level': t['level'], 'tags': t['tags'], 'intro': t['intro'], 'points': t['points'],
        'teach': t['teach'], 'example': t['example'], 'exSolve': t['exampleSolve'],
        'extend': t['extend'], 'mistakes': t['mistakes'], 'mastery': 62,
    })
    prac = [q for q in t['qs'] if not q.get('ch')]
    chap = [q for q in t['qs'] if q.get('ch')]
    assert len(prac) >= 2 and len(chap) >= 1, kid
    for i, q in enumerate(prac, 1):
        new_q.append({
            'id': '%s-q%d' % (kid, i), 'kid': kid, 'subject': t['subject'],
            'level': t['level'], 'stem': q['stem'], 'options': q['options'],
            'correct': q['correct'], 'analysis': q['analysis'], 'extend': '',
        })
    for i, q in enumerate(chap, 1):
        new_q.append({
            'id': '%s-c%d' % (kid, i), 'kid': '@' + kid, 'subject': t['subject'],
            'level': t['level'], 'stem': q['stem'], 'options': q['options'],
            'correct': q['correct'], 'analysis': q['analysis'], 'extend': '',
            'term': t['term'], 'chapter': t['title'], 'edition': '',
        })

# 基础校验
for k in new_k:
    for f in ('id', 'subject', 'term', 'title', 'intro', 'points', 'teach', 'example', 'exSolve', 'extend', 'mistakes'):
        assert k.get(f), (k['id'], f)
for q in new_q:
    assert len(q['options']) == 4, q['id']
    assert 0 <= q['correct'] < 4, q['id']

ids = [k['id'] for k in new_k]
assert len(ids) == len(set(ids))
stems = [q['stem'] for q in new_q]
assert len(stems) == len(set(stems)), 'duplicate stem'

seed['knowledge'].extend(new_k)
seed['questions'].extend(new_q)
seed['version'] = VERSION

with io.open(SEED, 'w', encoding='utf-8') as f:
    json.dump(seed, f, ensure_ascii=False, indent=1)
with io.open(ASSET, 'w', encoding='utf-8') as f:
    json.dump(seed, f, ensure_ascii=False, separators=(',', ':'))

terms = {}
for k in new_k:
    terms[(k['subject'], k['term'])] = terms.get((k['subject'], k['term']), 0) + 1
print('新增知识点', len(new_k), '新增题目', len(new_q), '总题量', len(seed['questions']), '版本', VERSION)
for key, n in sorted(terms.items()):
    print(key[0], key[1], n)
