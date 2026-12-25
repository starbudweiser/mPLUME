"""python3 couples.py <police> <sortie.png> "mots séparés par des espaces" : formes liées en grand, point rouge à chaque raccord."""
import sys
from PIL import ImageDraw
from police import *
P = Police(sys.argv[1]); V = int(sys.argv[5]) if len(sys.argv) > 5 else 0
if V:
    for c in P.g:
        if LOW(c) and len(P.alts.get(c, [])) >= V: P.g[c] = P.alts[c][V - 1]
L = Liee(P); words = sys.argv[3].split(); k = float(sys.argv[4]) if len(sys.argv) > 4 else 0.3; cw = 640; ch = int(400 * k / 0.3); n = 4
from PIL import Image
im = Image.new('RGB', (cw * n, ch * ((len(words) + n - 1) // n)), 'white')
for i, w in enumerate(words):
    it, tot = compose(L, w, True, False); t = raster(it, cw, ch, k, 25, 900 * k).convert('RGB'); d = ImageDraw.Draw(t)
    for (c, cs, x), nx in zip(it, it[1:]):
        y = L.S.hh if L.info.get(c, 'L')[0] == 'H' else L.S.hj; X = 25 + nx[2] * k; Y = 900 * k - y * k; d.ellipse((X - 3, Y - 3, X + 3, Y + 3), fill='red')
    im.paste(t, (cw * (i % n), ch * (i // n)))
im.save(sys.argv[2])
