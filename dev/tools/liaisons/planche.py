"""Planche : chaque minuscule (3 tracés), début en vert, fin en rouge. python3 planche.py <nom> <sortie.png>"""
import sys
from base import *
d, P = load(sys.argv[1]); H = harmonize(P); K = 9
cs = 'abcdefghijklmnopqrstuvwxyzéèçùœæ'
im = Image.new('RGB', (8 * 330, 4 * 210), 'white'); dr = ImageDraw.Draw(im)
for n, c in enumerate(cs):
    bx = (n % 8) * 330; by = (n // 8) * 210 + 130
    dr.line((bx, by, bx + 320, by), fill='#bbb'); dr.line((bx, by - 6 * K, bx + 320, by - 6 * K), fill='#ddd')
    x = bx + 8
    for t in H.get(c, []):
        x0 = min(p[0] for s in t for p in s); w = max(p[0] for s in t for p in s) - x0
        draw(dr, t, x - x0 * K, by, K)
        for s in t:
            for p, col in ((s[0], 'lime'), (s[-1], 'red')):
                X = x + (p[0] - x0) * K; Y = by + p[1] * K; dr.ellipse((X - 4, Y - 4, X + 4, Y + 4), fill=col)
        x += w * K + 18
im.save(sys.argv[2])
