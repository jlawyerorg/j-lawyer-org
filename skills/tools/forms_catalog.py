#!/usr/bin/env python3
"""Reads the case-form plugins (Falldatenblätter) of the j-lawyer-forms repository.

A form's placeholders are <prefix of the form instance> + the name of every Swing component whose
name starts with "_" (FormsLib.collectComponents). The default prefix is the form's `placeholder`
attribute in src/j-lawyer-forms.xml; the user may change it per case.

Used by generate_catalog.py. Standalone for a quick look:
    python3 skills/tools/forms_catalog.py [FORMS_DIR] [FORM_ID]
"""
import json
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
FORMS_DIR = os.environ.get("JLAWYER_FORMS_DIR") or os.path.join(os.path.dirname(ROOT), "j-lawyer-forms")
CURATED_JSON = os.path.join(os.path.dirname(os.path.abspath(__file__)), "falldatenblaetter.json")

NAME_START_RE = re.compile(r"""\bname\s*:\s*(?=["'])""")
STR = r'''(?:"((?:[^"\\]|\\.)*)"|'((?:[^'\\]|\\.)*)')'''
BORDER_RE = re.compile(r"titledBorder\s*\(\s*title\s*:\s*" + STR)
ROW_RE = re.compile(r"\btr\s*\{")
LABEL_RE = re.compile(r"\blabel\s*\(\s*text\s*:\s*" + STR)
DYNAMIC_RE = re.compile(r"\bname\s*:\s*(?!name\b)[A-Za-z(]|\.setName\(")
# (1..3).each { index ->   (0..(ANZ_KINDER - 1)).each { int i ->   (1..<N).each { i ->
LOOP_RE = re.compile(r"\(\s*\(?\s*(\w+)\s*\.\.(<?)\s*\(?\s*(\w+)\s*(?:-\s*(\d+))?\s*\)?\s*\)\s*\.each\s*(\{)\s*(?:\w+\s+)?(\w+)\s*->")
DERIVED_RE = re.compile(r"\b(?:int|def)\s+(\w+)\s*=\s*(\w+)\s*\+\s*(\d+)")
INTERP_RE = re.compile(r"\$\{\s*(\w+)\s*\}|\$(\w+)")
CLOSURE_RE = re.compile(r"\bClosure\s+(\w+)\s*=\s*\{\s*([^-{}]*?)->")


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def unquote(m):
    s = m.group(1) if m.group(1) is not None else m.group(2)
    return s.replace('\\"', '"').replace("\\'", "'").replace("\\n", " ").strip()


def scan(src):
    """One pass over Groovy source. Returns (mask, spans): mask has strings and comments blanked
    (same length as src), spans maps the offset of every '(' / '{' to the offset of its ')' / '}'."""
    out = list(src)
    spans, stack, bstack = {}, [], []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i)
            j = n if j < 0 else j
            out[i:j] = " " * (j - i)
            i = j
            continue
        if src.startswith("/*", i):
            j = src.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out[i:j] = " " * (j - i)
            i = j
            continue
        if c in "\"'":
            q = src[i:i + 3] if src[i:i + 3] in ('"""', "'''") else c
            j = i + len(q)
            while j < n and not src.startswith(q, j):
                j += 2 if src[j] == "\\" else 1
            j = min(n, j + len(q))
            out[i + 1:j - 1] = " " * max(0, j - i - 2)
            i = j
            continue
        if c in "({":
            (stack if c == "(" else bstack).append(i)
        elif c == ")" and stack:
            spans[stack.pop()] = i
        elif c == "}" and bstack:
            spans[bstack.pop()] = i
        i += 1
    return "".join(out), spans


def top_level(mask, start, end):
    """Text of src[start:end] in which nested (), {} contents are blanked - [] stays (items: [...])."""
    out, depth = [], 0
    for k in range(start, end):
        c = mask[k]
        if c in "({":
            depth += 1
            out.append(c if depth == 1 else " ")
            continue
        if c in ")}":
            out.append(c if depth == 1 else " ")
            depth = max(0, depth - 1)
            continue
        out.append(c if depth == 0 else " ")
    return "".join(out)


