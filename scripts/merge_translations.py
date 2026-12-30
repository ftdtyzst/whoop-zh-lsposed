# -*- coding: utf-8 -*-
"""Validate translation batches and build translation/zh_map.json.

batch files: translation/batches/*.tsv with lines:  <id>\t<chinese>
ids refer to analysis/inventory.json entries (write one line per inventory id; duplicate
texts are resolved to the same translation).
"""
import glob, json, os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
INV = os.path.join(ROOT, "analysis", "inventory.json")
BATCH_DIR = os.path.join(ROOT, "translation", "batches")
OUT_MAP = os.path.join(ROOT, "translation", "zh_map.json")
OUT_REPORT = os.path.join(ROOT, "translation", "report.txt")

PLACEHOLDER = re.compile(r"%%|%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z@]|\{[a-zA-Z0-9_:]+\}")

def unescape(s):
    out = []
    i = 0
    n = len(s)
    while i < n:
        c = s[i]
        if c == "\\" and i + 1 < n:
            nxt = s[i + 1]
            if nxt == "n":
                out.append("\n"); i += 2; continue
            if nxt == "t":
                out.append("\t"); i += 2; continue
            if nxt == "r":
                out.append("\r"); i += 2; continue
            if nxt == "\\":
                out.append("\\"); i += 2; continue
        out.append(c); i += 1
    return "".join(out)

def placeholders(s):
    return sorted(PLACEHOLDER.findall(s))

def tag_counts(s):
    return sorted(re.findall(r"</?[a-zA-Z][^>]*>", s))

def main():
    if not os.path.exists(INV):
        print("missing inventory.json"); return 2
    inv = json.load(open(INV, encoding="utf-8"))["entries"]
    id2text = {e["id"]: e["text"] for e in inv}
    cand = json.load(open(os.path.join(ROOT, "analysis", "candidates.json"), encoding="utf-8"))
    cand_ids = set()
    for c in cand:
        cand_ids.update(c["ids"])
    trans = {}  # id -> zh
    errors = []
    for path in sorted(glob.glob(os.path.join(BATCH_DIR, "*.tsv"))):
        with open(path, encoding="utf-8") as f:
            for ln, line in enumerate(f, 1):
                line = line.rstrip("\n").rstrip("\r")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                parts = line.split("\t")
                if len(parts) != 2:
                    errors.append("%s:%d bad columns (%d)" % (os.path.basename(path), ln, len(parts))); continue
                try:
                    eid = int(parts[0].strip())
                except ValueError:
                    errors.append("%s:%d bad id %r" % (os.path.basename(path), ln, parts[0])); continue
                zh = unescape(parts[1]).strip()
                if eid not in id2text:
                    errors.append("%s:%d unknown id %d" % (os.path.basename(path), ln, eid)); continue
                en = id2text[eid]
                if not zh:
                    errors.append("%s:%d empty translation for %d" % (os.path.basename(path), ln, eid)); continue
                if placeholders(en) != placeholders(zh):
                    errors.append("%s:%d placeholder mismatch id=%d en=%r zh=%r (%s vs %s)" % (
                        os.path.basename(path), ln, eid, en[:60], zh[:60], placeholders(en), placeholders(zh)))
                    continue
                if tag_counts(en) != tag_counts(zh):
                    errors.append("%s:%d tag mismatch id=%d en=%r zh=%r" % (os.path.basename(path), ln, eid, en[:60], zh[:60]))
                    continue
                if eid in trans and trans[eid] != zh:
                    errors.append("%s:%d conflicting translation for id=%d: %r vs %r" % (
                        os.path.basename(path), ln, eid, trans[eid], zh))
                    continue
                trans[eid] = zh
    # build text -> zh
    by_text = {}
    conflicts = []
    for e in inv:
        if e["id"] not in trans:
            continue
        en = e["text"]; zh = trans[e["id"]]
        if en in by_text and by_text[en] != zh:
            conflicts.append((en, by_text[en], zh))
        else:
            by_text[en] = zh
    pairs = [[en, zh] for en, zh in by_text.items()]
    os.makedirs(os.path.dirname(OUT_MAP), exist_ok=True)
    json.dump(pairs, open(OUT_MAP, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    total_ids = len(inv)
    translated_cand = len(cand_ids & set(trans))
    cand_texts = {c["text"] for c in cand}
    translated_cand_texts = sum(1 for t in cand_texts if t in by_text)
    report = []
    report.append("inventory entries: %d" % total_ids)
    report.append("candidate ids (duplicates included): %d" % len(cand_ids))
    report.append("translated ids (primary ids): %d" % len(trans))
    report.append("candidate texts (unique): %d" % len(cand_texts))
    report.append("translated candidate texts: %d / %d (%.1f%%)" % (
        translated_cand_texts, len(cand_texts), 100.0 * translated_cand_texts / max(1, len(cand_texts))))
    report.append("unique text pairs: %d" % len(pairs))
    report.append("errors: %d" % len(errors))
    report.extend("  " + e for e in errors[:200])
    report.append("text conflicts: %d" % len(conflicts))
    report.extend("  %r -> %r vs %r" % c for c in conflicts[:50])
    txt = "\n".join(report)
    open(OUT_REPORT, "w", encoding="utf-8").write(txt + "\n")
    print(txt)
    return 0

if __name__ == "__main__":
    sys.exit(main())
