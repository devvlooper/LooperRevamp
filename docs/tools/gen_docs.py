#!/usr/bin/env python3
"""Generate the docs/00-34 Kotlin parity suite from the looper_music source.

Run from LooperKotlin root:  python3 docs/tools/gen_docs.py [path/to/looper_music]
Every non-generated Dart file and every legacy doc section must land in exactly
one chapter, otherwise the script aborts (that is the "nothing missed" guarantee).
"""
import json, os, re, subprocess, sys
from collections import defaultdict, Counter

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "..", "looper_music"))
DOCS = os.path.join(ROOT, "docs")
KT_ROOT = os.path.join(ROOT, "app", "src")
KT_PKG = "app/src/main/java/com/looper/music"
LEGACY_COMMIT = "b82ba7d"  # last commit holding the old docs/00-10 suite

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from chapters import CHAPTERS, FILE_RULES, LEGACY_MAP, DEP_MAP  # noqa: E402


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def rel(p):
    return os.path.relpath(p, SRC)


# ---------------------------------------------------------------- source scan
DART = sorted(
    os.path.join(d, f)
    for d, _, fs in os.walk(os.path.join(SRC, "lib"))
    for f in fs
    if f.endswith(".dart") and not f.endswith(".g.dart") and "/l10n/" not in d + "/"
)
ARB = json.loads(rd(os.path.join(SRC, "lib/l10n/app_en.arb")))
L10N = {k: v for k, v in ARB.items() if not k.startswith("@")}

# Kotlin index: declared name -> file, plus full corpus for word lookups
KT_DECL, KT_TEXT = {}, []
for d, _, fs in os.walk(KT_ROOT):
    for f in fs:
        if f.endswith(".kt"):
            p = os.path.join(d, f)
            t = rd(p)
            KT_TEXT.append(t)
            for m in re.finditer(r"\b(?:class|object|interface|fun|typealias)\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)", t):
                KT_DECL.setdefault(m.group(1), os.path.relpath(p, ROOT))
KT_CORPUS = "\n".join(KT_TEXT)
KT_STRINGS = ""
for d, _, fs in os.walk(os.path.join(KT_ROOT, "main/res")):
    for f in fs:
        if f == "strings.xml" and d.endswith("values"):
            KT_STRINGS += rd(os.path.join(d, f))


def kt_status(name):
    n = name.lstrip("_")
    for cand in (n, re.sub(r"^Android", "", n), re.sub(r"Widget$", "", n)):
        if cand in KT_DECL:
            return ("✅" if cand == n else "≈") + f" `{KT_DECL[cand]}`"
    return "❌ missing"


def kt_word(w):
    return re.search(r"\b" + re.escape(w) + r"\b", KT_CORPUS) is not None


def pascal(stem):
    return "".join(x.capitalize() for x in stem.split("_"))


# ---------------------------------------------------------------- dart parsing
def strip_comments(t):
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), t, flags=re.S)
    return re.sub(r"(?<![:'\"])//[^\n]*", "", t)  # keep https:// inside strings


def balanced(t, i, maxlen=1500):
    """Text from i through the paren group that starts at the first '(' after i."""
    j = t.find("(", i)
    if j < 0 or j - i > 80:
        return t[i : t.find("\n", i)]
    depth = 0
    for k in range(j, min(len(t), j + maxlen)):
        c = t[k]
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth == 0:
                return t[i : k + 1]
    return t[i : j + maxlen]


def squash(s, n=320):
    s = re.sub(r"\s+", " ", s).strip()
    return s if len(s) <= n else s[: n - 1] + "…"


def lineno(t, i):
    return t.count("\n", 0, i) + 1


def enum_values(body):
    depth, cur, vals = 0, "", []
    for c in body:
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth < 0:  # closing brace of a simple enum
                break
        if depth == 0 and c in ",;":
            if cur.strip():
                vals.append(cur.strip())
            cur = ""
            if c == ";":
                break
            continue
        cur += c
    if cur.strip() and depth < 0:
        vals.append(cur.strip())
    out = []
    for v in vals:
        m = re.match(r"@?\w+(?:\([^)]*\))?\s*(\w+)", v) if v.startswith("@") else re.match(r"(\w+)", v)
        if m:
            out.append(m.group(1))
    return out


