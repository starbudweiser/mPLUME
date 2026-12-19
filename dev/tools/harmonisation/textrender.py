import json, sys
from PIL import Image, ImageDraw
sys.path.insert(0,'.'); import space
def render(d, sp, lines, K=10, title=''):
    G={}
    for g in d['glyphs']: G.setdefault(g['char'],g)
    W=1500; LH=16*K; im=Image.new('L',(W,len(lines)*LH+30),255); dr=ImageDraw.Draw(im); dr.text((8,4),title,fill=0)
    for r,txt in enumerate(lines):
        base=30+r*LH+11*K; x=10
        dr.line([(0,base),(W,base)],fill=200)
        for ch in txt:
            if ch==' ': x+=2.2*K; continue
            g=G.get(ch)
            if not g: continue
            S=g['traces'][0]['strokes']; xs=[p[0] for s in S for p in s]; x0=min(xs)-space.HW; x1=max(xs)+space.HW
            l,rr=sp(ch)
            x+=l*K
            for s in S:
                pts=[(x+(p[0]-x0)*K, base+p[1]*K) for p in s]
                if len(pts)>1: dr.line(pts,fill=0,width=3,joint='curve')
            x+=(x1-x0)*K+rr*K
    return im
if __name__=='__main__':
    d=json.load(open('apres.mplume')); o,W=space.spacing(d)
    lines=['minimum le chat noir dort','Portez ce vieux whisky','au juge blond qui fume','HAMBURG Nantes 2026 0147','le 24/12 a 18 h 30, 1 001']
    a=render(d,lambda c:(0.6,0.6),lines,title='AVANT (boite + 0,6 mm)')
    b=render(d,lambda c:o.get((c,0),(0.6,0.6)),lines,title='APRES (profil)')
    im=Image.new('L',(a.width,a.height+b.height),255); im.paste(a,(0,0)); im.paste(b,(0,a.height)); im.save('espacement.png')
