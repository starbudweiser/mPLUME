import sys
from base import *
d, P = load(sys.argv[1]); K = 14
im = Image.new('RGB', (2500, 8 * 150), 'white'); dr = ImageDraw.Draw(im)
for i, t in enumerate(d['text']): draw(dr, t['strokes'], 5, 95 + i * 150, K)
im.save(sys.argv[2])