def expr_at(src, pos):
    """Parses a Groovy string expression like  "_KIND" + nr + "NAME"  or  "_BET${index}_ROLLE"  at pos.
    Returns a list of pieces: ("s", text) or ("v", variable)."""
    pieces, i, n = [], pos, len(src)
    while True:
        while i < n and src[i].isspace():
            i += 1
        if i < n and src[i] in "\"'":
            q, j, buf = src[i], i + 1, []
            while j < n and src[j] != q:
                if src[j] == "\\" and j + 1 < n:
                    buf.append(src[j + 1])
                    j += 2
                    continue
                buf.append(src[j])
                j += 1
            lit, i = "".join(buf), j + 1
            last = 0
            for m in (INTERP_RE.finditer(lit) if q == '"' else ()):
                if m.start() > last:
                    pieces.append(("s", lit[last:m.start()]))
                pieces.append(("v", m.group(1) or m.group(2)))
                last = m.end()
            if last < len(lit):
                pieces.append(("s", lit[last:]))
        else:
            m = re.compile(r"\w+").match(src, i)
            if not m:
                return pieces
            pieces.append(("v", m.group()))
            i = m.end()
        k = i
        while k < n and src[k].isspace():
            k += 1
        if k < n and src[k] == "+" and not src.startswith("++", k):
            i = k + 1
            continue
        return pieces


def render(pieces, combo):
    """String for one variable assignment; unknown variables stay as {name}."""
    return "".join(t if kind == "s" else str(combo.get(t, "{" + t + "}")) for kind, t in pieces).replace("\n", " ").strip()


def prop(src, args_mask, offset, key):
    """Pieces of `key: <string expression>` among the top-level arguments; src/args_mask aligned at offset."""
    m = re.search(r"\b" + key + r"\s*:\s*[\"']", args_mask)
    if not m:
        return None
    return expr_at(src, offset + m.end() - 1)


def items(src, args_mask, offset):
    m = re.search(r"\bitems\s*:\s*\[", args_mask)
    if not m:
        return None
    start = offset + m.end()
    depth, k = 1, start
    while k < len(src) and depth:
        depth += {"[": 1, "]": -1}.get(args_mask[k - offset] if k - offset < len(args_mask) else src[k], 0)
        k += 1
    vals = [unquote(v) for v in re.finditer(STR, src[start:k - 1])]
    return vals or None


