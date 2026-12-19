import json, sys, statistics as st, unicodedata as ud, copy
XCLASS=set("acemnorsuvwxzæœ"); ASC=set("bdfhklß"); DESC=set("gjpqy"); TCL=set("t"); IJ=set("ij")
BRACK=set("()[]{}"); EXCL=set("!?")
# Rapports visés (hauteur de la famille / hauteur d'x), bornés : le style de la personne est gardé dans ces bornes.
RANGES={'asc':(1.45,1.8),'t':(1.2,1.5),'cap':(1.5,1.5)}
DIG=(0.8,1.0)        # chiffres / capitales
def base(c): return ud.normalize('NFD',c)[0]
def klass(c):
    b=base(c)
    if b.isdigit(): return 'dig'
    if b.isupper() or c in 'ÆŒ': return 'cap'
    if b in XCLASS or b in IJ: return 'x'
    if b in ASC: return 'asc'
    if b in DESC: return 'x'      # corps des lettres à jambage descendant
    if b in TCL: return 't'
    if c in BRACK: return 'brack'
    if c in EXCL: return 'excl'
    return None
def top(strokes, skip=None):
    """Point le plus haut (mm au-dessus de la ligne de base), sans les traits « signes » (accent, point) : ceux dont le point le plus bas est au-dessus de skip."""
    best=None
    for s in strokes:
        lo=-max(p[1] for p in s); hi=-min(p[1] for p in s)
        if skip is not None and lo>skip: continue
        best=hi if best is None else max(best,hi)
    return best
def harmonize(d, strength=1.0):
    d=copy.deepcopy(d)
    # 1er passage : médianes des familles sur les lettres sans accent (ni i, j).
    pre={}
    for g in d['glyphs']:
        c=g['char']; k=klass(c)
        if not k or base(c)!=c or c in IJ: continue
        for t in g['traces']: pre.setdefault(k,[]).append(top(t['strokes']))
    M={k:st.median(v) for k,v in pre.items()}
    # 2e passage : mesure sans les signes, médiane finale.
    meas={}
    for g in d['glyphs']:
        k=klass(g['char'])
        if not k: continue
        skip=0.6*M.get(k,M['x'])
        for i,t in enumerate(g['traces']):
            m=top(t['strokes'],skip); meas[(id(g),i)]=m
    fam={}
    for g in d['glyphs']:
        k=klass(g['char'])
        if k:
            for i in range(len(g['traces'])): fam.setdefault(k,[]).append(meas[(id(g),i)])
    M={k:st.median(v) for k,v in fam.items()}
    X=M['x']; C=M['cap']
    # Hauteur visée de chaque famille, dans l'espace de la personne, ancrée sur les capitales.
    Xt=C/RANGES['cap'][0]
    T={'x':Xt,'cap':C}
    for k in ('asc','t'):
        if k in M: lo,hi=RANGES[k]; T[k]=Xt*min(hi,max(lo,M[k]/X))
    if 'dig' in M: T['dig']=C*min(DIG[1],max(DIG[0],M['dig']/C))
    for k in ('brack','excl'):
        if k in M: T[k]=M[k]
    G=9.0/C          # puis tout à l'échelle du gabarit : capitales 9 mm, hauteur d'x 6 mm
    facs=[]
    for g in d['glyphs']:
        k=klass(g['char'])
        for i,t in enumerate(g['traces']):
            f=1.0
            if k:
                m=meas[(id(g),i)]
                f=min(3.0,max(1/3,T[k]/m)) if m and m>0.2 else 1.0
                if k=='x':
                    # Jambage descendant : pas plus profond que 1,8 hauteur d'x.
                    depth=max(p[1] for s in t['strokes'] for p in s)
                    if depth>0.3: f=min(f,1.8*Xt/depth)
                f=f**strength
            facs.append((g['char'],f))
            skip=0.6*M.get(k,M['x']) if k else None
            body=top(t['strokes'],skip) if k else None
            for s in t['strokes']:
                lo=-max(p[1] for p in s)
                if k and body is not None and lo>skip and f!=1.0:
                    # Signe (accent, point) : même agrandissement que la lettre, écart d'origine au-dessus d'elle.
                    # Taille : facteur moyen de la famille, pour des accents égaux d'une lettre à l'autre.
                    fm=(T[k]/M[k])**strength
                    cx=sum(p[0] for p in s)/len(s); gap=lo-body
                    for p in s:
                        p[0]=((p[0]-cx)*fm+cx*f)*G; p[1]=((p[1]+lo)*fm-(body*f+gap))*G
                else:
                    for p in s: p[0]*=f*G; p[1]*=f*G
    return d, dict(M=M,T=T,G=G,facs=facs)
if __name__=='__main__':
    d=json.load(open(sys.argv[1])); h,info=harmonize(d)
    json.dump(h,open(sys.argv[2],'w'))
    print({k:round(v,2) for k,v in info['M'].items()}); print({k:round(v,2) for k,v in info['T'].items()}, 'G',round(info['G'],2))
