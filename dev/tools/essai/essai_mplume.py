#!/usr/bin/env python3
"""Essai de bout en bout de mPLUME sur la tablette branchée (stylet simulé par adb).

Usage : essai_mplume.py <étape> [...]   (étapes : stylo, cahier, planche, chiffres, revoir, texte, envoyer, doigt, captures, intensif)
Les captures vont dans dev/work/controles/. Rien n'est envoyé ailleurs que sur la tablette.
"""
import math, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
OUT = os.path.join(ROOT, "dev", "work", "controles")
PKG = "fr.stephan.mplume"
os.makedirs(OUT, exist_ok=True)


def sh(cmd, timeout=120):
    return subprocess.run(["adb", "shell", cmd], capture_output=True, text=True, timeout=timeout).stdout


def nodes():
    sh("input keyevent KEYCODE_WAKEUP; uiautomator dump /sdcard/mplume-ui.xml")
    xml = subprocess.run(["adb", "exec-out", "cat /sdcard/mplume-ui.xml"], capture_output=True).stdout.decode("utf-8", "replace")
    out = []
    for n in ET.fromstring(xml).iter("node"):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if m:
            out.append((n.get("text", ""), n.get("content-desc", ""), tuple(map(int, m.groups())), n.get("enabled") == "true"))
    return out


def find(text=None, desc=None, starts=None, contains=None):
    for t, d, b, en in nodes():
        if (text is not None and t == text) or (desc is not None and d == desc) or (starts and t.startswith(starts)) or (contains and contains in t):
            return b, en
    return None, False


def texts():
    return [t for t, _, _, _ in nodes() if t]