EFFECT_RX = re.compile(r"ImageFilter\.blur|BackdropFilter\(|ShaderMask\(|LinearGradient\(|RadialGradient\(|SweepGradient\(|BoxShadow\(|Shadow\(|ColorFilter\.\w+\(|ImageFiltered\(|FragmentProgram|\.frag'")
MOTION_RX = re.compile(r"Duration\(|Curves\.\w+|Cubic\(|SpringDescription\(|SpringSimulation\(|Interval\(|Tween<?\w*>?\(")
HAPTIC_RX = re.compile(r"\b(?:AppHaptics|Haptics|HapticFeedback|TouchHaptics|Vibration)\.\w+\(")
NAV_RX = re.compile(r"showModalBottomSheet|showAppBottomSheet|showDialog|showGeneralDialog|Navigator\.(?:of\([^)]*\)\.)?push\w*|\w+Route\(|showSheet\w*\(")
DESIGN_RX = re.compile(r"Color\(0x|Colors\.\w+|withValues\(alpha|withOpacity|EdgeInsets|BorderRadius|Radius\.circular|fontSize:|fontWeight:|letterSpacing:|fontFamily:|(?:height|width|size|radius|elevation|strokeWidth|blurRadius|spreadRadius|sigma\w*):\s*[\d.]")
URL_RX = re.compile(r"['\"](https?://[^'\"\s$]+)")
STORE_RX = re.compile(r"LocalJsonStore\.(\w+)\(\s*(?:['\"]([^'\"]+)|([\w.]+))")
CONST_RX = re.compile(r"\b(\w+)\s*=\s*['\"]([^'\"$]+)['\"]\s*;")
CHAN_RX = re.compile(r"(?:Method|Event)Channel\(\s*['\"]([^'\"]+)")
INVOKE_RX = re.compile(r"invoke(?:List|Map)?Method(?:<[^>]*>)?\(\s*['\"]([^'\"]+)")
L10N_RX = re.compile(r"\b(?:l10n|l|AppLocalizations\.of\([^)]*\)!?|currentL10n\(\))\.(\w+)")
DECL_RX = re.compile(r"^(abstract\s+|sealed\s+|final\s+|base\s+|interface\s+)*(class|enum|mixin|extension|typedef)\s+(\w+)?(?:\s+on\s+\w+)?([^{=;]*)", re.M)


def analyse(path):
    raw = rd(path)
    t = strip_comments(raw)
    a = {"path": rel(path), "lines": raw.count("\n") + 1, "decls": [], "enums": [], "strings": [],
         "effects": [], "motion": [], "haptics": [], "nav": [], "design": [], "urls": [], "store": [],
         "chans": [], "invokes": []}
    for m in DECL_RX.finditer(t):
        kind, name, rest = m.group(2), m.group(3) or "(anon)", squash(m.group(4) or "", 120)
        a["decls"].append((kind, name, rest))
        if kind == "enum":
            b = t.find("{", m.end() - 1)
            body = t[b + 1 : b + 4000]
            a["enums"].append((name, enum_values(body)))
    seen = set()
    for m in L10N_RX.finditer(t):
        k = m.group(1)
        if k in L10N and k not in seen:
            seen.add(k)
            a["strings"].append(k)
    eff_lines = set()
    for rx, key in ((EFFECT_RX, "effects"), (MOTION_RX, "motion"), (HAPTIC_RX, "haptics"), (NAV_RX, "nav")):
        last = -1
        for m in rx.finditer(t):
            ln = lineno(t, m.start())
            if key != "effects" and ln == last:
                continue
            last = ln
            a[key].append((ln, squash(balanced(t, m.start()), 260 if key != "effects" else 420)))
            if key == "effects":
                eff_lines.add(ln)
    off = 0
    for i, line in enumerate(t.split("\n"), 1):
        if i not in eff_lines and DESIGN_RX.search(line):
            txt = line
            if line.count("(") > line.count(")"):
                k = off + line.find("(", max(0, line.rfind(" ", 0, line.rfind("(")))) if "(" in line else off
                txt = line[: line.find(line.strip())] + balanced(t, off + len(line) - len(line.lstrip()))
            a["design"].append((i, squash(txt, 220)))
        off += len(line) + 1
    a["urls"] = sorted(set(URL_RX.findall(t)))
    a["consts"] = dict(CONST_RX.findall(t))
    a["store_raw"] = STORE_RX.findall(t)
    a["chans"] = sorted(set(CHAN_RX.findall(t)))
    a["invokes"] = sorted(set(INVOKE_RX.findall(t)))
    return a


# ---------------------------------------------------------------- assignment
def chapter_of(relpath):
    best, blen = None, -1
    for prefix, ch in FILE_RULES:
        if relpath == prefix or (prefix.endswith("/") and relpath.startswith(prefix)):
            if len(prefix) > blen:
                best, blen = ch, len(prefix)
    return best


ANALYSES = [analyse(p) for p in DART]
GLOBAL_CONSTS = {k: v for a in ANALYSES for k, v in a["consts"].items()}
for a in ANALYSES:  # resolve store keys held in constants (local first, then app-wide)
    keys = set()
    for op, lit, ident in a["store_raw"]:
        if op in ("init",):
            continue
        name = ident.split(".")[-1] if ident else ""
        keys.add((op, lit or a["consts"].get(name) or GLOBAL_CONSTS.get(name) or f"<{ident}> (computed at runtime)"))
    a["store"] = sorted(keys)
