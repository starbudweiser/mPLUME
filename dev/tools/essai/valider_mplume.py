#!/usr/bin/env python3
"""Valide un fichier .mplume contre le contrat avec mFONTS (format 1).

Le jeu de caractères et les phrases sont relus dans TypoTemplate.swift de mFONTS (source unique).
Usage : valider_mplume.py fichier.mplume [chemin/TypoTemplate.swift]
Sortie 0 si valide ; sinon la liste des écarts.
"""
import json, math, re, sys

TEMPLATE = "/Volumes/OWC 6To/TAF/DEV/APPLICATIONS/mFONTS/Sources/TypoTemplate.swift"


def swift_str(s):
    return re.sub(r"\\u\{([0-9A-Fa-f]+)\}", lambda m: chr(int(m.group(1), 16)), s).replace('\\\\', '\\').replace('\\"', '"')


def template(path):
    src = open(path, encoding="utf-8").read()
    def arr(name):
        m = re.search(r"static let %s = \[(.*?)\]\n" % name, src)
        return [swift_str(x) for x in re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))]
    def chars(name):
        return list(re.search(r'static let %s = "([^"]*)"' % name, src).group(1))
    accented = re.search(r'static let accented = "([^"]*)"', src).group(1).split(" ")
    allowed = set(chars("lower") + chars("upper") + chars("digits") + accented + arr("marks") + arr("punctuation") + arr("symbols") + ["À", "É", "Ç", "Œ"])
    block = re.search(r"static let sentences.*?= \[(.*?)\n    \]", src, re.S).group(1)
    sentences = {}
    for lang, body in re.findall(r'"(\w\w)": \[(.*?)\]', block, re.S):
        sentences[lang] = [swift_str(x) for x in re.findall(r'"((?:[^"\\]|\\.)*)"', body)]
    return allowed, sentences


def main():
    path = sys.argv[1]
    allowed, sentences = template(sys.argv[2] if len(sys.argv) > 2 else TEMPLATE)
    errs = []
    raw = open(path, "rb").read()
    if raw.startswith(b"\xef\xbb\xbf"):
        errs.append("BOM UTF-8 en tête")
    d = json.loads(raw.decode("utf-8"))
    num = lambda v: isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)
    keys = {"format", "version", "template", "lang", "name", "device", "pen", "glyphs", "text", "metrics"}
    if set(d) != keys:
        errs.append("clés de tête : %s" % sorted(set(d) ^ keys))
    if d.get("format") != "mplume": errs.append("format")
    if d.get("version") != 1: errs.append("version")
    if d.get("template") != 1: errs.append("template")
    if d.get("lang") not in sentences: errs.append("lang")
    if not isinstance(d.get("name"), str) or not d["name"].strip(): errs.append("name")
    dev = d.get("device", {})
    if set(dev) != {"model", "dpi"} or not isinstance(dev.get("model"), str) or not isinstance(dev.get("dpi"), int): errs.append("device")
    pen = d.get("pen", {})
    if set(pen) != {"widthMM", "pressureMean", "xHeightMM"} or not all(num(v) and v > 0 for v in pen.values()) or not 0 < pen.get("pressureMean", 0) <= 1:
        errs.append("pen : %s" % pen)
    if d.get("metrics") != {"baselineMM": 0, "xHeightMM": 6, "capHeightMM": 9, "descenderMM": 4}: errs.append("metrics")

    points = 0
    def strokes(where, ss):
        nonlocal points
        if not isinstance(ss, list) or not ss: errs.append(where + " : strokes vide"); return
        for i, s in enumerate(ss):
            if not isinstance(s, list) or not s: errs.append("%s trait %d vide" % (where, i)); continue
            last = -1
            for j, p in enumerate(s):
                points += 1
                if not (isinstance(p, list) and len(p) == 5 and all(num(v) for v in p)):
                    errs.append("%s trait %d point %d : %r" % (where, i, j, p)); continue
                x, y, t, pr, tilt = p
                if j == 0 and t != 0: errs.append("%s trait %d : t ne commence pas à 0" % (where, i))
                if not isinstance(t, int) or t < last: errs.append("%s trait %d point %d : t %r" % (where, i, j, t))
                last = t if isinstance(t, int) else last
                if not 0 <= pr <= 1: errs.append("%s pression %r" % (where, pr))
                if not -90 <= tilt <= 90: errs.append("%s inclinaison %r" % (where, tilt))
                if not (-60 <= x <= 400 and -60 <= y <= 60): errs.append("%s point hors cadre %r" % (where, p))

    seen = {}
    for g in d.get("glyphs", []):
        if set(g) != {"char", "traces"}: errs.append("glyphe : clés %s" % sorted(g)); continue
        c = g["char"]
        if c not in allowed: errs.append("caractère hors gabarit : %r" % c)
        seen[c] = seen.get(c, 0) + 1
        if not 1 <= len(g["traces"]) <= 3: errs.append("%r : %d tracés" % (c, len(g["traces"])))
        for k, tr in enumerate(g["traces"]):
            if set(tr) != {"strokes"}: errs.append("%r tracé %d : clés" % (c, k))
            strokes("%r tracé %d" % (c, k), tr.get("strokes"))
    for c, n in seen.items():
        if n > (2 if c in "east" else 1): errs.append("%r présent %d fois" % (c, n))
    texts = d.get("text", [])
    if len(texts) > 8: errs.append("plus de 8 lignes de texte")
    for i, t in enumerate(texts):
        if set(t) != {"model", "strokes"}: errs.append("texte %d : clés" % i); continue
        if t["model"] is not None and t["model"] not in sentences.get(d.get("lang"), []): errs.append("texte %d : modèle inconnu %r" % (i, t["model"]))
        strokes("texte %d" % i, t["strokes"])
    if errs:
        print("INVALIDE (%d écarts)" % len(errs)); [print(" -", e) for e in errs[:40]]; sys.exit(1)
    print("VALIDE · %s · %d glyphes (%d caractères distincts) · %d lignes de texte · %d points · %.1f Ko"
          % (d["lang"], len(d["glyphs"]), len(seen), len(texts), points, len(raw) / 1024))


if __name__ == "__main__":
    main()
