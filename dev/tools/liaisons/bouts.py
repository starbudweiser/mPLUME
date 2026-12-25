"""python3 bouts.py <police> <lettres> : bouts de trait trouvés (position en hauteur d'x, direction, longueur libre)."""
import sys
from police import *
P = Police(sys.argv[1]); S, an = measure({c: g for c, (g, a) in P.g.items() if LOW(c)}, P.X); X = S.X
for c in sys.argv[2]:
    g = an.get(c)
    print(c, 'x0 %.2f x1 %.2f' % (g.x0 / X, g.x1 / X), ' | '.join('(%.2f %.2f) dir %.2f %.2f long %.2f%s' % (t.pt[0] / X, t.pt[1] / X, *t.out, t.d[-1] / X, ' E' if t is g.entry else ' S' if t is g.exit else ' J' if t is g.up else '') for t in g.tips))
