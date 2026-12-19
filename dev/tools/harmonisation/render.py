import json, sys
from PIL import Image, ImageDraw
d=json.load(open(sys.argv[1])); out=sys.argv[2]
G={}
for g in d['glyphs']: G.setdefault(g['char'],g)
K=float(sys.argv[3]) if len(sys.argv)>3 else 14  # px/mm
U=14/K
rows=sys.argv[4].split("|") if len(sys.argv)>4 else ["abcdefghijklmnopqrstuvwxyz","ABCDEFGHIJKLMNOPQRSTUVWXYZ","0123456789 éèàçù","le 12 mars 2026, Marie écrit"]
W=1900; H=int(len(rows)*12*14+40)
im=Image.new('L',(W,H),255); dr=ImageDraw.Draw(im)
for r,txt in enumerate(rows):
    base=20+ (r+1)*12*14 - 4*14
    for yy,c in ((0,120),):  dr.line([(0,base),(W,base)],fill=c)
    x=10
    for ch in txt:
        if ch==' ': x+=2.5*14; continue
        g=G.get(ch)
        if not g: continue
        S=g['traces'][0]['strokes']; xs=[p[0] for s in S for p in s]; x0=min(xs)
        for s in S:
            pts=[(x+(p[0]-x0)*K, base+p[1]*K) for p in s]
            if len(pts)>1: dr.line(pts,fill=0,width=4,joint='curve')
        x+=(max(xs)-x0)*K+0.8*14
im.save(out)