BY_CH = defaultdict(list)
unassigned = []
for a in ANALYSES:
    ch = chapter_of(a["path"])
    (BY_CH[ch].append(a) if ch is not None else unassigned.append(a["path"]))
assert not unassigned, "Dart files with no chapter:\n" + "\n".join(unassigned)


# ---------------------------------------------------------------- legacy docs
def legacy_units():
    names = subprocess.run(["git", "-C", ROOT, "ls-tree", "--name-only", f"{LEGACY_COMMIT}:docs"],
                           capture_output=True, text=True, check=True).stdout.split()
    units = []
    for n in names:
        if not n.endswith(".md"):
            continue
        txt = subprocess.run(["git", "-C", ROOT, "show", f"{LEGACY_COMMIT}:docs/{n}"],
                             capture_output=True, text=True, check=True).stdout
        tag = n.split("-")[0] if n[0].isdigit() else n.split(".")[0]
        cur_id, cur = None, []
        for line in txt.split("\n"):
            m = re.match(r"^(##|###) (\d+(?:\.\d+)?)\.? ", line)
            if m:
                if cur_id:
                    units.append((f"{tag}:{cur_id}", "\n".join(cur).strip()))
                cur_id, cur = m.group(2), [line]
            elif cur_id:
                cur.append(line)
        if cur_id:
            units.append((f"{tag}:{cur_id}", "\n".join(cur).strip()))
    return units


NEW_NAMES = {c["num"]: f"{c['num']:02d}-{c['slug']}.md" for c in CHAPTERS}
OLD_DOC_TO_NEW = {o: NEW_NAMES[n] for o, n in {"00": 3, "01": 3, "02": 6, "03": 8, "04": 12, "05": 13, "06": 16,
                                                  "07": 18, "08": 20, "09": 25, "10": 27}.items()}
LEGACY = defaultdict(list)
for uid, body in legacy_units():
    if uid in LEGACY_MAP:
        tgt = LEGACY_MAP[uid]
    elif uid.split(".")[0] in LEGACY_MAP:  # unit "07:2.1" falls back to "07:2"
        tgt = LEGACY_MAP[uid.split(".")[0]]
    else:
        raise SystemExit(f"legacy section {uid} has no target chapter in LEGACY_MAP")
    if tgt is None:
        continue  # explicitly superseded by generated content
    if isinstance(tgt, dict):  # split a bullet list by bullet label
        for line in body.split("\n"):
            for label, ch in tgt.items():
                if line.startswith(f"- **{label}"):
                    LEGACY[ch].append((uid, line))
        continue
    body = re.sub(r"^#{2,3} ", "#### ", body, flags=re.M)
    body = re.sub(r"\b(\d\d)-[a-z0-9-]+\.md", lambda m: OLD_DOC_TO_NEW.get(m.group(1), m.group(0)), body)
    LEGACY[tgt].append((uid, body))


# ---------------------------------------------------------------- rendering
def md_file_section(a, ch):
    out = []
    pub = [d for d in a["decls"] if not d[1].startswith("_")]
    main = pub[0][1] if pub else pascal(os.path.basename(a["path"])[:-5])
    target = KT_DECL.get(main) or f"{ch['kt']}/{pascal(os.path.basename(a['path'])[:-5])}.kt"
    out.append(f"### `{a['path']}`\n")
    out.append(f"- **Size:** {a['lines']} lines · **Kotlin target:** `{target}`")
    out.append("- [ ] Ported  - [ ] Every value below matches  - [ ] Checked on device next to the Flutter build\n")
    if a["decls"]:
        out.append("| Declaration | Kind | Signature | Kotlin |\n| --- | --- | --- | --- |")
        for kind, name, rest in a["decls"]:
            st = "— private, fold into owner" if name.startswith("_") else kt_status(name)
            out.append(f"| `{name}` | {kind} | `{rest.replace('|', '¦')}` | {st} |")
        out.append("")
    for name, vals in a["enums"]:
        out.append(f"- **enum `{name}`** ({len(vals)}): " + ", ".join(f"`{v}`" for v in vals))
    if a["strings"]:
        out.append("- **Strings (l10n key → English):** " + "; ".join(
            f"`{k}` “{squash(str(L10N[k]), 70)}”" for k in a["strings"]))
    for lbl, key in (("URLs", "urls"), ("Platform channels", "chans"), ("Native methods invoked", "invokes")):
        if a[key]:
            out.append(f"- **{lbl}:** " + ", ".join(f"`{u}`" for u in a[key]))
    if a["store"]:
        out.append("- **JSON store:** " + ", ".join(f"`{op}('{k}')`" for op, k in a["store"]))
    for lbl, key in (("Blur · gradient · shadow · shader effects", "effects"), ("Routes · sheets · dialogs", "nav"),
                     ("Motion (durations · curves · springs · tweens)", "motion"), ("Haptics", "haptics"),
                     ("Design values (colors · spacing · radii · type · sizes)", "design")):
        if a[key]:
            out.append(f"\n**{lbl}** ({len(a[key])})\n```text")
            out += [f"L{ln:<5} {s}" for ln, s in a[key]]
            out.append("```")
    out.append("")
    return "\n".join(out)


