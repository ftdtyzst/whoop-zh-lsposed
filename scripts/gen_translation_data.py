# -*- coding: utf-8 -*-
"""Generate embedded Java translation tables from whoop-zh/translation/zh_map.json.

Input : JSON array of [english, chinese] pairs (UTF-8).
Output: module/gen/com/whoopzh/module/TranslationData.java + data/DataN.java chunks.
"""
import json, os, shutil, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAP_PATH = os.path.join(ROOT, "translation", "zh_map.json")
GEN_DIR = os.path.join(ROOT, "module", "gen", "com", "whoopzh", "module")
DATA_DIR = os.path.join(GEN_DIR, "data")
CHUNK_PAIRS = 700  # pairs per generated class; keeps each <clinit> well under limits

def java_escape(s):
    out = []
    for ch in s:
        o = ord(ch)
        if ch == "\\":
            out.append("\\\\")
        elif ch == '"':
            out.append('\\"')
        elif ch == "\n":
            out.append("\\n")
        elif ch == "\r":
            out.append("\\r")
        elif ch == "\t":
            out.append("\\t")
        elif ch == "\b":
            out.append("\\b")
        elif ch == "\f":
            out.append("\\f")
        elif o < 0x20 or o == 0x7f:
            out.append("\\u%04x" % o)
        elif o in (0x2028, 0x2029):
            out.append("\\u%04x" % o)
        else:
            out.append(ch)
    return '"' + "".join(out) + '"'

def main():
    pairs = []
    if os.path.exists(MAP_PATH):
        with open(MAP_PATH, "r", encoding="utf-8") as f:
            pairs.extend(json.load(f))
    else:
        pairs.extend([["Sleep", "睡眠"], ["Recovery", "恢复"], ["Strain", "负荷"]])
    extra_path = os.path.join(ROOT, "translation", "extra_map.json")
    if os.path.exists(extra_path):
        with open(extra_path, "r", encoding="utf-8") as f:
            pairs.extend(json.load(f))
    # sanitize / de-dupe
    seen = {}
    for item in pairs:
        if not isinstance(item, (list, tuple)) or len(item) != 2:
            continue
        en, zh = item
        if not isinstance(en, str) or not isinstance(zh, str):
            continue
        if not en or not zh or en == zh:
            continue
        seen.setdefault(en, zh)
    items = list(seen.items())
    items.sort(key=lambda kv: kv[0])

    if os.path.isdir(DATA_DIR):
        shutil.rmtree(DATA_DIR)
    os.makedirs(DATA_DIR, exist_ok=True)

    chunks = [items[i:i + CHUNK_PAIRS] for i in range(0, len(items), CHUNK_PAIRS)] or [[]]
    chunk_names = []
    for idx, chunk in enumerate(chunks):
        name = "Data%d" % idx
        chunk_names.append(name)
        lines = [
            "package com.whoopzh.module.data;",
            "",
            "public final class %s {" % name,
            "    public static final String[] S = new String[] {",
        ]
        for en, zh in chunk:
            lines.append("        %s, %s," % (java_escape(en), java_escape(zh)))
        lines += ["    };", "}", ""]
        with open(os.path.join(DATA_DIR, name + ".java"), "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines))

    lines = [
        "package com.whoopzh.module;",
        "",
        "public final class TranslationData {",
        "    public static String[][] chunks() {",
        "        return new String[][] {",
    ]
    for name in chunk_names:
        lines.append("            com.whoopzh.module.data.%s.S," % name)
    lines += ["        };", "    }", "}", ""]
    with open(os.path.join(GEN_DIR, "TranslationData.java"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines))
    print("generated %d entries in %d chunk(s)" % (len(items), len(chunk_names)))

if __name__ == "__main__":
    main()
