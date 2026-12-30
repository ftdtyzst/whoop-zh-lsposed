# -*- coding: utf-8 -*-
import os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PLACEHOLDER = re.compile(r"%%|%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z@]|\{[a-zA-Z0-9_:]+\}")

def placeholders(s):
    return sorted(PLACEHOLDER.findall(s))

def tags(s):
    return sorted(re.findall(r"</?[a-zA-Z][^>]*>", s))

def unescape(s):
    out = []
    i = 0
    while i < len(s):
        c = s[i]
        if c == "\\" and i + 1 < len(s):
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

def load_queue(path):
    m = {}
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n").rstrip("\r")
        if not line.strip():
            continue
        i, t = line.split("\t", 1)
        m[int(i)] = unescape(t)
    return m

def main():
    args = sys.argv[1:]
    if len(args) < 3 or "--queue" not in args:
        print("usage: validate_extra_batch.py <batch.tsv> --queue <queue.tsv>"); return 2
    batch = args[0]
    queue = args[args.index("--queue") + 1]
    qm = load_queue(queue)
    seen = set(); errors = []; warnings = []; n = 0
    for ln, raw in enumerate(open(batch, encoding="utf-8"), 1):
        line = raw.rstrip("\n").rstrip("\r")
        if not line.strip():
            continue
        n += 1
        parts = line.split("\t")
        if len(parts) != 2:
            errors.append("line %d: expected 2 columns, got %d" % (ln, len(parts))); continue
        try:
            eid = int(parts[0].strip())
        except ValueError:
            errors.append("line %d: bad id %r" % (ln, parts[0])); continue
        if eid in seen:
            errors.append("line %d: duplicate id %d" % (ln, eid)); continue
        seen.add(eid)
        if eid not in qm:
            errors.append("line %d: id %d not in queue" % (ln, eid)); continue
        en = qm[eid]
        zh = unescape(parts[1]).strip()
        if not zh:
            errors.append("line %d: empty translation id=%d" % (ln, eid)); continue
        if placeholders(en) != placeholders(zh):
            errors.append("line %d id=%d placeholder mismatch: en=%r zh=%r (%s vs %s)" % (ln, eid, en[:60], zh[:60], placeholders(en), placeholders(zh))); continue
        if tags(en) != tags(zh):
            errors.append("line %d id=%d tag mismatch: en=%r zh=%r" % (ln, eid, en[:60], zh[:60])); continue
        if zh == en and re.search(r"[A-Za-z]{3}", en):
            warnings.append("line %d id=%d identical to English: %r" % (ln, eid, en[:60]))
    missing = [i for i in qm if i not in seen]
    extra = [i for i in seen if i not in qm]
    if missing:
        errors.append("missing %d ids: %s" % (len(missing), missing[:20]))
    if extra:
        errors.append("extra ids: %s" % extra[:20])
    for e in errors[:40]:
        print("ERROR:", e)
    if len(errors) > 40:
        print("... %d more errors" % (len(errors) - 40))
    for w in warnings[:15]:
        print("WARN:", w)
    print("lines=%d unique_ids=%d errors=%d warnings=%d missing=%d" % (n, len(seen), len(errors), len(warnings), len(missing)))
    print("OK" if not errors else "FAILED")
    return 0 if not errors else 1

if __name__ == "__main__":
    sys.exit(main())