def write(num, name, body):
    path = os.path.join(DOCS, f"{num:02d}-{name}.md")
    with open(path, "w", encoding="utf-8") as f:
        f.write(body.rstrip() + "\n")
    return path


def header(ch):
    nav = f"[← Index](00-index-and-how-to-use.md) · [Execution plan](01-execution-plan.md) · [QA](34-verification-qa-and-acceptance.md)"
    return f"# {ch['num']:02d} — {ch['title']}\n\n{nav}\n\n> Generated by `docs/tools/gen_docs.py` from `looper_music` — edit `docs/tools/chapters.py`, then re-run. Hand edits here are overwritten.\n\n"


def chapter_doc(ch):
    files = BY_CH.get(ch["num"], [])
    s = header(ch)
    intro = ch["intro"].strip()
    s += (intro if intro.startswith(("##", ">")) else f"## 1. Scope\n\n{intro}") + f"\n\n- **Kotlin package:** `{ch['kt']}`\n"
    if files:
        decl_pub = [d[1] for a in files for d in a["decls"] if not d[1].startswith("_")]
        done = sum(1 for n in decl_pub if not kt_status(n).startswith("❌"))
        s += f"- **Source files:** {len(files)} ({sum(a['lines'] for a in files):,} lines) · **Public declarations found in Kotlin:** {done}/{len(decl_pub)}\n"
    s += "\n"
    if ch.get("rules"):
        s += "## 2. Porting rules for this area\n\n" + "\n".join(f"- {r}" for r in ch["rules"]) + "\n\n"
    if LEGACY.get(ch["num"]):
        s += "## 3. Curated spec (carried over from the previous docs; re-check numbers against the file sections below)\n\n"
        s += "\n\n".join(f"<!-- legacy {uid} -->\n{body}" for uid, body in LEGACY[ch["num"]]) + "\n\n"
    extra = ch.get("extra")
    if extra:
        s += globals()[extra]() + "\n\n"
    if files:
        s += "## 4. File map\n\n| Dart source | Lines | Kotlin status of main declaration |\n| --- | --- | --- |\n"
        for a in files:
            pub = [d[1] for d in a["decls"] if not d[1].startswith("_")]
            s += f"| `{a['path']}` | {a['lines']} | {kt_status(pub[0]) if pub else '— (no public declaration)'} |\n"
        s += "\n## 5. File-by-file inventory\n\n" + "\n".join(md_file_section(a, ch) for a in files)
    return s


# ---------------------------------------------------------------- special sections
def parse_defaults():
    t = strip_comments(rd(os.path.join(SRC, "lib/features/settings/domain/app_defaults.dart")))
    out = {}
    for m in re.finditer(r"static const ([\w<>?, ]+?)\s+(\w+)\s*=\s*", t):
        i, depth = m.end(), 0
        for k in range(i, len(t)):
            c = t[k]
            if c in "([{":
                depth += 1
            elif c in ")]}":
                depth -= 1
            elif c == ";" and depth == 0:
                out[m.group(2)] = (m.group(1).strip(), squash(t[i:k], 400))
                break
    return out


def isar_collections():
    t = rd(os.path.join(SRC, "lib/features/library/domain/models/models.dart"))
    cols = []
    for m in re.finditer(r"@collection\s*class (\w+)\s*\{", t):
        b, depth = m.end() - 1, 0
        for k in range(b, len(t)):
            depth += {"{": 1, "}": -1}.get(t[k], 0)
            if depth == 0:
                break
        body, fields, doc = t[b + 1 : k], [], []
        for line in body.split("\n"):
            ls = line.strip()
            if ls.startswith("///") or ls.startswith("//"):
                doc.append(ls.lstrip("/ ").strip())
                continue
            fm = re.match(r"(?:@\w+(?:\([^)]*\))?\s*)*(?:late\s+|final\s+)?([\w<>?,]+(?:<[^>]*>)?\??)\s+(\w+)\s*(?:=\s*([^;]+))?;\s*(?://\s*(.*))?$", ls)
            if fm and fm.group(1) not in ("return", "get"):
                fields.append((fm.group(2), fm.group(1), (fm.group(3) or "").strip(), " ".join(doc + ([fm.group(4)] if fm.group(4) else []))))
            doc = [] if ls else doc
        cols.append((m.group(1), fields))
    return cols


