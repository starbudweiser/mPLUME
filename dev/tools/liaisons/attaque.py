"""python3 attaque.py <police> <lettre><tracé>… : détail des attaques retenues."""
import sys
from police import *
import liaison as l
P = Police(sys.argv[1]); L = Liee(P); S = L.S; X = S.X; print('hj %.2f hh %.2f w %.3f' % (S.hj / X, S.hh / X, S.w / X))
for a in sys.argv[2:]:
    c, v = a[0], int(a[1]); cs = P.g[c][0] if not v else P.alts[c][v - 1][0]; g = analyse(cs, S, base(c)); t = g.entry
    print(a, 'x0 %.2f' % (g.x0 / X), 'pt %.2f %.2f out %.2f %.2f long %.2f' % (t.pt[0] / X, t.pt[1] / X, *t.out, t.d[-1] / X) if t else 'sans attaque ' + ' | '.join('%.2f %.2f / %.2f %.2f / %.2f' % (q.pt[0] / X, q.pt[1] / X, *q.out, q.d[-1] / X) for q in g.tips))
    if t: print('   ', ' '.join('%.2f,%.2f' % (m[0] / X, m[1] / X) for m in t.m[::8]), 'gauche %.2f' % (left_of(g, t, S) / X))
    for h in (False, True):
        g = analyse(cs, S, base(c)); 
        if h: entry_join(g, S, False)
        j = entry_join(g, S, h); r = j.cut[2] if j.cut and j.cut[2] else j.add
        print('   ', 'haute' if h else 'basse', j.kind, 'x %.2f' % (j.x / X), 'coupe', j.cut[1] if j.cut and isinstance(j.cut[1], int) else bool(j.cut), '%.2f,%.2f -> %.2f,%.2f' % (r[0][0][0] / X, r[0][0][1] / X, r[-1][0][0] / X, r[-1][0][1] / X))
