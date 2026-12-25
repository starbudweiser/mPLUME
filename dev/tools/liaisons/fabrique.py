"""python3 fabrique.py <nom> <sortie.ttf> : police non liée (tracés réels harmonisés, 3 variantes), comme celle de mPLUME."""
import json, os, subprocess, sys, tempfile
from base import load, harmonize, family
from liaison import orient, runs
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.feaLib.builder import addOpenTypeFeaturesFromString
d, P = load(sys.argv[1]); H = harmonize(P); T = tempfile.mkdtemp(); here = os.path.dirname(os.path.abspath(__file__))
exe = here + '/../../work/liaisons/contours'
if not os.path.exists(exe) or os.path.getmtime(exe) < os.path.getmtime(here + '/contours.swift'): subprocess.check_call(['swiftc', '-O', '-o', exe, here + '/contours.swift'])
json.dump({'%d.%d' % (ord(c), i): t for c, ts in H.items() for i, t in enumerate(ts)}, open(T + '/a', 'w')); subprocess.check_call([exe, T + '/a', T + '/b']); C = json.load(open(T + '/b'))
def sides(c, cs):
    f = family(c)
    if f not in ('x', 'asc', 't', 'cap', 'dig'): return 45, 45
    low = f in ('x', 'asc', 't'); top = 450 if low else 675; tg = .11 * 450 if low else .12 * 675; mn = -75 if low else 8; dm = .35 * top
    x0 = min(p[0] for k in cs for p in k); x1 = max(p[0] for k in cs for p in k); L = R = 0
    for i in range(30):
        r = runs(cs, top * (.05 + .9 * i / 29))
        if r: L += min(r[0][0] - x0, dm); R += min(x1 - r[-1][1], dm)
        else: L += dm; R += dm
    return max(mn, round(tg - L / 30)), max(mn, round(tg - R / 30))
G = {}; adv = {}; cmap = {32: 'space'}; order = ['.notdef', 'space']; pen = TTGlyphPen(None); G['.notdef'] = pen.glyph(); G['space'] = TTGlyphPen(None).glyph(); adv['.notdef'] = 500; adv['space'] = 300
for k, cs in sorted(C.items(), key=lambda v: [int(z) for z in v[0].split('.')]):
    u, i = map(int, k.split('.')); cs = orient(cs)
    if not cs: continue
    n = 'uni%04X' % u + ('.alt%d' % i if i else ''); l, r = sides(chr(u), cs); x0 = min(p[0] for q in cs for p in q); x1 = max(p[0] for q in cs for p in q); pen = TTGlyphPen(None)
    for c in cs:
        pen.moveTo((c[0][0] - x0 + l, c[0][1])); [pen.lineTo((p[0] - x0 + l, p[1])) for p in c[1:]]; pen.closePath()
    G[n] = pen.glyph(); adv[n] = x1 - x0 + l + r; order.append(n)
    if not i: cmap[u] = n
fb = FontBuilder(1000, isTTF=True); fb.setupGlyphOrder(order); fb.setupCharacterMap(cmap); fb.setupGlyf(G)
fb.setupHorizontalMetrics({n: (adv[n], getattr(G[n], 'xMin', 0) if hasattr(G[n], 'xMin') else 0) for n in order}); fb.setupHorizontalHeader(ascent=950, descent=-300)
fb.setupNameTable({'familyName': 'Essai ' + sys.argv[1], 'styleName': 'Regular'}); fb.setupOS2(sTypoAscender=950, usWinAscent=950, usWinDescent=300); fb.setupPost()
a = [n for n in cmap.values() if n + '.alt1' in G]; b = [n for n in cmap.values() if n + '.alt2' in G]
addOpenTypeFeaturesFromString(fb.font, 'lookup A1 {%s} A1; lookup A2 {%s} A2;' % (' '.join('sub %s by %s.alt1;' % (n, n) for n in a), ' '.join('sub %s by %s.alt2;' % (n, n) for n in b)) +
  "feature calt { sub [%s] [%s]' lookup A2; sub [%s] [%s]' lookup A1; } calt;" % (' '.join(n + '.alt1' for n in a), ' '.join(b), ' '.join(a), ' '.join(a)))
fb.save(sys.argv[2])