def section_tokens():
    s = "## Token values (every `static const` in `lib/core/theme` and `lib/core/utils/ui_utils.dart`)\n\nResolve names such as `AppRadius.x4l` or `AppSpacing.s6` in other docs with this table. Kotlin = the name exists in Kotlin sources.\n\n| Token | Type | Value | Kotlin |\n| --- | --- | --- | --- |\n"
    files = sorted(os.path.join(SRC, "lib/core/theme", f) for f in os.listdir(os.path.join(SRC, "lib/core/theme")) if f.endswith(".dart"))
    for p in files + [os.path.join(SRC, "lib/core/utils/ui_utils.dart")]:
        t = strip_comments(rd(p))
        cls = None
        for m in re.finditer(r"(?:^|\n)\s*(?:abstract\s+)?(?:final\s+)?class (\w+)|static const ([\w<>?, ]+?\s+)?(\w+)\s*=\s*", t):
            if m.group(1):
                cls = m.group(1)
                continue
            i, depth = m.end(), 0
            for k in range(i, len(t)):
                c = t[k]
                depth += 1 if c in "([{" else -1 if c in ")]}" else 0
                if c == ";" and depth == 0:
                    break
            s += f"| `{cls}.{m.group(3)}` | `{(m.group(2) or 'inferred').strip()}` | `{squash(t[i:k], 200).replace('|', '¦')}` | {'✅' if kt_word(m.group(3)) else '❌'} |\n"
    return s


def section_settings_model():
    d = parse_defaults()
    s = "## Settings model — every persisted field\n\n"
    for name, fields in isar_collections():
        if name != "AppSettings":
            continue
        s += f"`AppSettings` has **{len(fields)}** fields. Each becomes a typed DataStore key in `SettingsRepository` (same name, same default, same nullable-means-default rule). Kotlin column = field name found anywhere in Kotlin sources.\n\n"
        s += "| # | Field | Dart type | Default | Resolved default | Notes | Kotlin |\n| --- | --- | --- | --- | --- | --- | --- |\n"
        for i, (fname, ftype, dflt, note) in enumerate(fields, 1):
            res = ""
            dm = re.fullmatch(r"AppDefaults\.(\w+)", dflt)
            if dm and dm.group(1) in d:
                res = d[dm.group(1)][1]
            s += f"| {i} | `{fname}` | `{ftype}` | `{dflt or '—'}` | `{res.replace('|', '¦')}` | {squash(note, 200).replace('|', '¦')} | {'✅' if kt_word(fname) else '❌'} |\n"
    s += f"\n## `AppDefaults` — all {len(d)} constants\n\n| Constant | Type | Value | Kotlin |\n| --- | --- | --- | --- |\n"
    for k, (ty, v) in d.items():
        s += f"| `{k}` | `{ty}` | `{v.replace('|', '¦')}` | {'✅' if kt_word(k) else '❌'} |\n"
    return s


def section_db_model():
    s = "## Isar collections → Room entities (every field)\n\n"
    for name, fields in isar_collections():
        if name == "AppSettings":
            s += "`AppSettings` is ported to DataStore, see [26](26-settings-model-defaults-and-visibility.md).\n\n"
            continue
        s += f"### `{name}` ({len(fields)} fields) → `@Entity {name}Entity`\n\n| Field | Dart type | Default | Notes | Kotlin |\n| --- | --- | --- | --- | --- |\n"
        for fname, ftype, dflt, note in fields:
            s += f"| `{fname}` | `{ftype}` | `{dflt or '—'}` | {squash(note, 160).replace('|', '¦')} | {'✅' if kt_word(fname) else '❌'} |\n"
        s += "\n"
    return s


