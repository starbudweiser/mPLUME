#!/usr/bin/env python3
"""Écriture manuscrite simulée : des événements bruts sur le stylet de la tablette (pression, vitesse),
avec des courbes lissées. Sert à l'essai « signature » : ecriture_simulee.py signature"""
import math, os, subprocess, sys, tempfile, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import essai_mplume as e

PAD = "/dev/input/event5"                     # huion-ts
K = 22536 / 1200                              # unités du stylet par pixel

# Une signature inventée (« Camille »), x vers la droite, y vers le haut, hauteur d'x = 1.
MOT = [(2.0,2.5),(1.7,2.95),(1.1,2.85),(.4,2.1),(.1,1.0),(.35,.2),(1.0,0),(1.7,.35),(2.3,.95),
       (3.1,1.0),(2.7,1.05),(2.3,.6),(2.35,.1),(2.75,.05),(3.1,.5),(3.2,1.0),(3.12,.45),(3.2,.05),(3.55,.1),
       (3.9,.6),(4.15,1.0),(4.35,.85),(4.3,0),(4.4,.55),(4.75,1.0),(4.95,.8),(4.9,0),(5.0,.55),(5.35,1.0),(5.55,.8),(5.5,.25),(5.65,.05),(5.95,.2),
       (6.2,.65),(6.4,1.05),(6.3,.35),(6.42,.05),(6.75,.15),
       (7.2,.9),(7.65,2.0),(7.68,2.6),(7.45,2.6),(7.22,1.6),(7.1,.5),(7.25,.05),(7.6,.15),
       (8.05,.9),(8.5,2.0),(8.53,2.6),(8.3,2.6),(8.07,1.6),(7.95,.5),(8.1,.05),(8.45,.15),
       (8.9,.45),(9.35,.75),(9.35,1.02),(9.05,1.02),(8.87,.6),(8.92,.15),(9.28,0),(9.72,.2),(10.3,.7)]
POINT = [(6.55,1.5),(6.66,1.64)]
SOULIGNE = [(10.1,-.3),(8.0,-.62),(5.0,-.78),(2.0,-.85),(.7,-1.0),(1.4,-1.12),(3.5,-1.0),(6.5,-.82),(9.6,-.72)]
C = [(2.0,2.5),(1.7,2.95),(1.1,2.85),(.4,2.1),(.1,1.0),(.35,.2),(1.0,0),(1.7,.35),(2.4,1.2),(2.85,2.2)]
R = [(2.85,2.55),(2.65,1.6),(2.5,.7),(2.4,0),(2.55,1.2),(2.8,2.4),(3.4,2.75),(3.95,2.45),(3.8,1.8),(3.2,1.45),(2.75,1.42),(3.25,1.1),(3.65,.4),(4.0,.05),(4.45,.25),(4.9,.75)]
BOUCLE = [(4.9,.75),(4.3,-.35),(2.4,-.7),(.6,-.55),(.3,-.25),(1.2,-.3),(3.0,-.45),(5.2,-.3)]


def spline(pts, pas):
    """Catmull-Rom : passe par les points, échantillonnée tous les [pas] environ."""
    p = [pts[0]] + list(pts) + [pts[-1]]; out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = p[i-1:i+3]
        n = max(2, int(math.dist(b, c) / pas) + 1)
        for j in range(n):
            t = j / n
            out.append(tuple(0.5 * (2*b[k] + (c[k]-a[k])*t + (2*a[k]-5*b[k]+4*c[k]-d[k])*t*t + (3*b[k]-a[k]-3*c[k]+d[k])*t*t*t) for k in (0, 1)))
    out.append(pts[-1])
    return out


def pressions(q):
    """Plus appuyé en descendant, léger en montant ; attaque et fin effilées ; lissé."""
    n = len(q); v = []
    for i in range(n):
        a, b = q[max(0, i-1)], q[min(n-1, i+1)]
        v.append(.46 - .3 * (b[1]-a[1]) / (math.dist(a, b) or 1))
    v = [sum(v[max(0, i-2):i+3]) / len(v[max(0, i-2):i+3]) for i in range(n)]
    return [max(.06, min(.9, x * min(1, .35 + min(i, n-1-i) / 5))) for i, x in enumerate(v)]


def tracer(traits):
    """[traits] : listes de (x px, y px, pression) ; écrit un script sendevent et l'exécute sur la tablette."""
    l = ["d=%s" % PAD]
    ev = lambda t, c, v: l.append("sendevent $d %d %d %d" % (t, c, v))
    for tr in traits:
        x, y, p = tr[0]
        ev(1,320,1); ev(3,0,round(x*K)); ev(3,1,round(y*K)); ev(3,24,round(p*8191)); ev(1,330,1); ev(0,0,0)
        for x, y, p in tr[1:]:
            ev(3,0,round(x*K)); ev(3,1,round(y*K)); ev(3,24,round(p*8191)); ev(0,0,0)
        ev(3,24,0); ev(1,330,0); ev(0,0,0); ev(1,320,0); ev(0,0,0)
        l.append("sleep 0.2")
    with tempfile.NamedTemporaryFile("w", suffix=".sh", delete=False) as f:
        f.write("\n".join(l) + "\n")
    subprocess.run(["adb", "push", f.name, "/data/local/tmp/ecriture.sh"], check=True, capture_output=True)
    e.sh("sh /data/local/tmp/ecriture.sh", timeout=240); time.sleep(1)


def poser(courbes, ox, base, u, pente=.28):
    """Courbes en unités d'écriture → traits en pixels, penchés."""
    out = []
    for c in courbes:
        q = spline(c, .11); pr = pressions(q)
        out.append([(ox + (x + pente*y) * u, base - y * u, p) for (x, y), p in zip(q, pr)])
    return out


def signature():
    e.accueil(); e.sh("input touchscreen swipe 600 1500 600 300 200"); time.sleep(1.5); e.tap("Ma signature")
    for nom in ("Signature", "Paraphe"):                        # efface les traits d'essai précédents
        e.tap(nom)
        if e.actif("Recommencer"): e.tap("Recommencer")
    b = next(x for t, d, x, en in e.nodes() if d and x[3] - x[1] > 350)
    base = b[1] + .66 * (b[3] - b[1]); w = b[2] - b[0]
    e.tap("Signature"); tracer(poser([MOT, POINT, SOULIGNE], b[0] + .05*w, base, w / 12.2))
    e.tap("Paraphe"); tracer(poser([C, R, BOUCLE], b[0] + .2*w, base, w / 9.5))
    e.shot("24-paraphe"); e.tap("Signature"); e.shot("22-signature")
    for f in ("PNG", "PDF", "TTF"):
        e.tap(f); e.tap("Enregistrer")
        for _ in range(20):
            t = [x for x in e.texts() if x.startswith("✓ ")]
            if t: break
        print(f, t)
        name = t[0][2:].rsplit(", dans", 1)[0]
        subprocess.run(["adb", "pull", "/sdcard/Documents/mPLUME/" + name, os.path.join(e.OUT, "signature." + f.lower())], check=True, capture_output=True)


if __name__ == "__main__":
    signature()
