"""python3 compare.py <police A> <police B> : écart d'encre glyphe à glyphe (% de l'encre), mêmes caractères et variantes."""
import sys
from police import *
def ink(cs, x0, y): return [(a - x0, b - x0) for a, b in runs(cs, y)]
A, B = Police(sys.argv[1]), Police(sys.argv[2]); r = []
for c in A.g:
    if c not in B.g: print('absent', repr(c)); continue
    for v, (a, b) in enumerate(zip([A.g[c]] + A.alts.get(c, []), [B.g[c]] + B.alts.get(c, []))):
        a, b = a[0], b[0]
        if not a or not b: continue
        xa = min(p[0] for q in a for p in q); xb = min(p[0] for q in b for p in q); ya = [p[1] for q in a for p in q]; tot = dif = 0
        for k in range(120):
            y = min(ya) + (max(ya) - min(ya)) * (k + .5) / 120; ra = ink(a, xa, y); rb = ink(b, xb, y); la = sum(q - p for p, q in ra); lb = sum(q - p for p, q in rb)
            com = sum(max(0, min(q, s) - max(p, t)) for p, q in ra for t, s in rb); tot += la; dif += la + lb - 2 * com
        r.append((100 * dif / max(tot, 1), c + str(v)))
r.sort(reverse=True); print(sum(1 for v, _ in r if v > 8), "tracés faux (> 8 %) sur", len(r), 'tracés ; écart médian %.2f %% ; pires' % r[len(r) // 2][0], ['%s %.1f' % (c, v) for v, c in r[:10]])