def section_settings_ui():
    p = os.path.join(SRC, "lib/features/settings/presentation/screens/settings_category_screen.dart")
    lines = rd(p).split("\n")
    s = "## Category → tile tree (exact order and visibility conditions)\n\nCopied from `settings_category_screen.dart`: every line naming a section or a tile, with its `if` guard. The Kotlin `SettingsCategoryScreen` must render the same tiles in the same order behind the same conditions.\n\n```dart\n"
    for i, l in enumerate(lines, 1):
        if re.search(r"case |title:|Tile\(|Slider\(|Card\(|demo\(|sub\(|if \(|tiles:", l):
            s += f"L{i:<4} {l.rstrip()}\n"
    s += "```\n\n## Tile catalog (every settings tile widget)\n\n| Tile class | File | Widget kind | Title / subtitle strings | Settings fields read | Setter calls | Kotlin |\n| --- | --- | --- | --- | --- | --- | --- |\n"
    fields = {f[0] for n, fs in isar_collections() if n == "AppSettings" for f in fs}
    tdir = os.path.join(SRC, "lib/features/settings/presentation")
    tile_files = sorted(os.path.join(d, f) for d, _, fs in os.walk(tdir) for f in fs if f.endswith(".dart") and not f.endswith(".g.dart"))
    tile_files += [os.path.join(SRC, "lib/features/online/presentation/online_settings_tiles.dart")]
    for p in tile_files:
        t = strip_comments(rd(p))
        parts = re.split(r"\n(?=class \w+)", t)
        for part in parts:
            m = re.match(r"class (\w+)", part)
            if not m or m.group(1).startswith("_") or not re.search(r"Tile|Slider|Card|Picker|Row|Section|Button|Sheet", m.group(1)):
                continue
            kinds = sorted(set(re.findall(r"\b(Settings\w*Tile|ListTile|SwitchListTile|Slider|SegmentedButton|DropdownButton\w*|\w+Picker|Switch)\b", part)))
            strs = [k for k in dict.fromkeys(L10N_RX.findall(part)) if k in L10N]
            rd_fields = sorted(set(re.findall(r"\b(?:s|settings|st|state)\.(\w+)", part)) & fields)
            setters = sorted(set(re.findall(r"\.((?:set|toggle|update)\w+)\(", part)))
            s += (f"| `{m.group(1)}` | `{os.path.relpath(p, SRC)}` | {', '.join(kinds) or '—'} | "
                  + "; ".join(f"“{squash(str(L10N[k]), 60)}”" for k in strs[:4]).replace("|", "¦")
                  + f" | {', '.join(f'`{x}`' for x in rd_fields)} | {', '.join(f'`{x}`' for x in setters)} | {kt_status(m.group(1))} |\n")
    return s


def section_assets():
    s = "## Every asset file\n\nKotlin column: the same relative path exists under `app/src/main/assets/` (shaders: ported into `ui/shaders/LooperShaders.kt` as AGSL).\n\n| Asset | Bytes | Used in Dart files | Kotlin |\n| --- | --- | --- | --- |\n"
    corpus = {a["path"]: rd(os.path.join(SRC, a["path"])) for a in ANALYSES}
    for base in ("assets", "media/shaders"):
        for d, _, fs in sorted(os.walk(os.path.join(SRC, base))):
            for f in sorted(fs):
                p = os.path.join(d, f)
                r = rel(p)
                users = [k for k, v in corpus.items() if f in v]
                kt = os.path.exists(os.path.join(KT_ROOT, "main", r)) or os.path.exists(os.path.join(KT_ROOT, "main", r.replace("media/", "assets/")))
                s += f"| `{r}` | {os.path.getsize(p):,} | {len(users)} {'(' + ', '.join('`'+os.path.basename(u)+'`' for u in users[:3]) + ')' if users else ''} | {'✅' if kt else '❌'} |\n"
    pub = rd(os.path.join(SRC, "pubspec.yaml"))
    fonts = pub[pub.find("  fonts:"):]
    s += "\n## Font families declared in `pubspec.yaml` (family · file · weight · style)\n\n```yaml\n" + fonts.strip() + "\n```\n"
    for sh in ("player_gradient.frag", "ambient_noise.frag"):
        s += f"\n## Shader source `media/shaders/{sh}` (port line-for-line to AGSL)\n\n```glsl\n{rd(os.path.join(SRC, 'media/shaders', sh)).strip()}\n```\n"
    return s


def section_l10n():
    arbs = sorted(f for f in os.listdir(os.path.join(SRC, "lib/l10n")) if f.endswith(".arb"))
    corpus = "\n".join(rd(os.path.join(SRC, a["path"])) for a in ANALYSES)
    s = "## Locales\n\n| ARB | Keys | Android `values-*` folder |\n| --- | --- | --- |\n"
    for f in arbs:
        loc = f[4:-4]
        n = sum(1 for k in json.loads(rd(os.path.join(SRC, "lib/l10n", f))) if not k.startswith("@"))
        s += f"| `{f}` | {n} | `values{'' if loc == 'en' else '-' + loc}` |\n"
    s += f"\n## All {len(L10N)} English keys\n\nPort each to `strings.xml` as `snake_case(key)`; ICU placeholders `{{name}}` become `%1$s` etc. Kotlin = key present in `res/values/strings.xml` (camel or snake).\n\n| Key | English | Used in # files | Kotlin |\n| --- | --- | --- | --- |\n"
    for k, v in L10N.items():
        snake = re.sub(r"(?<!^)(?=[A-Z])", "_", k).lower()
        uses = len(re.findall(r"\." + k + r"\b", corpus))
        ok = f'name="{k}"' in KT_STRINGS or f'name="{snake}"' in KT_STRINGS
        s += f"| `{k}` | {squash(str(v), 120).replace('|', '¦')} | {uses} | {'✅' if ok else '❌'} |\n"
    return s


