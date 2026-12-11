"""Restyle the mod's grey steel/stainless textures to Create's look.

Warm-silver ramp (no blue, no olive), top-left-only highlights, flanges in the body tone,
rivets one step under the body, 1px sand noise removed. Coloured accents are left alone.
Tank sheets (textures/block/tank/) go through the stepped remap with flange/rivet clean-up;
everything else keeps its own values and is only recoloured (tint). Run once on the original art: the remap is not idempotent.
  python3 tools/create_style_metal.py            # files listed in tools/data/create_style_metal.txt
"""
import sys,os;sys.path.insert(0,'/workspace/.pydeps')
from PIL import Image
# Ramp sampled from Create zinc_block / andesite_casing frame: green-grey, no blue. Slightly less saturated than zinc so it doesn't read as zinc.
RAMP=[(0x3d,0x3c,0x39),(0x55,0x54,0x50),(0x6c,0x6b,0x67),(0x83,0x82,0x7d),(0x9c,0x9b,0x96),(0xb6,0xb5,0xaf),(0xd0,0xcf,0xc8)]   # warm silver: G at R, B slightly lower
K,O,S,D,M,L,H=range(7)
def h(x,y,s=0): return ((x*73856093)^(y*19349663)^(s*83492791))%1000/1000
def strokes(x,y,base,vertical=True,seed=0,lo=D,hi=L):
    # 2-3px connected streaks instead of 1px sand noise (Create's brush touch)
    a,b=(x,y) if vertical else (y,x)
    seg=(b+int(h(a,0,seed)*4))//4                                  # streak segment along the stroke direction
    r=h(a,seg,seed)
    if r<0.11: return hi
    if r>0.92: return lo
    return base
def frame(x,y,inner):
    # dark outer rim; highlight only on the inner top/left edge, shade on bottom/right
    if x in(0,15) or y in(0,15): return O
    if y==1 and x<15 or x==1 and y<15: return L if not(x==1 and y==14) and not(y==1 and x==14) else D
    if y==14 or x==14: return S
    return inner(x,y)
def block(x,y):
    return frame(x,y,lambda x,y: strokes(x,y,M,True,1))
def casing(x,y):
    def i(x,y):
        if x in(2,13) or y in(2,13):          # metal frame ring, lit from top-left
            return M if (x==2 or y==2) and x<13 and y<13 else D
        if x==3 or y==3: return K             # recess shadow under the frame
        if x==12 or y==12: return O
        b=(y-4)%4                             # recessed panel as horizontal plates (like Create's planks)
        if b==3: return O
        return strokes(x,y,S,False,2,O,D)
    return frame(x,y,i)
def tank(x,y):
    if x in(0,15): return O
    if y==15: return S
    if y==0: return D
    if y==7: return S                         # plate seam: mid-dark, not black/white
    if y==8: return L if 2<x<13 else M
    if x==1: return L
    if x==14: return D
    if (x in(3,12)) and y in(3,11): return D  # rivet one step darker
    if (x in(3,12)) and y in(2,10): return L  # with a soft light pixel above
    return strokes(x,y,M,True,3)
