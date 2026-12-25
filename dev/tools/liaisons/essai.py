"""python3 essai.py <police.ttf> <sortie.png> [texte|texte…] : avant (police d'origine) et après (liée), une ligne sur deux."""
import sys
from PIL import Image, ImageDraw
from police import *
P = Police(sys.argv[1]); L = Liee(P); S = L.S
print('X %.0f w %.0f hj %.0f angle %.0f hh %.0f sorties %.0f%% attaques %.0f%%' % (S.X, S.w, S.hj, S.aj, S.hh, S.exits * 100, S.ents * 100))
if len(sys.argv) < 4: print('portée', ' '.join('%.2f' % v for v in S.reach)); print(' '.join('%s:%.2f/%.2f-%.2f' % (c, g.exit.pt[1] / S.X, min(p[1] for p in g.exit.m) / S.X, max(p[1] for p in g.exit.m) / S.X) for c, g in L.an.items() if g and g.exit and c < 'z'))
if len(sys.argv) < 4: print(' '.join('%s:%s/%s/%s' % (k, v[0], v[1][:3], v[2][:3]) for k, v in L.info.items() if isinstance(k, str))); print('capitales liées', ''.join(L.caps))
T = (sys.argv[3] if len(sys.argv) > 3 else 'Le chat noir dort sous la table|Portez ce vieux whisky au juge|blond qui fume, près du feu.').split('|')
k = float(sys.argv[4]) if len(sys.argv) > 4 else 0.16; h = int(1500 * k); W = 2200; im = Image.new('L', (W, h * 2 * len(T)), 255); d = ImageDraw.Draw(im)
for i, t in enumerate(T):
    for j, on in enumerate((False, True)):
        it, w = compose(L, t, on, on); y = (2 * i + j) * h; im.paste(raster(it, W, h, k, 20, 1000 * k), (0, y))
        if j: d.line((0, y + h - 1, W, y + h - 1), fill=120)
im.save(sys.argv[2])
