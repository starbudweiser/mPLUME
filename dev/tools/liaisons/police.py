"""Lecture d'une police (fontTools) et composition d'un texte avec les formes de liaison, comme le fera « calt »."""
import sys, unicodedata
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
from liaison import *

class Police:
    def __init__(s, path):
        f = TTFont(path); gs = f.getGlyphSet(); cm = f.getBestCmap(); order = f.getGlyphOrder(); s.upm = f['head'].unitsPerEm
        def cont(n):
            p = DecomposingRecordingPen(gs); gs[n].draw(p); out = []; cur = None
            for op, a in p.value:
                if op == 'moveTo': cur = [a[0]]
                elif op == 'lineTo': cur.append(a[0])
                elif op == 'qCurveTo':
                    pts = list(a); p0 = cur[-1]
                    for k in range(len(pts) - 1):
                        c = pts[k]; e = pts[k + 1] if k == len(pts) - 2 else ((c[0] + pts[k + 1][0]) / 2, (c[1] + pts[k + 1][1]) / 2)
                        for i in range(1, 5): t = i / 4; u = 1 - t; cur.append((u * u * p0[0] + 2 * u * t * c[0] + t * t * e[0], u * u * p0[1] + 2 * u * t * c[1] + t * t * e[1]))
                        p0 = e
                elif op == 'curveTo':
                    p0 = cur[-1]; c, d, e = a
                    for i in range(1, 9): t = i / 8; u = 1 - t; cur.append(tuple(u**3 * p0[z] + 3*u*u*t * c[z] + 3*u*t*t * d[z] + t**3 * e[z] for z in (0, 1)))
                elif op == 'closePath':
                    if cur[0] == cur[-1]: cur.pop()
                    if len(cur) > 2: out.append([(float(x), float(y)) for x, y in cur])
            return orient(out)
        s.g = {chr(u): (cont(n), f['hmtx'][n][0]) for u, n in cm.items()}
        s.alts = {}
        if 'GSUB' in f:
            L = f['GSUB'].table.LookupList.Lookup; rev = {n: chr(u) for u, n in cm.items()}
            for l in L:
                if l.LookupType == 1:
                    for st in l.SubTable:
                        for a, b in st.mapping.items():
                            if a in rev: s.alts.setdefault(rev[a], []).append((cont(b), f['hmtx'][b][0]))
        v = [max(p[1] for c in s.g[k][0] for p in c) for k in 'acemnorsuvxz' if k in s.g]; s.X = med(v)

LOW = lambda c: c.isalpha() and c.islower()

class Liee:
    """Formes d'une police : (attaque, sortie) → contours, chasse."""
    def __init__(s, P):
        s.P = P; s.S, s.an = measure({c: g for c, (g, a) in P.g.items() if LOW(c)}, P.X); s.f = {}; s.info = {}
        for c, (cs, adv) in P.g.items():
            if LOW(c): s.add(c, cs, adv, s.an[c])
            for k, (cs2, adv2) in enumerate(P.alts.get(c, [])):
                if LOW(c): s.add((c, k + 1), cs2, adv2, analyse(cs2, s.S, base(c)))
        s.caps = {}
        for c, (cs, adv) in P.g.items():
            if c.isupper(): capital(s, c, cs, adv)
    def add(s, key, cs, adv, g):
        S = s.S; ex = exit_join(g, S) or ('L', None); L = entry_join(g, S, False); H = entry_join(g, S, True); s.info[key] = (ex[0], ex[1].kind if ex[1] else 'non', L.kind, H.kind)
        for e, en in (('0', None), ('L', L), ('H', H)):
            for x, xn in (('0', None), ('J', ex[1])):
                c = shape(cs, [en, xn]); dx = -en.x if en else 0; c = [[(p[0] + dx, p[1]) for p in q] for q in c]
                s.f[key, e, x] = (c, (xn.x if xn else adv) + dx)
def capital(s, c, cs, adv):
    S = s.S; X = S.X; g = analyse(cs, S, base(c))
    t = g.exit if g else None
    if not t or t.out[0] < 0.5 or t.pt[1] > 0.6 * X or t.d[-1] < 0.2 * X: return
    k, j = exit_join(g, S)
    if k != 'L': return
    s.caps[c] = (shape(cs, [j]), j.x)

def compose(L, text, on=True, alt=False):
    """[(contours, x)] et largeur totale."""
    x = 0; out = []; prev = None; cnt = {}
    for i, c in enumerate(text):
        nx = text[i + 1] if i + 1 < len(text) else ' '
        if c not in L.P.g: prev = None; x += 250; continue
        if on and LOW(c):
            k = c
            if alt:
                n = cnt.get(c, 0); cnt[c] = n + 1; m = n % (1 + len(L.P.alts.get(c, []))); k = (c, m) if m else c
            e = prev or '0'; f = 'J' if LOW(nx) and nx in L.P.g else '0'; cs, adv = L.f[k, e, f]; prev = L.info[k][0] if f == 'J' else None
        elif on and c in L.caps and LOW(nx): cs, adv = L.caps[c]; prev = 'L'
        else: cs, adv = L.P.g[c]; prev = None
        out.append((c, cs, x)); x += adv
    return out, x

def raster(items, W, H, k, ox, oy, ss=3):
    from PIL import Image, ImageDraw
    im = Image.new('L', (W * ss, H * ss), 255); d = ImageDraw.Draw(im); K = k * ss
    for _, cs, x in items:
        if not cs: continue
        ys = [p[1] for c in cs for p in c]
        for row in range(max(0, int(oy * ss - max(ys) * K)), min(H * ss, int(oy * ss - min(ys) * K) + 1)):
            for a, b in runs(cs, (oy * ss - row - 0.5) / K):
                A = round((ox * ss) + (x + a) * K); B = round((ox * ss) + (x + b) * K) - 1
                if B >= A: d.line((A, row, B, row), fill=0)
    return im.resize((W, H), Image.LANCZOS)