def section_index(key, title, note):
    rows = [(a["path"], ln, s) for a in ANALYSES for ln, s in a[key]]
    c = Counter(re.sub(r"\(.*", "", s) for _, _, s in rows)
    s = f"## {title}\n\n{note}\n\n**Totals by construct:** " + ", ".join(f"`{k}` ×{v}" for k, v in c.most_common()) + "\n\n"
    by = defaultdict(list)
    for p, ln, x in rows:
        by[p].append((ln, x))
    for p, items in by.items():
        ch = chapter_of(p)
        s += f"### `{p}` → doc {ch:02d}\n```text\n" + "\n".join(f"L{ln:<5} {x}" for ln, x in items) + "\n```\n"
    return s


def section_effects():
    return section_index("effects", "Every blur, glass, gradient, shadow, shader-mask and shader use",
                         "Each line is one effect to recreate. Compose mapping: `ImageFilter.blur(σ)`/`BackdropFilter` → `Modifier.blur(σ.dp)` on API 31+ or `RenderEffect.createBlurEffect` (backdrop: blur a captured snapshot of the layer behind, see doc 03 SmoothBlur rule); `LinearGradient/RadialGradient/SweepGradient` → `Brush.linear/radial/sweepGradient` with identical colors+stops; `BoxShadow` → `Modifier.shadow` or `drawBehind` with `Paint.setShadowLayer` for exact blur/spread/offset; `ShaderMask` → `graphicsLayer(compositingStrategy = Offscreen)` + `drawWithContent { drawContent(); drawRect(brush, blendMode = DstIn) }`; `.frag` → AGSL `RuntimeShader` (API 33+) with gradient fallback.")


def section_motion():
    s = section_index("motion", "Every duration, curve, spring and tween", "Map 1:1: `Duration(milliseconds: n)` → `tween(n)`/`delay`; `Curves.easeOutCubic` → `CubicBezierEasing(0.33f,1f,0.68f,1f)` (use the Flutter curve's published control points; keep a `FlutterCurves.kt` table); `SpringDescription(mass, stiffness, damping)` → `spring(dampingRatio = damping / (2*sqrt(stiffness*mass)), stiffness)`. Never round values.")
    s += "\n" + section_index("haptics", "Every haptic call", "Map through `platform/TouchHaptics.kt` with the same named effect at the same moment (press, release, tick, reorder, success, error).")
    return s


def section_network():
    s = "## Every URL literal\n\n| URL | Files |\n| --- | --- |\n"
    urls = defaultdict(set)
    for a in ANALYSES:
        for u in a["urls"]:
            urls[u].add(a["path"])
    for u in sorted(urls):
        s += f"| `{u}` | {', '.join('`'+p+'`' for p in sorted(urls[u]))} |\n"
    s += "\n## Local JSON store keys (`LocalJsonStore` → `AppJsonStore`, file `filesDir/local_prefs/<key>.json`)\n\n| Key | Operations · files |\n| --- | --- |\n"
    keys = defaultdict(set)
    for a in ANALYSES:
        for op, k in a["store"]:
            keys[k].add(f"{op} `{os.path.basename(a['path'])}`")
    for k in sorted(keys):
        s += f"| `{k}` | {', '.join(sorted(keys[k]))} |\n"
    s += "\n## Platform channels (Dart side) and the native methods they call\n\nIn Kotlin these become direct calls into the `platform/` classes; no channel layer.\n\n| Channel | Dart files | Methods invoked |\n| --- | --- | --- |\n"
    for a in ANALYSES:
        for c in a["chans"]:
            s += f"| `{c}` | `{a['path']}` | {', '.join('`'+m+'`' for m in a['invokes'])} |\n"
    return s


