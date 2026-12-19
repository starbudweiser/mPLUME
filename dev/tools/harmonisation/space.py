import json, sys, statistics as st
sys.path.insert(0,'.'); import harmo
HW=0.3; LSB=0.6
def band(c, X=6.0, C=9.0):
    k=harmo.klass(c)
    if k in ('x','asc','t'): return (0.0, X)
    if k in ('cap','dig'): return (0.0, C)
    return None
def profile(strokes, b, n=30):
    pts=[(p[0],-p[1]) for s in strokes for p in s]
    xmin=min(x for x,_ in pts)-HW; xmax=max(x for x,_ in pts)+HW
    h=b[1]-b[0]; dmax=0.35*h; L=[];R=[]
    for i in range(n):
        y=b[0]+h*(0.05+0.9*i/(n-1))
        xs=[x for x,yy in pts if abs(yy-y)<=HW+0.15]
        if xs: L.append(min(min(xs)-HW-xmin,dmax)); R.append(min(xmax-(max(xs)+HW),dmax))
        else: L.append(dmax); R.append(dmax)
    return xmin,xmax,sum(L)/n,sum(R)/n
def spacing(d):
    """Rend {char: [(lsb, rsb) par tracé]} en mm."""
    info={}; groups={}
    for g in d['glyphs']:
        b=band(g['char'])
        for i,t in enumerate(g['traces']):
            if b is None: info[(g['char'],i)]=(LSB,LSB); continue
            xmin,xmax,mL,mR=profile(t['strokes'],b)
            k='low' if b[1]<7 else ('dig' if g['char'].isdigit() else 'cap')
            info[(g['char'],i)]=(k,mL,mR); groups.setdefault(k,[]).append((mL+mR)/2)
    W={'low':0.11*6.0,'cap':0.12*9.0,'dig':0.12*9.0}
    out={}
    for key,v in info.items():
        if len(v)==2: out[key]=v; continue
        k,mL,mR=v; lo=-1.0 if k=='low' else 0.1
        out[key]=(max(lo,W[k]-mL), max(lo,W[k]-mR))
    return out, W
if __name__=='__main__':
    d=json.load(open(sys.argv[1])); o,W=spacing(d); print({k:round(v,2) for k,v in W.items()})
    for c in 'aeimnortuvlbAHO0147':
        print(c, ' '.join('%.2f/%.2f'%o[(c,i)] for i in range(1)), end=' · ')
