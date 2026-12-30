# -*- coding: utf-8 -*-
"""Dump unique [D] LM (layout-miss) strings collected by the diagnostics build.
Writes lm_unique.json (real text) and lm_unique.txt (escaped, one per line)."""
import json, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
log = os.path.join(ROOT, "device", "whoopzh.log")
seen = {}
for line in open(log, encoding="utf-8", errors="ignore"):
    i = line.find("[D] LM|")
    if i < 0:
        continue
    t = line[i + 7:].rstrip("\r\n")
    parts = t.split("|", 2)
    if len(parts) == 3:
        esc = parts[2]
        s = esc.replace("\\n", "\n")
        seen[s] = seen.get(s, 0) + 1
items = list(seen.keys())
json.dump(items, open(os.path.join(ROOT, "device", "lm_unique.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=0)
with open(os.path.join(ROOT, "device", "lm_unique.txt"), "w", encoding="utf-8") as f:
    for s in items:
        f.write("%d\t%s\n" % (seen[s], s.replace("\n", "\\n")))
print("unique LM:", len(seen))