def section_native():
    s = "## Native Android source (`android/app/src`)\n\nPort each file into `platform/` (or the listed target); the Kotlin column checks the top-level class exists.\n\n| File | Lines | Classes / objects | Channel methods handled | Kotlin |\n| --- | --- | --- | --- | --- |\n"
    for d, _, fs in sorted(os.walk(os.path.join(SRC, "android/app/src"))):
        for f in sorted(fs):
            if not f.endswith(".kt") or "GeneratedPlugin" in f:
                continue
            t = rd(os.path.join(d, f))
            cls = re.findall(r"^(?:class|object|internal object|private class|internal class)\s+(\w+)", t, re.M)
            meths = sorted(set(re.findall(r'^\s*"(\w+)"\s*(?:,\s*"\w+"\s*)*->', t, re.M)))
            s += f"| `{rel(os.path.join(d, f))}` | {t.count(chr(10))} | {', '.join('`'+c+'`' for c in cls)} | {', '.join('`'+m+'`' for m in meths)} | {kt_status(cls[0]) if cls else '—'} |\n"
    man = rd(os.path.join(SRC, "android/app/src/main/AndroidManifest.xml"))
    s += "\n## AndroidManifest components & permissions (must all exist in `app/src/main/AndroidManifest.xml`)\n\n| Kind | Name | Kotlin manifest |\n| --- | --- | --- |\n"
    kman = rd(os.path.join(KT_ROOT, "main/AndroidManifest.xml"))
    for kind, name in re.findall(r"<(uses-permission|activity-alias|activity|service|receiver|provider|meta-data)\b[^>]*?android:name=\"([^\"]+)\"", man):
        short = name.split(".")[-1]
        s += f"| {kind} | `{name}` | {'✅' if short in kman else '❌'} |\n"
    s += "\n## Resource files (layouts · widget infos · drawables · values)\n\n| File | Kotlin |\n| --- | --- |\n"
    res = os.path.join(SRC, "android/app/src/main/res")
    for d, _, fs in sorted(os.walk(res)):
        if "mipmap" in d:
            continue
        for f in sorted(fs):
            r = os.path.relpath(os.path.join(d, f), res)
            s += f"| `res/{r}` | {'✅' if os.path.exists(os.path.join(KT_ROOT, 'main/res', r)) else '❌'} |\n"
    for g in ("android/app/build.gradle.kts", "android/app/build.gradle"):
        if os.path.exists(os.path.join(SRC, g)):
            s += f"\n## Flutter Android build config `{g}` (flavors, SDKs, signing to mirror)\n\n```kotlin\n{rd(os.path.join(SRC, g)).strip()}\n```\n"
    return s


def section_deps():
    pub = rd(os.path.join(SRC, "pubspec.yaml"))
    deps = re.findall(r"^  (\w+):", pub[pub.find("dependencies:"):pub.find("dev_dependencies:")], re.M)
    s = "## Dependency mapping (`pubspec.yaml` → Kotlin)\n\n| Flutter package | Kotlin / Android replacement |\n| --- | --- |\n"
    missing = [d for d in deps if d not in DEP_MAP]
    assert not missing, f"add these packages to DEP_MAP: {missing}"
    for d in deps:
        s += f"| `{d}` | {DEP_MAP[d]} |\n"
    return s


def section_counts():
    s = "## Coverage counts (regenerated each run)\n\n| Doc | Dart files | Lines | Public decls | Found in Kotlin | Effects | Motion | Design values | Strings |\n| --- | --- | --- | --- | --- | --- | --- | --- | --- |\n"
    tot = Counter()
    for ch in CHAPTERS:
        fs = BY_CH.get(ch["num"], [])
        pub = [d[1] for a in fs for d in a["decls"] if not d[1].startswith("_")]
        row = Counter(files=len(fs), lines=sum(a["lines"] for a in fs), pub=len(pub),
                      found=sum(1 for n in pub if not kt_status(n).startswith("❌")),
                      eff=sum(len(a["effects"]) for a in fs), mot=sum(len(a["motion"]) for a in fs),
                      des=sum(len(a["design"]) for a in fs), strs=sum(len(a["strings"]) for a in fs))
        tot += row
        s += f"| [{ch['num']:02d}]({ch['num']:02d}-{ch['slug']}.md) {ch['title']} | {row['files']} | {row['lines']:,} | {row['pub']} | {row['found']} | {row['eff']} | {row['mot']} | {row['des']} | {row['strs']} |\n"
    s += f"| **Total** | **{tot['files']}** | **{tot['lines']:,}** | **{tot['pub']}** | **{tot['found']}** | **{tot['eff']}** | **{tot['mot']}** | **{tot['des']}** | **{tot['strs']}** |\n"
    assert tot["files"] == len(DART), "every Dart file must be in exactly one chapter"
    return s


# ---------------------------------------------------------------- main
def main():
    # remove previous generated chapters so renamed slugs do not linger
    for f in os.listdir(DOCS):
        if re.match(r"\d\d-.*\.md$", f) or f == "README.md":
            os.remove(os.path.join(DOCS, f))
    for ch in CHAPTERS:
        write(ch["num"], ch["slug"], chapter_doc(ch))
    print(f"wrote {len(CHAPTERS)} docs from {len(DART)} Dart files; legacy units placed: {sum(len(v) for v in LEGACY.values())}")


if __name__ == "__main__":
    main()
