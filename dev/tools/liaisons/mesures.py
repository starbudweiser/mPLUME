"""python3 mesures.py <police> [tracé] : critères 1 à 9 de docs/liaisons.md sur tous les couples de minuscules (formes du prototype)."""
import sys, math
import numpy as np
from scipy import ndimage
from police import *
P = Police(sys.argv[1]); V = int(sys.argv[2]) if len(sys.argv) > 2 else 0      # V : quel tracé (0, 1, 2) de chaque lettre
if V:
    for c in P.g:
        if LOW(c) and len(P.alts.get(c, [])) >= V: P.g[c], P.alts[c] = P.alts[c][V - 1], []
L = Liee(P); S = L.S; X = S.X; w = S.w; Q = 5.0
def grid(cs, dx, x0, W, y0=-700, H=2000):
    m = np.zeros((int(H / Q), int(W / Q)), bool)
    for r in range(m.shape[0]):
        for a, b in runs(cs, y0 + (r + .5) * Q): m[r, max(0, int(round((a + dx - x0) / Q))):max(0, int(round((b + dx - x0) / Q)))] = 1
    return m
low = [c for c in P.g if LOW(c)]; bad = {k: [] for k in 'gap joint ink over'.split()}; n = 0; ov = []
def joins(c):
    g = L.an[c]; e = exit_join(g, S); return e, entry_join(g, S, False), entry_join(g, S, True)
J = {c: joins(c) for c in low}
F = {}
def form(c, e, x):
    k = (c, e, x)
    if k not in F: cs, adv = L.f[k]; F[k] = (grid(cs, 0, -500, 2600), adv)
    return F[k]
ang = lambda d: math.degrees(math.atan2(d[1], d[0]))
widths = []
for a in low:
    cl, ex = J[a][0] or ('L', None)
    if ex is None: bad['gap'].append(a + '?'); continue
    for b in low:
        en = J[b][1 if cl == 'L' else 2]; n += 1
        # 1 : écart des axes ; 3 : tangente ; 4 : épaisseur, lus sur les traits réellement dessinés
        rx = ex.cut[2] if ex.cut and ex.cut[2] else ex.add; px, dx, wx = rx[-1]
        if en.add: pe, de, we = en.add[0] if en.kind != 'x' else en.add[-1]
        else: pe, de, we = en.cut[2][-1]; de = (-de[0], -de[1])
        gap = math.hypot(px[0] - ex.x + en.x - pe[0], px[1] - pe[1])
        if gap > 2: bad['gap'].append(a + b)
        if abs(ang(dx) - ang(de)) > 5 or abs(wx - we) > .1 * w: bad['joint'].append(a + b)
        A, adv = form(a, '0', 'J'); B, _ = form(b, cl, '0'); s = int(round(adv / Q)); B2 = np.zeros_like(B)
        if s >= 0: B2[:, s:] = B[:, :B.shape[1] - s]
        yy = int(1.05 * X / Q + 700 / Q); U = (A | B2).copy(); lab, k = ndimage.label(U, np.ones((3, 3)))
        # morceaux dont la base est sous 0,95 hauteur d'x (points et accents à part)
        big = [i for i in range(1, k + 1) if np.argwhere((lab == i).any(1))[0][0] < (0.93 * X + 700) / Q and (lab == i).sum() * Q * Q > w * w]
        base_a = len([1 for i in body(P.g[a][0], X) if area(P.g[a][0][i]) < 0]); base_b = len([1 for i in body(P.g[b][0], X) if area(P.g[b][0][i]) < 0])
        if len(big) > 1 + (base_a - 1) + (base_b - 1): bad['ink'].append(a + b)
        jx = (adv + 500) / Q; jy = ((S.hj if cl == 'L' else S.hh) + 700) / Q; o = A & B2; r, c = np.nonzero(o); far = (np.hypot(r - jy, c - jx) > 0.35 * X / Q).sum()
        v = far / min(A.sum(), B.sum()); ov.append(v)
        if v > .03: bad['over'].append('%s%s:%.0f%%' % (a, b, v * 100))
print('couples', n); print('1 écart > 2 u      :', len(bad['gap']), bad['gap'][:20]); print('2 encre séparée    :', len(bad['ink']), ' '.join(bad['ink'][:60]))
print('3-4 tangente/épaiss.:', len(bad['joint']), bad['joint'][:20]); print('6 superposition    : %.1f%% des couples ≤ 3 %%' % (100 * np.mean(np.array(ov) <= .03)), ' '.join(bad['over'][:40]))
# 5 : encre perdue hors des traits d'attaque et de sortie
worst = []; lens = []
for c in low:
    o = grid(P.g[c][0], 0, -500, 2600); yy, xx = np.mgrid[0:o.shape[0], 0:o.shape[1]]; yy = (yy + .5) * Q - 700; xx = (xx + .5) * Q - 500
    for e, ej in (('0', None), ('L', J[c][1]), ('H', J[c][2])):
        js = [j for j in (ej, J[c][0] and J[c][0][1]) if j]; f = grid(shape(P.g[c][0], js), 0, -500, 2600); lost = o & ~f
        for j in js:
            if j.cut:
                t = j.cut[0]
                z = t.m[-1]; zz = [(z[0] + (j.add[-1][0][0] - z[0]) * k / 8, z[1] + (j.add[-1][0][1] - z[1]) * k / 8) for k in range(9)] if j.cut[2] is None and j.add and j is not (J[c][0] and J[c][0][1]) else []   # l'attaque continue, fondue dans le jambage
                cutn = j.cut[1] + 3 if isinstance(j.cut[1], int) else len(t.m); lens.append((t.d[min(cutn, len(t.m)) - 1] / X, c + e, 'S' if j is not ej else 'A'))
                for m in t.m[:cutn:2] + zz + [t.pt, t.end]: lost &= np.hypot(xx - m[0], yy - m[1]) > 1.1 * w
        worst.append((100 * lost.sum() / o.sum(), c + e))
worst.sort(reverse=True); lens.sort(reverse=True); seen = {}; [seen.setdefault(c[0] + k, '%s%s %.2f' % (c[0], k, l)) for l, c, k in lens]; print('5 plus longs traits retirés (hauteur d\'x) :', list(seen.values())[:14]); print('5 encre perdue max :', ['%s %.2f%%' % (c, v) for v, c in worst[:8]])
T = 'portez ce vieux whisky au juge blond qui fume elles entrent tranquillement dans la maison le chat noir dort sous la table quatre oiseaux chantaient des toits il faut apprendre à écrire comme on respire'
a = compose(L, T, False)[1]; b = compose(L, T, True)[1]; print('7 largeur du texte : %+.1f %%' % (100 * (b / a - 1)))
ok = all(L.f[c, '0', '0'] == ([[(p[0], p[1]) for p in q] for q in P.g[c][0]], P.g[c][1]) for c in low); print('8 lettre seule identique :', ok)
