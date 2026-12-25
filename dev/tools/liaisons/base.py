"""Lecture d'un .mplume, harmonisation (portage exact de Harmonize.kt) et outils de rendu, pour les essais de liaison."""
import glob, json, os, unicodedata as ud
from PIL import Image, ImageDraw

DATA = os.path.expanduser('~/Library/Application Support/mFONTS/mPLUME')
NIB = 0.66
XC = set('acemnorsuvwxzæœijgpqy'); ASC = set('bdfhklß')

def nfd(c): return ud.normalize('NFD', c)[0]
def family(c):
    b = nfd(c)
    if b.isdigit(): return 'dig'
    if b.isupper() or c in 'ÆŒ': return 'cap'
    if b in XC: return 'x'
    if b in ASC: return 'asc'
    if b == 't': return 't'
    if c in '()[]{}': return 'brack'
    if c in '!?': return 'excl'
def lo(s): return -max(p[1] for p in s)
def hi(s): return -min(p[1] for p in s)
def top(t, skip):
    v = [hi(s) for s in t if skip is None or lo(s) <= skip]
    return max(v) if v else None
def med(v): return sorted(v)[len(v) // 2]
def clamp(v, a, b): return max(a, min(b, v))

def load(name):
    f = [f for f in glob.glob(DATA + '/*.mplume') if name in os.path.basename(f)][0]
    d = json.load(open(f)); pools = {}
    for g in d['glyphs']:
        pools.setdefault(g['char'], [])
        pools[g['char']] = (pools[g['char']] + [[s for s in t['strokes'] if s] for t in g['traces']])[:3]
    return d, pools

def harmonize(pools):
    pre = {}
    for c, ts in pools.items():
        f = family(c)
        if not f or nfd(c) != c or c in 'ij': continue
        for t in ts: pre.setdefault(f, []).append(top(t, None))
    m0 = {k: med(v) for k, v in pre.items()}; x0 = m0['x']
    meas = {}; fam = {}
    for c, ts in pools.items():
        f = family(c)
        if not f: continue
        for i, t in enumerate(ts):
            h = top(t, 0.6 * m0.get(f, x0))
            if h is not None: meas[c, i] = h; fam.setdefault(f, []).append(h)
    m = {k: med(v) for k, v in fam.items()}; x = m['x']; cap = m['cap']; xt = cap / 1.5
    T = {'x': xt, 'cap': cap}
    if 'asc' in m: T['asc'] = xt * clamp(m['asc'] / x, 1.45, 1.8)
    if 't' in m: T['t'] = xt * clamp(m['t'] / x, 1.2, 1.5)
    if 'dig' in m: T['dig'] = cap * clamp(m['dig'] / cap, 0.8, 1)
    if 'brack' in m: T['brack'] = cap
    if 'excl' in m: T['excl'] = cap
    g = 9 / cap; out = {}
    sc = lambda s, k: [[p[0] * k, p[1] * k] + p[2:] for p in s]
    for c, ts in pools.items():
        f = family(c); out[c] = []
        for i, t in enumerate(ts):
            mt = meas.get((c, i))
            if not f or mt is None or mt < 0.2: out[c].append([sc(s, g) for s in t]); continue
            k = clamp(T[f] / mt, 1 / 3, 3)
            if f == 'x':
                depth = max(p[1] for s in t for p in s)
                if depth > 0.3: k = min(k, 1.5 * xt / depth)
            skip = 0.6 * m0.get(f, x0); km = T[f] / m[f]; r = []
            for s in t:
                if lo(s) > skip:
                    cx = (min(p[0] for p in s) + max(p[0] for p in s)) / 2; l = lo(s); gap = l - mt
                    r.append([[((p[0] - cx) * km + cx * k) * g, ((p[1] + l) * km - (mt * k + gap)) * g] + p[2:] for p in s])
                else: r.append(sc(s, k * g))
            out[c].append(r)
    return out

def ink(pr): return NIB * (0.4 + 1.1 * min(1, max(0, pr)))
def draw(dr, strokes, ox, oy, K, col=0, w=1.0):
    for s in strokes:
        for i, p in enumerate(s):
            r = ink(p[3]) * K * w / 2; x = ox + p[0] * K; y = oy + p[1] * K
            dr.ellipse((x - r, y - r, x + r, y + r), fill=col)
            if i:
                q = s[i - 1]; dr.line((ox + q[0] * K, oy + q[1] * K, x, y), fill=col, width=max(1, round(2 * r)))
