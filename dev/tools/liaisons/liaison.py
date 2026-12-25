"""Prototype du moteur de liaisons, sur contours seuls (unités de police, y vers le haut). Porté dans Liaison.kt et Liaison.swift.

Contour : liste de (x, y), encre à droite du sens de parcours (extérieurs horaires, trous antihoraires).
"""
import math
from bisect import bisect_right

def area(c): return sum(c[i][0] * c[(i + 1) % len(c)][1] - c[(i + 1) % len(c)][0] * c[i][1] for i in range(len(c))) / 2
def inside(c, x, y):
    r = False; j = len(c) - 1
    for i in range(len(c)):
        if (c[i][1] > y) != (c[j][1] > y) and x < (c[j][0] - c[i][0]) * (y - c[i][1]) / (c[j][1] - c[i][1]) + c[i][0]: r = not r
        j = i
    return r
def orient(cs):
    out = []
    for i, c in enumerate(cs):
        d = sum(1 for j, o in enumerate(cs) if j != i and inside(o, *c[0]))
        out.append(c if (area(c) < 0) == (d % 2 == 0) else c[::-1])
    return out
def runs(cs, y):
    """Intervalles d'encre [x0, x1] sur la ligne horizontale y (enroulement non nul)."""
    ev = []
    for c in cs:
        for i in range(len(c)):
            (x0, y0), (x1, y1) = c[i], c[(i + 1) % len(c)]
            if (y0 <= y) != (y1 <= y): ev.append((x0 + (y - y0) / (y1 - y0) * (x1 - x0), 1 if y1 > y0 else -1))
    ev.sort(); r = []; n = 0
    for x, s in ev:
        if n == 0: a = x
        n += s
        if n == 0: r.append((a, x))
    return r
def norm(x, y):
    l = math.hypot(x, y) or 1e-9
    return x / l, y / l