def parse_ui(src):
    """Returns (fields, warnings) for one *_ui.groovy."""
    mask, spans = scan(src)
    borders = [(m.start(), unquote(m)) for m in BORDER_RE.finditer(src)]
    labels = [(m.start(), unquote(m)) for m in LABEL_RE.finditer(src) if unquote(m).strip(" :")]
    opens = sorted(o for o in spans if src[o] == "(")
    fields, seen, warnings = [], set(), []

    def const(token):
        if token.isdigit():
            return int(token)
        m = re.search(r"\b" + re.escape(token) + r"\s*=\s*(\d+)\b", mask)
        return int(m.group(1)) if m else None

    # loops (A..B).each { var -> ... } with their body span and derived variables (int nr = i + 1)
    loops = []
    for m in LOOP_RE.finditer(mask):
        lo, hi, brace = const(m.group(1)), const(m.group(3)), m.start(5)
        if lo is None or hi is None or brace not in spans:
            continue
        hi -= int(m.group(4) or 0) + (1 if m.group(2) else 0)
        body = (brace, spans[brace])
        loops.append((body, m.group(6), list(range(lo, hi + 1)), 0))
        for d in DERIVED_RE.finditer(mask, m.end(), min(body[1], m.end() + 400)):
            if d.group(2) == m.group(6):
                loops.append((body, d.group(1), list(range(lo, hi + 1)), int(d.group(3))))

    def env_at(pos):
        env = {}
        for (a, b), var, values, add_ in sorted(loops, key=lambda l: l[0][0]):
            if a < pos < b:
                env[var] = [v + add_ for v in values]
        return env

    def combos(pieces, env):
        """All variable assignments for the variables in pieces; None if one is not a loop variable."""
        names = []
        for kind, t in pieces:
            if kind == "v" and t not in names:
                names.append(t)
        if any(n not in env for n in names):
            return None
        result = [{}]
        for n in names:
            result = [dict(c, **{n: v}) for c in result for v in env[n]]
        return result

    def group_at(pos, combo):
        g = None
        for p, title in borders:
            if p > pos:
                break
            g = title
        if not g:
            return None
        if any((m.group(1) or m.group(2)) not in combo for m in INTERP_RE.finditer(g)):
            return None  # title of a repeated block the field is not part of
        g = INTERP_RE.sub(lambda m: str(combo[m.group(1) or m.group(2)]), g).rstrip(":").strip()
        return g or None

    def label_before(pos):
        """Text of the nearest preceding label(text: ...) - the caption in front of the field."""
        row = max((r.start() for r in ROW_RE.finditer(mask, max(0, pos - 3000), pos)), default=pos - 800)
        cand = [t for p, t in labels if min(row, pos - 400) < p < pos] or [t for p, t in labels if pos - 800 < p < pos]
        return cand[-1].rstrip(":").strip() if cand else None

    def add(name, typ, desc, ai, values, pos, combo):
        feld = name[1:]
        if not feld or feld in seen:
            return
        seen.add(feld)
        f = {"feld": feld, "typ": typ, "beschreibung": desc or ""}
        if ai and ai != desc:
            f["ki_hinweis"] = ai
        if values:
            f["werte"] = values
        if typ in ("checkBox", "radioButton"):
            f["werte"] = ["ja", "nein"]
        g = group_at(pos, combo)
        if g:
            f["gruppe"] = g
        fields.append(f)

    def line(pos):
        return src.count("\n", 0, pos) + 1

    for m in NAME_START_RE.finditer(mask):
        pieces = expr_at(src, m.end())
        if not pieces or pieces[0][0] != "s" or not pieces[0][1].startswith("_"):
            continue
        # innermost call containing the match
        best = None
        for o in opens:
            if o > m.start():
                break
            if spans[o] > m.start():
                best = o
        if best is None:
            continue
        ident = re.search(r"(\w+)\s*$", mask[max(0, best - 60):best])
        typ = ident.group(1) if ident else "?"
        args = top_level(mask, best + 1, spans[best])
        off = best + 1
        assignments = combos(pieces, env_at(m.start()))
        if assignments is None:
            warnings.append(f"Zeile {line(m.start())}: Komponentenname nicht auflösbar ({render(pieces, {})})")
            continue
        desc_p = prop(src, args, off, "clientPropertyJlawyerdescription")
        if not desc_p and typ in ("checkBox", "radioButton"):
            desc_p = prop(src, args, off, "text")
        ai_p = prop(src, args, off, "clientPropertyAiPromptDescription")
        vals = items(src, args, off)
        for combo in assignments:
            desc = render(desc_p, combo) if desc_p else None
            add(render(pieces, combo), typ, desc or label_before(m.start()),
                render(ai_p, combo) if ai_p else None, vals, m.start(), combo)

    # helper closures like  Closure dateCells = { String name, String description, ... -> textField(name: name ...) }
    for cm in CLOSURE_RE.finditer(mask):
        params = [p.strip().split()[-1] for p in cm.group(2).split(",") if p.strip()]
        if "name" not in params:
            continue
        call_re = re.compile(r"\b" + cm.group(1) + r"\s*\(")
        for call in call_re.finditer(mask, cm.end()):
            p = call.end() - 1
            if p not in spans:
                continue
            argtxt = src[p + 1:spans[p]]
            vals = [unquote(v) for v in re.finditer(STR, argtxt)]
            if len(vals) < len(params):
                continue
            a = dict(zip(params, vals))
            if not a["name"].startswith("_"):
                continue
            add(a["name"], "textField", a.get("description"), a.get("aiDescription"), None, call.start(), {})

    for dm in DYNAMIC_RE.finditer(mask):
        warnings.append(f"Zeile {line(dm.start())}: Komponentenname nicht literal ({src[dm.start():dm.start() + 30].strip()!r})")
    return fields, warnings