def remap(src,dst):
    im=Image.open(src).convert('RGBA');px=im.load();W,Hh=im.size
    def lum(x,y):
        r,g,b,a=px[x%W,y%Hh];return 0.3*r+0.59*g+0.11*b
    L0=[[lum(x,y) for x in range(W)] for y in range(Hh)]
    def sm(x,y):  # median removes 1px sand noise, keeps lines/edges
        n=sorted(L0[(y+dy)%Hh][(x+dx)%W] for dx in(-1,0,1) for dy in(-1,0,1));return 0.55*L0[y][x]+0.45*n[4]
    ls=sorted(v for y in range(Hh) for x in range(W) if px[x,y][3] and (v:=L0[y][x])>60) or [128]
    mid=ls[len(ls)//2]
    def neutral(c): return (max(c[:3])-min(c[:3]))/max(1,max(c[:3]))<0.14
    lv=[[max(1,min(6,round(4+(sm(x,y)-mid)/24))) if px[x,y][3] and neutral(px[x,y]) else None for x in range(W)] for y in range(Hh)]
    g=lambda x,y: lv[y][x] if 0<=x<W and 0<=y<Hh else None
    res=[r[:] for r in lv]
    for y in range(Hh):
        for x in range(W):
            v=lv[y][x]
            if v is None: continue
            # flanges: wide bright bands drop to the body tone, keeping only their top 1px edge line
            if v>=L:
                t0=x//16*16; wide=lambda yy: 0<=yy<Hh and sum(1 for a in range(t0,min(W,t0+16)) if (lv[yy][a] or 0)>=L)>=10
                up=g(x,y-1)
                if wide(y):
                    # flange: body tone, keeping a single soft (L, not H) edge line at its top
                    res[y][x]=M if (y%16 and wide(y-1)) else L
                    continue
                # rivet highlight under a dark dot: drop it
                if up is not None and up<=S and (g(x-1,y-1) or M)>=D and (g(x+1,y-1) or M)>=D and (g(x-1,y) or 0)<L and (g(x+1,y) or 0)<L: res[y][x]=M
            # rivet: isolated dark dot -> only one step under the body
            elif v<=S and all((g(x+dx,y+dy) or M)>=D for dx,dy in((1,0),(-1,0),(0,1),(0,-1))): res[y][x]=D
    out=im.copy();po=out.load()
    for y in range(Hh):
        for x in range(W):
            if res[y][x] is not None: po[x,y]=(*RAMP[res[y][x]],px[x,y][3])
    os.makedirs(os.path.dirname(dst),exist_ok=True);out.save(dst)
def img(f):
    im=Image.new('RGBA',(16,16))
    for y in range(16):
        for x in range(16): im.putpixel((x,y),(*RAMP[f(x,y)],255))
    return im

def tint(src,dst):
    """Non-tank textures: keep each texture's own value structure, pull bright steel down toward Create's
    value range and recolour neutral pixels along the warm-silver ramp (continuous, no flattening)."""
    im=Image.open(src).convert('RGBA');px=im.load();W,Hh=im.size
    def neutral(c): return (max(c[:3])-min(c[:3]))/max(1,max(c[:3]))<0.14
    ls=[0.3*r+0.59*g+0.11*b for y in range(Hh) for x in range(W) for (r,g,b,a) in [px[x,y]] if a and neutral(px[x,y])]
    if not ls: return
    mean=sum(ls)/len(ls); target=mean*0.78+18          # 170 -> 151, 120 -> 112, 80 -> 80
    stops=[(0x3d+0x55)/2]+[0.3*r+0.59*g+0.11*b for r,g,b in RAMP[1:]]
    for y in range(Hh):
        for x in range(W):
            c=px[x,y]
            if not c[3] or not neutral(c): continue
            l=(0.3*c[0]+0.59*c[1]+0.11*c[2]-mean)*0.9+target
            # interpolate the ramp colour at luminance l
            if l<=stops[0]: col=RAMP[0]
            elif l>=stops[-1]: col=tuple(min(255,int(v*l/stops[-1])) for v in RAMP[-1])
            else:
                i=max(k for k in range(len(stops)-1) if stops[k]<=l); t=(l-stops[i])/(stops[i+1]-stops[i])
                col=tuple(int(RAMP[i][j]+(RAMP[i+1][j]-RAMP[i][j])*t) for j in range(3))
            px[x,y]=(*col,c[3])
    im.save(dst)
if __name__=='__main__':
    import pathlib
    root=pathlib.Path(__file__).resolve().parent.parent
    drawn={'stainless_steel_block.png':block,'tank_casing.png':casing}
    for line in (root/'tools/data/create_style_metal.txt').read_text().split():
        p=root/line
        f=drawn.get(line.split('textures/block/')[1]) if '/src/main/resources/assets/create_refinery_n_reactors/textures/block/' in '/'+line and line.startswith('src/') else None
        if f: img(f).save(p)
        elif '/textures/block/tank/' in '/'+line: remap(str(p),str(p))
        else: tint(str(p),str(p))
