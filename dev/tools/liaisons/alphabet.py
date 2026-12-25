"""python3 alphabet.py <police> <sortie.png> : chaque lettre après une sortie basse (a·) et après une haute (o·), pour ses trois tracés."""
import sys
from PIL import Image, ImageDraw
from police import *
P = Police(sys.argv[1]); L = Liee(P); S = L.S; k = 0.155; cw = 330; ch = 200; cs = sys.argv[3] if len(sys.argv) > 3 else 'abcdefghijklmnopqrstuvwxyzéèùç'
im = Image.new('L', (cw * 8, ch * ((len(cs) * 3 + 7) // 8)), 255); d = ImageDraw.Draw(im); n = 0
for c in cs:
    for v in range(3):
        if v and len(P.alts.get(c, [])) < v: continue
        K = (c, v) if v else c; x = 0; items = []
        for p, e in (('a', 'L'), ('o', 'H')):
            g, a = L.f[p, '0', 'J']; items.append((p, g, x)); x += a
            g, a = L.f[K, e, 'J']; items.append((c, g, x)); x += a
            g, a = L.f['n' if False else 'u', L.info[K][0], '0']; items.append(('u', g, x)); x += a + 120
        X = cw * (n % 8); Y = ch * (n // 8); t = raster(items, cw, ch, 0.098, 8, 120); im.paste(t, (X, Y)); d.text((X + 3, Y + 2), c + str(v), fill=0); n += 1
im.save(sys.argv[2])
