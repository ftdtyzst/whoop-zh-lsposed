# -*- coding: utf-8 -*-
"""Merge translation batches from translation/extra_queues into translation/extra_map.json."""
import glob, json, os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QDIR = os.path.join(ROOT, "translation", "extra_queues")
BDIR = os.path.join(ROOT, "translation", "extra_batches")
MAP = os.path.join(ROOT, "translation", "extra_map.json")
PLACEHOLDER = re.compile(r"%%|%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z@]|\{[a-zA-Z0-9_:]+\}")

def unescape(s):
    out = []; i = 0
    while i < len(s):
        c = s[i]
        if c == "\\" and i + 1 < len(s):
            n = s[i + 1]
            if n == "n": out.append("\n"); i += 2; continue
            if n == "t": out.append("\t"); i += 2; continue
            if n == "r": out.append("\r"); i += 2; continue
            if n == "\\": out.append("\\"); i += 2; continue
        out.append(c); i += 1
    return "".join(out)

extra = json.load(open(MAP, encoding="utf-8"))
existing = dict((a, b) for a, b in extra)
added = 0; errors = 0; conflicts = 0
for qpath in sorted(glob.glob(os.path.join(QDIR, "queue_*.tsv"))):
    name = os.path.basename(qpath).replace("queue_", "batch_")
    bpath = os.path.join(BDIR, name)
    if not os.path.exists(bpath):
        print("MISSING batch", name); errors += 1; continue
    qm = {}
    for line in open(qpath, encoding="utf-8"):
        if line.strip():
            i, t = line.rstrip("\n").split("\t", 1)
            qm[int(i)] = unescape(t)
    got = set()
    for ln, raw in enumerate(open(bpath, encoding="utf-8"), 1):
        line = raw.rstrip("\n").rstrip("\r")
        if not line.strip():
            continue
        parts = line.split("\t")
        if len(parts) != 2:
            print("BAD LINE", name, ln); errors += 1; continue
        eid = int(parts[0]); zh = unescape(parts[1]).strip()
        if eid not in qm:
            print("UNKNOWN ID", name, ln, eid); errors += 1; continue
        got.add(eid)
        en = qm[eid]
        if sorted(PLACEHOLDER.findall(en)) != sorted(PLACEHOLDER.findall(zh)):
            print("PLACEHOLDER MISMATCH", name, eid, repr(en[:50]), repr(zh[:50])); errors += 1; continue
        if en in existing and existing[en] != zh:
            print("CONFLICT", name, eid, repr(en[:60]), "old", repr(existing[en][:40]), "new", repr(zh[:40])); conflicts += 1
        if en not in existing:
            extra.append([en, zh]); existing[en] = zh; added += 1
    miss = [i for i in qm if i not in got]
    if miss:
        print("MISSING ids in", name, len(miss), miss[:10]); errors += 1
json.dump(extra, open(MAP, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
print("added", added, "| errors", errors, "| conflicts", conflicts, "| extra total", len(extra))