def registry(forms_dir):
    xml = read(os.path.join(forms_dir, "src", "j-lawyer-forms.xml"))
    xml = re.sub(r"<!--.*?-->", "", xml, flags=re.S)
    forms = []
    for m in re.finditer(r"<form\s([^>]*?)/?>", xml, re.S):
        a = dict(re.findall(r'(\w+)="([^"]*)"', m.group(1)))
        if a.get("type") == "plugin":
            a["dir"] = a["url"].rstrip("/").rsplit("/", 1)[1]
            forms.append(a)
    return forms


def parse_forms(forms_dir, curated):
    """Returns (forms, warnings). Raises ValueError if registry and curated file disagree."""
    excluded = curated.get("ausgeschlossen", {})
    entries = curated.get("formulare", {})
    reg = registry(forms_dir)
    ids = {f["id"] for f in reg}
    problems = [f"{i}: in falldatenblaetter.json, aber nicht in j-lawyer-forms.xml"
                for i in sorted((set(entries) | set(excluded)) - ids)]
    problems += [f"{i}: steht unter 'formulare' und 'ausgeschlossen'" for i in sorted(set(entries) & set(excluded))]
    result, warnings = [], []
    for f in reg:
        if f["id"] in excluded:
            continue
        if f["id"] not in entries:
            problems.append(f"{f['id']} ({f['name']}): neues Falldatenblatt - Eintrag in falldatenblaetter.json "
                            f"unter 'formulare' (fachliche Beschreibung) oder 'ausgeschlossen' anlegen")
            continue
        ui = os.path.join(forms_dir, "src", f["dir"], f["id"] + "_ui.groovy")
        if not os.path.exists(ui):
            problems.append(f"{f['id']}: {ui} fehlt")
            continue
        fields, warns = parse_ui(read(ui))
        c = entries[f["id"]]
        skip = [re.compile(r) for r in curated.get("felder_ausschliessen", []) + c.get("felder_ausschliessen", [])]
        fields = [x for x in fields if not any(r.search(x["feld"]) for r in skip)]
        known = {x["feld"] for x in fields}
        for x in c.get("extra_felder", []):
            if x["feld"] not in known:
                fields.append(x)
        if not fields:
            problems.append(f"{f['id']}: keine Felder gefunden - dynamisch? dann unter 'ausgeschlossen' eintragen")
        warnings += [f"{f['id']}: {w}" for w in warns if not c.get("dynamik_ok")]
        result.append({
            "id": f["id"], "name": f["name"], "praefix": f["placeholder"], "version": f["version"],
            "beschreibung": f.get("description", ""),
            "rechtsgebiet": c["rechtsgebiet"], "inhalt": c["inhalt"],
            "typische_dokumente": c.get("typische_dokumente", []),
            "erkennungsmerkmale": c.get("erkennungsmerkmale", []),
            **({"hinweis": c["hinweis"]} if c.get("hinweis") else {}),
            "felder": fields,
        })
    if problems:
        raise ValueError("\n".join(problems))
    return sorted(result, key=lambda x: x["praefix"]), warnings


if __name__ == "__main__":
    d = sys.argv[1] if len(sys.argv) > 1 else FORMS_DIR
    only = sys.argv[2] if len(sys.argv) > 2 else None
    for f in registry(d):
        if only and f["id"] != only:
            continue
        ui = os.path.join(d, "src", f["dir"], f["id"] + "_ui.groovy")
        if not os.path.exists(ui):
            continue
        fields, warns = parse_ui(read(ui))
        if only:
            print(json.dumps(fields, ensure_ascii=False, indent=1))
            for w in warns:
                print("WARNUNG", w, file=sys.stderr)
        else:
            nodesc = sum(1 for x in fields if not x["beschreibung"])
            print(f"{f['id']:18} {f['placeholder']:9} felder={len(fields):4} ohne_beschreibung={nodesc:3} warnungen={len(warns)}")
