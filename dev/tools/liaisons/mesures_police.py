"""python3 mesures_police.py <police libre> <police liée> [couples|mots.txt] : contrôle de la vraie police, composée par HarfBuzz (hb-shape).
Encre d'un seul tenant pour tous les couples et pour des mots ; lettre seule, chiffres et ponctuation identiques à la police libre."""
import subprocess, sys, re
import numpy as np
from scipy import ndimage
from police import *
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
A, B = Police(sys.argv[1]), Police(sys.argv[2]); f = TTFont(sys.argv[2]); gs = f.getGlyphSet(); order = f.getGlyphOrder(); cache = {}
class One(Police):
    def __init__(s): pass
def contours(gid):
    if gid not in cache:
        p = DecomposingRecordingPen(gs); gs[order[gid]].draw(p); out = []; cur = None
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
            elif op == 'closePath': out.append(cur)
        cache[gid] = out
    return cache[gid]
def shape_all(words):
    r = subprocess.run(['hb-shape', '--no-glyph-names', '--no-clusters', sys.argv[2]], input='\n'.join(words), text=True, capture_output=True).stdout.strip().split('\n')
    return [[(int(m[1]), int(m[2] or 0), int(m[3])) for m in re.finditer(r'(\d+)(?:@(-?\d+),-?\d+)?\+(\d+)', l)] for l in r]
Q = 6.0; X = A.X
def pieces(gl):
    W = int((sum(g[2] for g in gl) + 1200) / Q); m = np.zeros((int(2200 / Q), W), bool); x = 500; owner = []
    for g, dx, adv in gl:
        for r in range(m.shape[0]):
            for a, b in runs(contours(g), -900 + (r + .5) * Q): m[r, max(0, round((a + x + dx) / Q)):max(0, round((b + x + dx) / Q))] = 1
        x += adv
    lab, n = ndimage.label(m, np.ones((3, 3))); k = 0
    for i, s in enumerate(ndimage.find_objects(lab)):
        if s and (s[0].start * Q - 900) < 0.93 * X and (lab[s] == i + 1).sum() * Q * Q > 900: k += 1
    return k
from scipy.spatial import cKDTree
fa = TTFont(sys.argv[1]); gsa = fa.getGlyphSet(); ca = fa.getBestCmap(); cb = f.getBestCmap()
def dense(cs):
    out = []
    for c in cs:
        for (x, y), (u, v) in zip(c, c[1:] + c[:1]):
            n = max(1, int(max(abs(u - x), abs(v - y)) / 2)); out += [(x + (u - x) * i / n, y + (v - y) * i / n) for i in range(n)]
    return np.array(out) if out else None
def same(na, gb):
    """Même dessin et même chasse, aux arrondis d'unité près (2 millièmes de cadratin)."""
    global gs, order, cache
    keep = gs, order, cache; gs, order, cache = gsa, [na], {}; P = dense(contours(0)); gs, order, cache = keep; R = dense(contours(gb))
    if abs(fa['hmtx'][na][0] - f['hmtx'][order[gb]][0]) > 2 or (P is None) != (R is None): return False
    return P is None or max(cKDTree(P).query(R)[0].max(), cKDTree(R).query(P)[0].max()) <= 2
low = [c for c in A.g if LOW(c)]; base1 = {c: pieces(shape_all([c])[0]) for c in low}
pairs = [a + b for a in low for b in low]; bad = [p for p, gl in zip(pairs, shape_all(pairs)) if pieces(gl) > 1 + base1[p[0]] - 1 + base1[p[1]] - 1]
print('couples', len(pairs), 'séparés', len(bad), ' '.join(bad[:40]))
T = open('/usr/share/dict/words').read().split(); W = [w.lower() for w in T[::1200] if len(w) > 3][:200] + 'bonjour whisky fjord quotidien zoologie bobine voyou extraordinaire réveillé garçon où hôpital naïveté cœur mammifère jubilation'.split()
bad = [w for w, gl in zip(W, shape_all(W)) if pieces(gl) > 1 + sum(base1.get(c, 1) - 1 for c in w)]; print('mots', len(W), 'coupés', len(bad), bad[:20])
seul = shape_all(low); d = [c for c, gl in zip(low, seul) if len(gl) != 1 or not same(ca[ord(c)], gl[0][0])]
print('lettre seule différente', d)
oth = [c for c in A.g if not LOW(c)]; print('autres caractères différents', [c for c in oth if c in B.g and not same(ca[ord(c)], order.index(cb[ord(c)]))], 'absents', [c for c in A.g if c not in B.g])
def norm_(gl): return [(g[0], g[2]) for g in gl]