def tap(text=None, **kw):
    b, en = find(text, **kw)
    if not b:
        raise SystemExit("introuvable : %s %s" % (text, kw))
    # Au stylet : sur les écrans d'écriture, le doigt est ignoré.
    sh("input stylus tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    time.sleep(0.6)
    return en


def stroke(pts):
    pts = [(int(x), int(y)) for x, y in pts]
    cmd = ["input stylus motionevent DOWN %d %d" % pts[0]] + ["input stylus motionevent MOVE %d %d" % p for p in pts[1:]] + ["input stylus motionevent UP %d %d" % pts[-1]]
    sh("; ".join(cmd))


def finger(pts):
    pts = [(int(x), int(y)) for x, y in pts]
    sh("; ".join(["input touchscreen motionevent DOWN %d %d" % pts[0]] + ["input touchscreen motionevent MOVE %d %d" % p for p in pts[1:]] + ["input touchscreen motionevent UP %d %d" % pts[-1]]))


def glyph(cx, base, xh, seed=0, tall=False):
    """Une lettre plausible : une boucle (panse) et une hampe, un peu différente à chaque tracé."""
    r = xh * (0.42 + 0.04 * (seed % 3))
    h = xh * (1.5 if tall else 1.0)
    cy = base - r
    loop = [(cx + r * math.cos(a), cy - r * math.sin(a)) for a in [math.pi * 2 * k / 10 + 0.3 * seed for k in range(11)]]
    stem = [(cx + r + 2, base - h + 4 * seed), (cx + r + 3 + seed, base - h / 2), (cx + r + 4, base)]
    return [loop, stem]


def shot(name):
    time.sleep(0.8)
    data = subprocess.run(["adb", "exec-out", "screencap -p"], capture_output=True).stdout
    open(os.path.join(OUT, name + ".png"), "wb").write(data)
    print("capture", name)


def pad():
    b, _ = find(desc="Zone d'écriture")
    if not b:
        raise SystemExit("pas de zone d'écriture")
    return b


def stylo():
    tap(starts="Commencer")
    x0, y0, x1, y1 = pad(); w = x1 - x0; f = w / 560
    stroke([(x0 + (60 + 64 * k) * f, y0 + (96 - 2 * (k % 2)) * f) for k in range(6)])
    stroke([(x0 + (478 + 28 * math.cos(a)) * f, y0 + (90 + 28 * math.sin(a)) * f) for a in [k * 0.6 for k in range(12)]])
    for i in range(6):
        for s in glyph(x0 + (90 + 70 * i) * f, y0 + 250 * f, 60 * f, i, tall=(i == 0)):
            stroke(s)
    shot("02-stylo")
    tap("C'est bon")


def cahier(n=4):
    for i in range(n):
        x0, y0, x1, y1 = pad(); w = x1 - x0; f = w / 560
        for k, cx in enumerate([124, 292, 460]):
            for s in glyph(x0 + cx * f, y0 + 225 * f, 70 * f, k + i):
                stroke(s)
            time.sleep(0.3)
        if i == 1:
            shot("03a-cahier")
        tap(starts="Suivant")


def planche(n=2):
    tap("Planche")
    for i in range(n):
        for k in range(3):
            x0, y0, x1, y1 = pad(); h = y1 - y0; f = (x1 - x0) / 560
            u = min(100 * f, h * 0.24)
            for s in glyph(x0 + 280 * f, y0 + h * 0.69, u, k):
                stroke(s)
            if i == 0 and k == 1:
                shot("03b-planche")
            tap("Tracé suivant") if k < 2 else tap(starts="Suivant")
    tap("Cahier")


def chiffres():
    accueil()
    tap("Chiffres")
    for i in range(10):
        x0, y0, x1, y1 = pad(); f = (x1 - x0) / 560
        for s in glyph(x0 + 124 * f, y0 + 225 * f, 70 * f, i, tall=True):
            stroke(s)
        tap(starts="Suivant") if i < 9 else tap("Terminer")
    shot("04-fin-chapitre")


def accueil():
    """Revient à l'accueil de mPLUME, quel que soit l'écran."""
    sh("am start -n %s/.MainActivity" % PKG); time.sleep(1)
    for _ in range(4):
        if find(starts="Planche ·")[0]:
            return
        sh("input keyevent BACK"); time.sleep(0.8)
        if PKG not in sh("dumpsys activity activities | grep mResumedActivity"):
            sh("am start -n %s/.MainActivity" % PKG); time.sleep(1)


def revoir():
    b, _ = find(starts="Revoir")
    if b:
        tap(starts="Revoir")
    else:
        accueil()
        b, _ = find(starts="Planche ·")
        sh("input tap %d %d" % (b[0] + 40, b[3] + 72)); time.sleep(0.8)
    tap("+"); tap("+")
    shot("06-revoir")
    tap("Garder")


def texte():
    accueil()
    tap("Texte de liaison")
    x0, y0, x1, y1 = pad(); f = (x1 - x0) / 560
    for row, base in enumerate([95, 210]):
        x = 26
        for word in range(4):
            for c in range(4):
                for s in glyph(x0 + (x + 10) * f, y0 + base * f, 36 * f, c):
                    stroke(s)
                x += 26
            x += 22
            if x > 500:
                break
    shot("05-texte")
    tap("↶ Effacer le mot")
    shot("05-texte-efface")
    tap("Phrase suivante")


def envoyer():
    accueil()
    tap("⋯"); tap("Envoyer à mFONTS")
    shot("07-envoyer")
    tap("Enregistrer le fichier"); time.sleep(3)
    t = [x for x in texts() if x.startswith("✓ Enregistré")]
    print(t)
    shot("07-envoyer-fait")
    name = t[0].split(": ", 1)[1] if t else "Mon écriture.mplume"
    dst = os.path.join(OUT, "export.mplume")
    subprocess.run(["adb", "pull", "/sdcard/Documents/mPLUME/" + name, dst], check=True)
    subprocess.run([sys.executable, "-I", os.path.join(HERE, "valider_mplume.py"), dst], check=True)


def doigt():
    """Le doigt ne doit rien écrire : on compare les tracés avant / après."""
    tap(starts="Continuer") if find(starts="Continuer")[0] else None
    x0, y0, x1, y1 = pad(); f = (x1 - x0) / 560
    before = subprocess.run(["adb", "exec-out", "screencap -p"], capture_output=True).stdout
    finger([(x0 + 100 * f, y0 + 150 * f), (x0 + 200 * f, y0 + 200 * f), (x0 + 300 * f, y0 + 150 * f)])
    time.sleep(1.5)
    after = subprocess.run(["adb", "exec-out", "screencap -p"], capture_output=True).stdout
    open(os.path.join(OUT, "doigt-avant.png"), "wb").write(before); open(os.path.join(OUT, "doigt-apres.png"), "wb").write(after)
    print("doigt : écran", "inchangé" if before == after else "modifié (à vérifier)")




def police():
    """Fabrique la police sur la tablette dans les 3 formats, puis la contrôle sur le Mac (CoreText)."""
    accueil(); tap("⋯"); tap("Envoyer à mFONTS")
    for fmt in ["TTF", "OTF", "WOFF"]:
        tap(fmt); tap("Créer la police")
        for _ in range(60):
            t = [x for x in texts() if x.startswith("✓ ") and "caractères" in x or x.startswith("La police")]
            if t: break
            time.sleep(1)
        print(fmt, t)
        if fmt == "TTF": shot("07-police")
        name = t[0][2:].split(" · ")[0]
        dst = os.path.join(OUT, "police." + fmt.lower())
        subprocess.run(["adb", "pull", "/sdcard/Documents/mPLUME/" + name, dst], check=True, capture_output=True)
        subprocess.run(["swift", os.path.join(HERE, "verifier_police.swift"), dst], check=True)


def ecrans(prefix):
    """Capture les 8 écrans dans l'état courant (thème, langue). Navigation par l'accueil, sans texte localisé."""
    accueil(); shot(prefix + "-1-accueil")
    # Rangées de chapitres : stylo, minuscules… dans l'ordre ; on touche par position.
    rows = [b for t, d, b, e in nodes() if re.fullmatch(r"\d+/\d+", t)]
    def row(i):
        b = rows[i]; sh("input tap %d %d" % (b[0] - 300, (b[1] + b[3]) // 2)); time.sleep(1)
    row(0); shot(prefix + "-2-stylo"); accueil()
    row(1); shot(prefix + "-3-saisie"); accueil()
    row(3); shot(prefix + "-4-fin"); accueil()
    rows = [b for t, d, b, e in nodes() if re.fullmatch(r"\d+/\d+", t)]
    if len(rows) > 6: row(6)
    else:
        sh("input swipe 600 1500 600 600 300"); time.sleep(1)
        rows = [b for t, d, b, e in nodes() if re.fullmatch(r"\d+/\d+", t)]; row(len(rows) - 1)
    shot(prefix + "-5-texte"); accueil()
    b, _ = find(contains="·")
    b = [bb for t, d, bb, e in nodes() if " · " in t and bb[1] < 600][0]
    sh("input tap %d %d" % (b[0] + 40, b[3] + 72)); time.sleep(1); shot(prefix + "-6-revoir"); accueil()
    tap("⋯"); shot(prefix + "-0-reglages")
    btn = [bb for t, d, bb, e in nodes() if "mFONTS" in t][0]
    sh("input tap %d %d" % ((btn[0] + btn[2]) // 2, (btn[1] + btn[3]) // 2)); time.sleep(1); shot(prefix + "-7-envoyer")


def reglage(label):
    accueil(); tap("⋯"); tap(label); time.sleep(1.5)


def jumeler(code_file):
    """Jumelage : touche Jumeler, lit le code affiché par le récepteur du Mac, le tape, valide."""
    accueil(); tap("⋯"); tap("Envoyer à mFONTS")
    if os.path.exists(code_file): os.rename(code_file, code_file + ".old")
    tap("Jumeler avec le Mac")
    for _ in range(40):
        if os.path.exists(code_file): break
        time.sleep(0.5)
    code = open(code_file).read().strip(); print("code du Mac", code)
    time.sleep(1); shot("08-jumelage")
    b = [bb for t, d, bb, e in nodes() if t == "" and bb[3] - bb[1] > 100 and bb[1] > 800 and (bb[2] - bb[0]) > 400]
    tap("Valider") if False else None
    sh("input tap %d %d" % (300, (find(text="Valider")[0][1] + find(text="Valider")[0][3]) // 2)); time.sleep(0.5)
    sh("input text %s" % code); time.sleep(0.5); sh("input keyevent BACK"); time.sleep(0.5)
    tap("Valider"); time.sleep(3)
    for _ in range(8):
        t = [x for x in texts() if "Jumel" in x or "code" in x.lower() or "Mac" in x and "Accept" in x]
        if any("Jumelée avec" in x or "refusé" in x for x in t): break
        time.sleep(1)
    print(t)


def oublier():
    accueil(); tap("⋯"); tap("Envoyer à mFONTS")
    if find(text="Oublier ce Mac")[0]: tap("Oublier ce Mac")


def envoyer_mac():
    accueil(); tap("⋯"); tap("Envoyer à mFONTS"); tap("Envoyer au Mac")
    for _ in range(60):
        t = [x for x in texts() if x.startswith("✓ Reçu") or "échoué" in x or "introuvable" in x or "coupé" in x]
        if t: break
        time.sleep(1)
    print(t); shot("08-envoye")


def actif(label):
    """État d'un bouton Compose : le libellé se dit toujours actif, il faut regarder aussi ses parents."""
    nodes()
    root = ET.fromstring(subprocess.run(["adb", "exec-out", "cat /sdcard/mplume-ui.xml"], capture_output=True).stdout.decode("utf-8", "replace"))
    def walk(n, ok):
        ok = ok and n.get("enabled", "true") == "true"
        if n.get("text") == label: return ok
        for c in n:
            r = walk(c, ok)
            if r is not None: return r
    return walk(root, True)


def signature():
    """Signature et paraphe d'essai, trois formats récupérés dans dev/work/controles, puis tout est effacé dans l'appli."""
    accueil()
    sh("input touchscreen swipe 600 1500 600 300 200"); time.sleep(0.8); shot("20-accueil-signature")
    for _ in range(4):
        time.sleep(1)
        if "à signer" in texts(): break
    else: raise SystemExit("une signature existe déjà : essai abandonné")
    tap("Ma signature"); shot("21-signature-vide")
    b, _ = find(desc="Zone d'écriture au stylet")
    b = b or next(x for t, d, x, e in nodes() if d and x[3] - x[1] > 350)
    x0, y0, w, h = b[0], b[1], b[2] - b[0], b[3] - b[1]; base = y0 + .64 * h
    X = lambda u: x0 + w * u; Y = lambda mm: base + mm * 10.6
    stroke([(X(.2 + .07 * math.cos(a)), Y(-9 - 9 * math.sin(a))) for a in [.5 + 5.4 * i / 16 for i in range(17)]])
    stroke([(X(.27 + .5 * i / 28), Y(-3.5 + (3.5 * math.cos(i * 1.1)) * (1 - i / 40))) for i in range(29)])
    stroke([(X(.8 - .62 * i / 8), Y(5 - 2 * i / 8)) for i in range(9)])
    tap("Paraphe")
    stroke([(X(.45 + .1 * math.cos(a)), Y(-9 - 9 * math.sin(a))) for a in [.5 + 6.5 * i / 18 for i in range(19)]])
    tap("Signature"); shot("22-signature")
    for f in ("PNG", "PDF", "TTF"):
        tap(f); tap("Enregistrer")
        for _ in range(20):
            t = [x for x in texts() if x.startswith("✓ ") or "enregistrer" in x.lower() and ":" in x]
            if t: break
        print(f, t)
        name = t[0][2:].rsplit(", dans", 1)[0]
        subprocess.run(["adb", "pull", "/sdcard/Documents/mPLUME/" + name, os.path.join(OUT, "signature." + f.lower())], check=True, capture_output=True)
    shot("23-signature-enregistree")


def signature_effacer():
    accueil(); sh("input touchscreen swipe 600 1500 600 300 200"); time.sleep(0.8); tap("Ma signature")
    tap("Recommencer"); print("Rétablir proposé :", bool(find("Rétablir")[0])); tap("Rétablir"); print("revenue :", actif("Recommencer")); tap("Recommencer")
    tap("Paraphe"); tap("Recommencer"); tap("PNG")
    print("Enregistrer désactivé sans encre :", not actif("Enregistrer"))


if __name__ == "__main__":
    for step in sys.argv[1:]:
        globals()[step]()
