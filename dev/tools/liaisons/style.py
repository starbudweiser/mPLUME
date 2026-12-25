"""python3 style.py <polices…> : part des minuscules qui ont un trait de sortie et un trait d'attaque (écriture liée ou détachée)."""
import sys, os
from police import *
from fontTools.ttLib import TTCollection
for p in sys.argv[1:]:
    try:
        P = Police(p); S, an = measure({c: g for c, (g, a) in P.g.items() if c in LETTERS}, P.X * 1.0); print('%-28s X %.0f w %.2f sorties %2.0f%% attaques %2.0f%% hj %.2f' % (os.path.basename(p)[:28], S.X, S.w / S.X, 100 * S.exits, 100 * S.ents, S.hj / S.X))
    except Exception as e: print(os.path.basename(p), 'erreur', type(e).__name__, e)
