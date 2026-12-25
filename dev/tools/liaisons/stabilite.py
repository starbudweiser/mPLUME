"""python3 stabilite.py <police> : lettres dont l'attaque ou la sortie change de nature quand l'épaisseur mesurée varie de ± 10 %."""
import sys
from police import *
P = Police(sys.argv[1]); S, an = measure({c: g for c, (g, a) in P.g.items() if LOW(c)}, P.X); w = S.w; out = []
for c in P.g:
    if not LOW(c): continue
    for v, (cs, _) in enumerate([P.g[c]] + P.alts.get(c, [])):
        r = []
        for k in (1, .9, .95, 1.05, 1.1):
            S.w = w * k; g = analyse(cs, S, base(c)); r.append((g.entry is not None, g.up is not None, g.exit is not None, is_high(g, S)))
        if len(set(r)) > 1: out.append('%s%d %s' % (c, v, ' '.join(''.join('AJSH'[i] if x else '-' for i, x in enumerate(q)) for q in r)))
print(len(out), 'sur', sum(1 + len(P.alts.get(c, [])) for c in P.g if LOW(c))); print('\n'.join(out))