def med(v): return sorted(v)[len(v) // 2]
def clamp(v, a, b): return max(a, min(b, v))

class Loop:
    """Contour fermé repéré par l'abscisse curviligne."""
    def __init__(s, c):
        s.p = c; s.s = [0.0]
        for i in range(len(c)): a, b = c[i], c[(i + 1) % len(c)]; s.s.append(s.s[-1] + math.hypot(b[0] - a[0], b[1] - a[1]))
        s.L = s.s[-1]
    def at(s, t):
        t %= s.L; i = min(bisect_right(s.s, t) - 1, len(s.p) - 1); a, b = s.p[i], s.p[(i + 1) % len(s.p)]
        f = (t - s.s[i]) / max(1e-9, s.s[i + 1] - s.s[i])
        return a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f

class Tip:
    """Bout de trait libre : de l'extrémité (indice 0) vers la lettre. m : axe ; w : épaisseur ; a, b : abscisses des deux bords ; d : distance au bout."""
    def __init__(s, loop): s.loop = loop; s.m = []; s.w = []; s.a = []; s.b = []; s.d = []
    def dir(s, i):
        """Direction de l'axe en i, vers la lettre."""
        k = min(len(s.m) - 1, i + 2); j = max(0, i - 2)
        return norm(s.m[k][0] - s.m[j][0], s.m[k][1] - s.m[j][1])

def tips(cs, li, w):
    """Bouts de trait d'un contour : demi-tour du contour sur une largeur de plume."""
    lp = Loop(cs[li]); st = w * 0.1; n = int(lp.L / st)
    if lp.L < 5 * w: return []
    r = 1.15 * w; q = 0.45 * w; hit = [None] * n
    for i in range(n):
        s = i * st; A = lp.at(s - r); B = lp.at(s + r); A0 = lp.at(s - r - q); B0 = lp.at(s + r + q)
        da = norm(A[0] - A0[0], A[1] - A0[1]); db = norm(B0[0] - B[0], B0[1] - B[1])
        ch = math.hypot(B[0] - A[0], B[1] - A[1])
        if da[0] * db[0] + da[1] * db[1] > -0.72 or not 0.4 * w < ch < 1.5 * w: continue
        if da[0] * (B[1] - A[1]) - da[1] * (B[0] - A[0]) >= 0: continue     # l'encre est à droite
        o = norm(da[0] - db[0], da[1] - db[1]); P = lp.at(s)
        hit[i] = ((P[0] - (A[0] + B[0]) / 2) * o[0] + (P[1] - (A[1] + B[1]) / 2) * o[1], ch)
    out = []; i = 0
    start = next((k for k in range(n) if hit[k] is None), 0)
    ks = [(start + k) % n for k in range(n)]; grp = []
    for k in ks + [ks[0]]:
        if hit[k] is not None: grp.append(k); continue
        if grp:
            best = max(grp, key=lambda k: hit[k][0]); out.append(best * st); grp = []
    return [t for t in (trace(lp, li, s, w) for s in out) if t]

def all_tips(cs, li, w):
    """Bouts cherchés à trois échelles : un bout effilé ou écrasé échappe à une seule."""
    out = []; L = Loop(cs[li]).L
    for k in (1, 1.15, 0.87):
        for t in tips(cs, li, w * k):
            near = [i for i, o in enumerate(out) if min((t.s - o.s) % L, (o.s - t.s) % L) <= 1.5 * w]
            if not near: out.append(t)
            elif t.d[-1] > 1.5 * out[near[0]].d[-1] + w: out[near[0]] = t       # le même bout, mieux suivi
    return out

def trace(lp, li, s, w):
    t = Tip(lp); t.li = li; sa = s - 0.8 * w; sb = s + 0.8 * w; st = w * 0.1; e = lp.at(s); t.end = e; t.s = s
    d = 0.0; last = None; combos = ((1, 1), (1.5, .5), (.5, 1.5), (2, 0), (0, 2)); w0 = None
    while lp.L - (sb - sa) > 2 * w and d < 12 * w:
        A, B = lp.at(sa), lp.at(sb); ch = math.hypot(B[0] - A[0], B[1] - A[1]); m = ((A[0] + B[0]) / 2, (A[1] + B[1]) / 2)
        if len(t.w) > 6: w0 = med(t.w[:20])
        if ch > 1.4 * max(w0 or w, w): break
        if last: d += math.hypot(m[0] - last[0], m[1] - last[1])
        last = m; t.m.append(m); t.w.append(ch); t.a.append(sa); t.b.append(sb); t.d.append(d)
        def cost(c):
            P, Q = lp.at(sa - c[0] * st), lp.at(sb + c[1] * st)
            return math.hypot(P[0] - Q[0], P[1] - Q[1]) + 0.15 * st * abs(c[0] - c[1])
        c = min(combos, key=cost); sa -= c[0] * st; sb += c[1] * st
    # Recule jusqu'à la vraie épaisseur : la fin du parcours s'élargit en entrant dans la lettre.
    if not t.w: return None
    w0 = max(w, med(t.w[:20]))
    while len(t.w) > 1 and t.w[-1] > 1.25 * w0:
        for v in (t.m, t.w, t.a, t.b, t.d): v.pop()
    if t.d[-1] < 0.3 * w: return None
    k = min(len(t.m) - 1, 5); dx, dy = norm(t.m[0][0] - t.m[k][0], t.m[0][1] - t.m[k][1]); t.out = (dx, dy)
    t.pt = (e[0] - dx * t.w[0] / 2, e[1] - dy * t.w[0] / 2)     # centre de l'arrondi
    return t

def ribbon(p0, d0, w0, p1, d1, w1, k=0.38):
    """Axe d'une courbe de p0 (direction d0) à p1 (direction d1), avec ses épaisseurs."""
    L = math.hypot(p1[0] - p0[0], p1[1] - p0[1]); h = k * L
    c0 = (p0[0] + d0[0] * h, p0[1] + d0[1] * h); c1 = (p1[0] - d1[0] * h, p1[1] - d1[1] * h); n = max(6, int(L / 9)); r = []
    for i in range(n + 1):
        t = i / n; u = 1 - t
        x = u ** 3 * p0[0] + 3 * u * u * t * c0[0] + 3 * u * t * t * c1[0] + t ** 3 * p1[0]
        y = u ** 3 * p0[1] + 3 * u * u * t * c0[1] + 3 * u * t * t * c1[1] + t ** 3 * p1[1]
        dx = 3 * u * u * (c0[0] - p0[0]) + 6 * u * t * (c1[0] - c0[0]) + 3 * t * t * (p1[0] - c1[0])
        dy = 3 * u * u * (c0[1] - p0[1]) + 6 * u * t * (c1[1] - c0[1]) + 3 * t * t * (p1[1] - c1[1])
        s = t * t * (3 - 2 * t); r.append(((x, y), norm(dx, dy), w0 + (w1 - w0) * s))
    return r
def sides(r):
    """Bord gauche (dans le sens de la marche), arrondi du bout, bord droit au retour."""
    L = [(p[0] - d[1] * w / 2, p[1] + d[0] * w / 2) for p, d, w in r]; R = [(p[0] + d[1] * w / 2, p[1] - d[0] * w / 2) for p, d, w in r]
    p, d, w = r[-1]; a0 = math.atan2(d[0], -d[1]); cap = [(p[0] + math.cos(a0 - math.pi * i / 8) * w / 2, p[1] + math.sin(a0 - math.pi * i / 8) * w / 2) for i in range(1, 8)]
    return L, cap, R[::-1]
def stroke(r):
    """Trait fermé, arrondi aux deux bouts, encre à droite."""
    L, cap, R = sides(r); back = sides([(p, (-d[0], -d[1]), w) for p, d, w in r[::-1]])[1]
    return L + cap + R + back

class Join:
    """Une forme de raccord d'une lettre : point et direction du raccord, et la retouche du contour (coupe ou trait ajouté)."""
    def __init__(s, x, y, d, cut=None, add=None, kind=''): s.x = x; s.y = y; s.d = d; s.cut = cut; s.add = add; s.kind = kind

class Style:
    """Mesures communes : hauteur d'x, épaisseur, raccord bas (h, angle) et haut."""

def deg(a): return math.cos(math.radians(a)), math.sin(math.radians(a))

def body(cs, X): return [i for i, c in enumerate(cs) if min(p[1] for p in c) < 0.95 * X]

def analyse(cs, S, c=''):
    """Traits libres utiles : attaque (nature, trait) et sortie. c : lettre de base, sans accent."""
    X = S.X; B = body(cs, X); bc = [cs[i] for i in B]
    band = [r for k in range(24) for r in runs(bc, X * (-0.1 + 1.12 * k / 23))]
    if not band: return None
    g = type('G', (), {})(); g.c = c; g.cs = cs; g.bc = bc; g.x0 = min(a for a, _ in band); g.x1 = max(b for _, b in band)
    ts = [t for i in B if area(cs[i]) < 0 for t in all_tips(cs, i, S.w)]; g.tips = ts
    def attack(t):
        (x, y), (dx, dy) = t.pt, t.out
        if not -0.3 * X < y < 1.1 * X: return False
        q = t.m[nearest(t, 0.35 * X)]; cx, cy = norm(x - q[0], y - q[1])        # direction d'ensemble du départ, sans son petit crochet
        if y < 0.3 * X and cx < -0.55 and -0.85 < cy < 0.5 and x < g.x0 + 0.15 * X: return True
        if dy < -0.6 and y > 0.25 * X: return x < g.x0 + 0.15 * X           # crochet de m, n, v… : le bout pointe vers le bas
        return dx < -0.2 and -0.85 < dy < 0.45 and x < g.x0 + 0.45 * X
    def outside(t):
        """Rien à gauche du trait : la barre d'un e qui dépasse un peu de la panse n'est pas une attaque."""
        return not any(b < min(t.pt[0], t.m[i][0]) - 0.3 * S.w for i in range(len(t.m)) if 0.08 * X < t.d[i] < 0.35 * X for _, b in runs(bc, t.m[i][1]))
    ent = [t for t in ts if attack(t) and outside(t)]
    g.entry = min(ent, key=lambda t: t.pt[0] + 0.4 * t.pt[1]) if ent else None
    up = [t for t in ts if t.out[1] > 0.75 and 0.65 * X < t.pt[1] < 1.2 * X and t.pt[0] < g.x0 + 0.35 * X]
    g.up = min(up, key=lambda t: t.pt[0]) if up and not g.entry else None
    def leave(t):
        (x, y), (dx, dy) = t.pt, t.out
        if t is g.entry or not -0.55 * X < y < 1.12 * X or x < g.x1 - 0.25 * X: return False
        if y > 0.6 * X and dy < -0.1: return False                           # retombée du haut d'un c ou d'un s
        return dx > 0.35 and dy > -0.4 or dy > 0.6 and y < 0.65 * X
    ex = [t for t in ts if leave(t)]
    g.exit = min(ex, key=lambda t: t.pt[1] - 0.3 * t.pt[0]) if ex else None
    return g

LETTERS = 'abcdefghijklmnopqrstuvwxyz'
def base(c):
    import unicodedata
    return unicodedata.normalize('NFD', c)[0]

def measure(glyphs, X):
    """glyphs : {caractère: contours}. Épaisseur de la plume, hauteurs et pentes des raccords d'après les traits réels."""
    S = Style(); S.X = X
    ref = [cs for c, cs in glyphs.items() if c in 'acdehilmnorstuv']
    S.w = med([2 * abs(sum(area(c) for c in cs)) / sum(Loop(c).L for c in cs) for cs in ref])
    an = {c: analyse(cs, S, base(c)) for c, cs in glyphs.items()}
    S.w = med([w for g in an.values() if g for t in g.tips for w in t.w[:12]])
    low = []; high = []; sl = []; reach = []; free = []; exits = ents = n = 0
    for c, g in an.items():
        if g is None or c not in LETTERS: continue
        n += 1; t = g.entry
        if t and t.d[-1] > 0.12 * X:
            ents += 1
            if t.pt[1] < 0.2 * X: reach.append(max(p[1] for p in t.m) / X)
        t = g.exit
        if not t or t.d[-1] < 0.12 * X: continue
        exits += 1
        if c in 'acdehiklmntux': low.append(t.pt[1] / X); free.append(min(p[1] for p in t.m) / X); sl.append(math.degrees(math.atan2(t.out[1], t.out[0])))
        if c in 'ovw': high.append(t.pt[1] / X)
    S.exits = exits / max(1, n); S.ents = ents / max(1, n); reach.sort(); S.reach = reach
    # Raccord bas : là où presque toutes les attaques et toutes les sorties sont encore détachées de leur lettre.
    free.sort(); lo = free[int(len(free) * 0.9)] if free else 0.12; hi = reach[len(reach) // 10] if reach else 0.3
    S.hj = clamp((lo + hi) / 2, 0.14, 0.24) * X
    S.aj = clamp((med(sl) if sl else 38) - 6, 26, 40)
    S.hh = clamp((med(high) if high else 0.9) - 0.24, 0.62, 0.72) * X; S.ah = -4.0
    return S, {c: analyse(cs, S, base(c)) for c, cs in glyphs.items()}          # relues avec l'épaisseur définitive

def nearest(t, dist):
    return min(range(len(t.m)), key=lambda i: abs(t.d[i] - dist))
def first(t, f):
    return next((i for i in range(len(t.m)) if f(t.m[i])), None)

def is_high(g, S):
    """Sortie haute (o, v, w, b…) : le trait ne redescend pas jusqu'au raccord bas, ou finit près de la hauteur d'x."""
    t = g.exit
    if t is None: return g.c in ('o', 'v', 'w', 'ø')
    end = min(m[1] for m, d in zip(t.m, t.d) if d <= 0.6 * S.X)
    return end > S.hj + 0.22 * S.X or t.pt[1] > 0.75 * S.X or climbs(t, S)

def climbs(t, S):
    """Le trait, suivi depuis son bout, remonte sans être vraiment descendu : c'est le bras d'un b, pas une sortie basse."""
    hit = next((i for i in range(len(t.m)) if t.m[i][1] <= S.hj), None)
    if hit is not None and hit > 4:                                          # le bras part à plat puis plonge à droite dans la panse : une vraie sortie tourne dans l'autre sens
        a, b = t.dir(2), t.dir(hit)
        if math.atan2(a[0] * b[1] - a[1] * b[0], a[0] * b[0] + a[1] * b[1]) > math.radians(38) and t.pt[1] > S.hj + 0.15 * S.X: return True
    m = t.pt[1]
    for _, y in t.m:
        if y < S.hj + 0.10 * S.X or y < t.pt[1] - 0.12 * S.X: return False
        m = min(m, y)
        if y > m + 0.06 * S.X: return True
    return False

def exit_join(g, S):
    """Raccord de sortie : ('L' ou 'H', Join)."""
    X, w = S.X, S.w; t = g.exit; high = is_high(g, S)
    if t is not None:
        rest = right_of(g, t, S)
        if not high:
            D = deg(S.aj); hit = [i for i in range(len(t.m)) if t.m[i][1] <= S.hj]      # du bout vers la lettre : premier point sous le raccord
            i0 = hit[0] if hit else len(t.m) - 1
            n = len(t.m) - 1; j = min(range(n + 1), key=lambda i: t.m[i][1])
            if not hit and t.pt[1] > S.hj and t.d[n] - t.d[j] > 0.12 * X:      # creux au-dessus du raccord (n) : on l'abaisse jusqu'à lui
                i = nearest(t, t.d[j] + 0.12 * X); p = t.m[i]; d = t.dir(i); x = max(t.m[j][0] + 0.22 * X, rest + 0.18 * X, p[0] + 0.12 * X)
                return 'L', Join(x, S.hj, D, cut=(t, i, ribbon(p, (-d[0], -d[1]), t.w[i], (x, S.hj), D, w)), kind='abaissée')
            if not hit and t.pt[1] > S.hj:                                   # le bout libre commence au-dessus du raccord : trait neuf, parti de la lettre
                d = t.dir(n); q = (t.m[n][0] + d[0] * 1.3 * w, t.m[n][1] + d[1] * 1.3 * w)
                x = max(rest + 0.18 * X, q[0] + 0.25 * X, t.m[n][0] + 0.10 * X); v = norm(-d[0], max(-0.35, min(0.1, -d[1])))
                return 'L', Join(x, S.hj, D, cut=(t, (t.a[n], t.b[n]), None), add=ribbon(q, v, w, (x, S.hj), D, w), kind='prolongée')
            i = nearest(t, t.d[i0] + (0.14 * X if i0 > 0 else 0.10 * X)); p = t.m[i]; d = t.dir(i); d = (-d[0], -d[1])
            if i0 > 0: x = t.m[i0][0]
            else:
                a = clamp((math.degrees(math.atan2(d[1], d[0])) + S.aj) / 2, 16, 60); x = p[0] + max(0.05 * X, (S.hj - p[1]) / math.tan(math.radians(a)))
            x = max(x, rest + 0.18 * X, p[0] + 0.12 * X)
            if p[1] < 0 and x - p[0] > X: g.exit = None; return exit_join(g, S)      # bas d'un jambage, trop loin du raccord : trait neuf depuis la lettre
            return 'L', Join(x, S.hj, D, cut=(t, i, ribbon(p, d, t.w[i], (x, S.hj), D, w)), kind='naturelle')
        D = deg(S.ah); d0 = t.dir(2); k = []                                 # racine : le début du bras, avant qu'il ne tourne dans la lettre
        for i in range(len(t.m)):
            d = t.dir(i)
            if t.d[i] > 0.45 * X or (i > 2 and d[0] * d0[0] + d[1] * d0[1] < 0.8): break
            k.append(i)
        i = nearest(t, max(0.0, t.d[k[-1]] - 0.05 * X))
        p = t.m[i]; d = t.dir(i); d = (-d[0], -d[1])
        x = max(min(t.pt[0], rest + 0.4 * X), rest + 0.18 * X, p[0] + 0.2 * X)
        return 'H', Join(x, S.hh, D, cut=(t, i, ribbon(p, d, t.w[i], (x, S.hh), D, w)), kind='haute')
    if high:                                                                 # o, v, w sans bras : on le crée au bord droit
        r = runs(g.bc, 0.84 * X) or runs(g.bc, 0.7 * X)
        if not r: return None
        D = deg(S.ah); p = (r[-1][1] - 0.6 * w, 0.84 * X); x = max(g.x1, p[0]) + 0.16 * X
        return 'H', Join(x, S.hh, D, add=ribbon(p, deg(0), w, (x, S.hh), D, w), kind='créée')
    # Pas de trait de sortie : on le crée depuis le bas de la lettre, côté droit.
    ys = [0.55 * w + 0.04 * X * k for k in range(12)]
    y = next((v for v in ys if (runs(g.bc, v) or [(0, -1e9)])[-1][1] > g.x1 - 0.35 * X), None)
    if y is None: return None
    a, b = runs(g.bc, y)[-1]; p = (max(b - w * 0.6, (a + b) / 2), y); xr = max([q[1] for k in range(12) for q in runs(g.bc, X * (0.0 + 0.6 * k / 11))] + [b])
    x = xr + 0.10 * X; D = deg(S.aj)
    return 'L', Join(x, S.hj, D, add=ribbon(p, deg(4), w, (x, S.hj), D, w), kind='créée')

def right_of(g, t, S):
    """Bord droit de la lettre sans son trait de sortie, entre la ligne de base et la hauteur d'x."""
    X = S.X; best = -1e9
    for k in range(16):
        y = S.hj + 0.12 * X + (0.88 * X - S.hj) * k / 15
        for a, b in runs(g.bc, y):
            # Une bande coupée par le trait de sortie libre ne compte pas.
            if any(abs(m[1] - y) < 0.06 * X and a - 2 <= m[0] <= b + 2 for m in t.m): continue
            best = max(best, b)
    return best

def edge(g, y, h):
    v = [r[0][0] for k in range(5) for r in [runs(g.bc, y + h * k / 4)] if r]
    return min(v) if v else g.x0

def left_of(g, t, S):
    """Bord gauche de la lettre sans son trait d'attaque."""
    X = S.X; best = 1e9
    for k in range(20):
        y = X * (0.02 + 0.98 * k / 19)
        for a, b in runs(g.bc, y):
            if a < best and not any(abs(m[1] - y) < 0.06 * X and a - 2 <= m[0] <= b + 2 for m in t.m): best = a
    return best

def notch(lp, s, sign, w):
    """Creux du contour (l'attaque quitte la lettre) après s, dans le sens sign. None si le contour file droit."""
    best = None; bt = math.radians(32)
    for k in range(-6, 31):
        u = s + sign * k * 0.1 * w; q = 0.5 * w
        A, P, B = lp.at(u - q), lp.at(u), lp.at(u + q); a = norm(P[0] - A[0], P[1] - A[1]); b = norm(B[0] - P[0], B[1] - P[1])
        turn = math.atan2(a[0] * b[1] - a[1] * b[0], a[0] * b[0] + a[1] * b[1])          # à gauche = creux
        if turn > bt: bt = turn; best = u
        elif best is not None and turn < bt - 0.35: break
    return best

def entry_join(g, S, high):
    j = entry_raw(g, S, high)
    if not high and j and j.cut and j.x > left_of(g, g.entry, S) + 0.25 * S.X:                               # « attaque » prise au milieu de la lettre : on s'appuie sur le flanc
        g.entry = None; j = entry_raw(g, S, high)
    return j

def entry_raw(g, S, high):
    X, w = S.X, S.w; y = S.hh if high else S.hj; D = deg(S.ah if high else S.aj); t = g.entry
    if t is not None and high:
        j = stem_join(g, S)
        if j: return j
    if t is not None:
        if not high:
            dip = min((i for i in range(len(t.m)) if t.d[i] <= 0.6 * X), key=lambda i: t.m[i][1])      # point le plus bas du départ : certaines attaques plongent avant de monter
            below = min(t.pt[1], t.m[dip][1]) < S.hj; up = [i for i in range(dip, len(t.m)) if t.m[i][1] >= S.hj]
            if below and up:                                       # attaque venue de la base : coupée à la hauteur du raccord
                i0 = up[0]; i = nearest(t, t.d[i0] + 0.16 * X); p = t.m[i]; x = min(t.m[i0][0], p[0] - 0.08 * X)
            elif below:                                                      # l'attaque entre dans la lettre avant le raccord (e) : trait neuf jusque dans la lettre
                n = len(t.m) - 1; d = t.dir(n); q = (t.m[n][0] + d[0] * 0.8 * w, max(t.m[n][1] + d[1] * 0.8 * w, S.hj + 0.05 * X)); x = min(t.m[n][0] - 0.10 * X, q[0] - 0.24 * X)
                return Join(x, y, D, cut=(t, (t.a[n], t.b[n]), None), add=ribbon((x, y), D, w, q, deg(28), 0.8 * w), kind='prolongée')
            else:
                i = nearest(t, 0.08 * X); p = t.m[i]; d = t.dir(i)
                a = clamp((math.degrees(math.atan2(d[1], d[0])) + S.aj) / 2, clamp(30 + 45 * (p[1] - S.hj) / X, 30, 64), 66)
                x = p[0] - max(0.10 * X, (p[1] - S.hj) / math.tan(math.radians(a)))
        else:
            lo = min((i for i in range(len(t.m)) if t.d[i] <= 0.6 * X), key=lambda i: t.m[i][1]) if t.pt[1] < 0.3 * X else 0
            i = lo; top = t.m[lo][1]                                          # première montée, petites hésitations comprises
            for k in range(lo, len(t.m)):
                yk = t.m[k][1]
                if yk > 0.78 * X or yk < top - 0.05 * X: break
                if yk >= top: top = yk; i = k
            while i > lo and t.dir(i)[1] <= 0.2: i -= 1
            if i == lo or t.m[i][1] - t.m[lo][1] < 0.08 * X: i = nearest(t, t.d[lo] + 0.08 * X)
            p = t.m[i]
            x = p[0] - max(0.24 * X, 0.8 * (S.hh - p[1]))
        d = t.dir(i)
        return Join(x, y, D, cut=(t, i, ribbon(p, (-d[0], -d[1]), t.w[i], (x, y), (-D[0], -D[1]), w)), kind='naturelle')
    if g.up is not None:                                                     # la lettre commence par un jambage : on monte jusqu'à son sommet
        t = g.up; i = nearest(t, 0.12 * X); p = t.m[i]; d = deg(68 if not high else 40)
        x = p[0] - max(0.24 * X, (p[1] - y) / math.tan(math.radians((S.aj + 68) / 2)))
        return Join(x, y, D, add=ribbon((x, y), D, w, p, d, w), kind='jambage')
    if not high:                                                             # panse : le trait monte s'appuyer sur son flanc
        if g.c == 'x':                                                       # x : le trait monte jusqu'au crochet du haut
            yp, (e, b) = flank(g, S, 0.86 * X, 0.7, 0.98); p = (e + min(0.5 * w, (b - e) / 2), yp); x = p[0] - (yp - S.hj) / math.tan(math.radians(62))
            return Join(x, y, D, add=ribbon((x, y), D, w, p, deg(40), w), kind='panse')
        yp, (e, b) = flank(g, S, 0.45 * X, 0.24, 0.8); p = (e + min(0.5 * w, (b - e) / 2), yp); x = p[0] - max(0.14 * X, (yp - S.hj) / math.tan(math.radians((S.aj + 62) / 2)))
        return Join(x, y, D, add=ribbon((x, y), D, w, p, deg(62), w), kind='panse')
    yp, (e, b) = flank(g, S, S.hh, 0.06, 0.94)
    p = (e + min(0.55 * w, (b - e) / 2), yp); x = min(e - 0.02 * X, g.x0 + 0.06 * X)
    return Join(x, y, D, add=ribbon((x, y), D, w, p, deg(12), w), kind='panse')

def flank(g, S, y0, lo, hi):
    """Flanc gauche de la lettre, à la hauteur la plus proche de y0 entre lo et hi (en hauteur d'x)."""
    n = int(round((hi - lo) / 0.04)) + 1
    fl = [(v, r[0]) for v in sorted((S.X * (lo + 0.04 * k) for k in range(n)), key=lambda v: abs(v - y0)) for r in [runs(g.bc, v)] if r]
    if not fl: return y0, (g.x0, g.x0 + S.w)
    return next((q for q in fl if q[1][0] < g.x0 + 0.3 * S.X), min(fl, key=lambda q: q[1][0]))

def stem_join(g, S):
    """Après une sortie haute, i, u, j, p, t… : l'attaque depuis la base disparaît, le bras rejoint directement le haut du jambage."""
    X, w = S.X, S.w; t = g.entry
    if t.pt[1] > 0.3 * X or max(m[1] for m in t.m) > 0.80 * X: return None
    r = runs(g.bc, 0.82 * X)
    if not r or r[0][1] - r[0][0] > 2.6 * w: return None
    lp = t.loop; n = len(t.m) - 1; a = notch(lp, t.a[n], -1, w)            # a : dessous de l'attaque, contre le jambage ; b : dessus
    if a is None: return None
    b = notch(lp, t.b[n], 1, w)
    if b is None:                                                            # pas de creux au-dessus : on remonte le flanc jusqu'à 0,72 hauteur d'x
        b = t.b[n]
        while lp.at(b)[1] < 0.72 * X and b - t.b[n] < 8 * w: b += 0.1 * w
    A, B = lp.at(a), lp.at(b)
    if B[1] < A[1] or abs(A[0] - B[0]) > 0.4 * X: return None
    side = []                                                                # flanc gauche du jambage, caché par l'attaque : flanc droit moins l'épaisseur
    def right(y, x): return next((q[1] for q in runs(g.bc, y) if q[1] > x), x + w)
    wa = clamp(right(A[1], A[0] + 0.1 * w) - A[0], 0.6 * w, 1.6 * w); wb = clamp(right(B[1], B[0] + 0.1 * w) - B[0], 0.6 * w, 1.6 * w)
    for k in range(1, 6):
        f = k / 6; y = A[1] + (B[1] - A[1]) * f; c = A[0] + (B[0] - A[0]) * f; side.append((c - (c - clamp(right(y, c) - wa - (wb - wa) * f, c - 0.9 * w, c)) * min(1, 3 * f, 3 - 3 * f), y))
    p = (r[0][0] + 0.55 * w, 0.82 * X); D = deg(S.ah); x = p[0] - 0.36 * X
    return Join(x, S.hh, D, cut=(t, (a, b, side), None), add=ribbon((x, S.hh), D, w, p, deg(42), w), kind='jambage')

def shape(cs, joins):
    """Contours de la lettre avec ses raccords."""
    cuts = {}; add = []
    for j in joins:
        if j is None: continue
        if j.add: add.append(stroke(j.add))
        if j.cut: cuts.setdefault(j.cut[0].li, []).append(j.cut)
    out = []
    for i, c in enumerate(cs):
        if i not in cuts: out.append(list(c)); continue
        lp = Loop(c); L = lp.L; cc = sorted((((k[0] if r is None else t.a[k]) % L, (k[1] if r is None else t.b[k]) % L, r, k[2] if r is None and len(k) > 2 else []) for t, k, r in cuts[i]), key=lambda v: v[0]); pts = []
        # Du bord droit d'une coupe au bord gauche de la suivante : contour d'origine, sommets inchangés.
        for n, (a, b, r, mid) in enumerate(cc):
            na = cc[(n + 1) % len(cc)][0]
            if r: l, cap, rr = sides(r); pts += l[1:] + cap + rr[:-1]
            pts += mid; span = (na - b) % L
            if span == 0: span = L
            pts.append(lp.at(b)); v = [(((s - b) % L), q) for s, q in zip(lp.s, c)]
            pts += [q for u, q in sorted(v, key=lambda z: z[0]) if 1e-6 < u < span - 1e-6]; pts.append(lp.at(na))
        out.append(pts)
    return out + add
