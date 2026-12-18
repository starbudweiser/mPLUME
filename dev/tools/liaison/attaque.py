# Essais hostiles contre le récepteur : il doit refuser sans rien révéler ni planter.
import socket, struct, json, os, hashlib
def conv(frames, read=True):
    s = socket.create_connection(("127.0.0.1", 47931), timeout=5)
    for f in frames: s.sendall(struct.pack(">I", len(f)) + f)
    try:
        h = s.recv(4)
        if len(h) < 4: return "fermé"
        n = struct.unpack(">I", h)[0]; d = b""
        while len(d) < n: d += s.recv(n - len(d))
        return d[:80]
    except Exception as e: return "fermé (%s)" % type(e).__name__
    finally: s.close()
print("id inconnu      :", conv([json.dumps({"op":"hello","id":"inconnu"}).encode()]))
print("id dangereux    :", conv([json.dumps({"op":"hello","id":"../../etc"}).encode()]))
print("charabia        :", conv([os.urandom(64)]))
print("trame géante    :", conv([b"x"], read=True) if False else "—")
s = socket.create_connection(("127.0.0.1", 47931), timeout=5); s.sendall(struct.pack(">I", 0x7fffffff)); print("longueur 2 Go   :", s.recv(4) or b"ferme"); s.close()
# Engagement faux : pair3 qui ne correspond pas au commit.
s = socket.create_connection(("127.0.0.1", 47931), timeout=5)
def send(o): b = json.dumps(o).encode(); s.sendall(struct.pack(">I", len(b)) + b)
def recv():
    h = s.recv(4)
    if len(h) < 4: return None
    n = struct.unpack(">I", h)[0]; d = b""
    while len(d) < n: d += s.recv(n - len(d))
    return d
send({"op":"pair1","id":"tab-attaque","device":"x","commit":"00"*32}); r = recv(); print("pair2 reçu      :", r is not None)
send({"op":"pair3","pub":"AAAA","nonce":"AAAAAAAAAAAAAAAAAAAAAA=="}); print("engagement faux :", recv() or "fermé, pas de code affiché")
s.close()

# Trame trop grosse avant authentification (100 Ko) : refusée.
s = socket.create_connection(("127.0.0.1", 47931), timeout=5); s.sendall(struct.pack(">I", 100000) + b"x" * 1000)
try: print("100 Ko sans clé  :", s.recv(4) or "fermé")
except Exception as e: print("100 Ko sans clé  : fermé")
s.close()
# Plus de 4 connexions simultanées : les suivantes sont coupées.
cs = [socket.create_connection(("127.0.0.1", 47931), timeout=3) for _ in range(6)]
import time; time.sleep(0.5)
res = []
for c in cs:
    try: c.settimeout(0.5); r = c.recv(1); res.append("fermée" if r == b"" else "ouverte")
    except socket.timeout: res.append("ouverte")
    except Exception: res.append("fermée")
print("6 connexions     :", res)
for c in cs: c.close()
