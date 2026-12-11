"""Sealed/open cooling tower exterior in Create's andesite-casing language.

Housing panels and the top band: andesite-alloy frame + vertical wood grain (like andesite_casing,
48x48 connected sheet for the 3x3 SECTION face). Louvers: lit alloy slats over frame-grey recesses.
Fan: Create fan-blade greys with a brass hub. Fill/fins behind the louvers: alloy shadow tones.
  python3 tools/create_style_cooler.py [out_dir]   (default: writes into the texture folder)
Remapped textures are read from the original art: run on the originals only.
"""
import sys,os,pathlib;sys.path.insert(0,'/workspace/.pydeps')
from PIL import Image
H=lambda v:((v>>16)&255,(v>>8)&255,v&255)
# Palettes sampled from Create: andesite_casing (alloy + wood), brass_casing, fan_blades
AND=[H(v) for v in (0x353b39,0x404543,0x494c4a,0x505351,0x585b58,0x60635f,0x686c68,0x707570,0x828784,0x8f9691,0x9aa49d,0xa8b3ab)]
WOOD=[H(v) for v in (0x553a1f,0x5a4424,0x614b2e,0x70522e,0x7a5a34,0x82613a,0x886539)]
BRASS=[H(v) for v in (0x5a3e1e,0x724731,0x9e6947,0xcea05a,0xe4b763,0xf7cb6c,0xffeb8c)]
GREY=[H(v) for v in (0x5e5e5e,0x828282,0x8c8c8c,0xb0b0b0,0xc2c2c2,0xd0d0d0,0xe2e2e2,0xf0f0f0)]
def rnd(*a):
    h=0
    for v in a: h=(h*1000003+v*7919+12345)&0xffffffff
    h^=h>>13;h=(h*0x5bd1e995)&0xffffffff;h^=h>>15
    return h%1000/1000
def wood(x,y,seed=0):
    # vertical grain: 4px planks, dark seam column, 2-4px vertical runs shifting the tone by one step;
    # each plank is cut by a butt joint every 16-32px at a staggered height, so a tall connected face
    # does not turn into endless stripes
    if x%4==0: return WOOD[1] if rnd(x,y//3,seed)<0.7 else WOOD[2]
    p=x//4; length=(16,24,32)[int(rnd(p,seed,7)*3)]; off=int(rnd(p,seed,8)*32)
    seg=(y+off)//length
    if (y+off)%length==0: return WOOD[1]
    base=[3,4,5][int(rnd(p,seg,seed)*3)]+(1 if x%4==2 else 0)
    run=(y+int(rnd(x,seed,1)*4))//3
    d=rnd(x,run,seed,2); base+=(-1 if d<0.25 else 1 if d>0.8 else 0)
    return WOOD[max(1,min(6,base))]
def casing(size,seed=0):
    """Andesite casing face of size x size (16 single, 48 = 3x3 connected face)."""
    im=Image.new('RGBA',(size,size));e=size-1
    for y in range(size):
        for x in range(size):
            if y==e or x==e: c=AND[3] if (x+y)%5 else AND[1]                     # outer shade (bottom/right)
            elif y==0 or x==0: c=AND[5] if (x*3+y)%4 else AND[6]                  # outer top/left: mid alloy
            elif y==1 or x==1: c=AND[11] if rnd(x,y,seed)<0.45 else AND[10] if rnd(x,y,seed,1)<0.6 else AND[8]   # lit ring
            elif y==e-1 or x==e-1: c=AND[8] if rnd(x,y,seed)<0.6 else AND[7]       # inner shade ring
            else: c=wood(x,y,seed)
            im.putpixel((x,y),(*c,255))
    return im
def louver():
    # slats are thin rotated boxes that sample a 1-2px slice of this sheet: keep every row a lit
    # alloy tone (the recess shade comes from the gaps between slats, not from the texture)
    im=Image.new('RGBA',(16,16))
    for y in range(16):
        for x in range(16):
            c=AND[11] if y%2==0 else AND[10]
            if rnd(x//3,y,4)<0.15: c=AND[9]
            im.putpixel((x,y),(*c,255))
    return im
def band():
    """Top shroud band: frame only above and below, so neighbouring blocks join into one band."""
    im=casing(16,3)
    for y in range(2,14):
        for x in (0,1,14,15): im.putpixel((x,y),(*wood(x,y,3),255))
    return im
def alloy(base,size=16,lit_top=False,seed=0):
    im=Image.new('RGBA',(size,size))
    for y in range(size):
        for x in range(size):
            run=(y+int(rnd(x,seed)*4))//3; d=rnd(x,run,seed)
            i=base+(1 if d>0.82 else -1 if d<0.14 else 0)
            if lit_top and y==0: i=base+2
            if lit_top and y==size-1: i=base-3
            im.putpixel((x,y),(*AND[max(0,min(11,i))],255))
    return im
def remap(src,ramp,lo=0,hi=None):
    """Luminance-rank recolour onto a palette slice (keeps the art's shapes)."""
    im=Image.open(src).convert('RGBA');px=im.load();W,Hh=im.size;ramp=ramp[lo:hi]
    ls=sorted({round(0.3*r+0.59*g+0.11*b) for y in range(Hh) for x in range(W) for (r,g,b,a) in [px[x,y]] if a})
    if not ls: return im
    a0,a1=ls[0],max(ls[-1],ls[0]+1)
    for y in range(Hh):
        for x in range(W):
            r,g,b,a=px[x,y]
            if a: px[x,y]=(*ramp[min(len(ramp)-1,int((0.3*r+0.59*g+0.11*b-a0)/(a1-a0+1e-9)*len(ramp)))],a)
    return im
if __name__=='__main__':
    T=pathlib.Path(__file__).resolve().parent.parent/'src/main/resources/assets/create_refinery_n_reactors/textures/block'
    out=pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else T
    jobs={
        'fin_fan/wet_end_sheet':lambda:casing(16,1),
        'fin_fan/wet_end_sheet_connected':lambda:casing(48,2),
        'chemical/fan_shroud_wall':band,
        'chemical/fan_deck_side':lambda:casing(16,4),
        'chemical/fan_deck_corner':lambda:casing(16,5),
        'fin_fan/wet_louver':louver,
        'fin_fan/wet_zinc':lambda:alloy(9,seed=6),
        'fin_fan/wet_case_steel':lambda:alloy(7,lit_top=True,seed=7),
        'chemical/fan_blade':lambda:remap(T/'chemical/fan_blade.png',GREY),
        'chemical/fan_hub':lambda:remap(T/'chemical/fan_hub.png',BRASS),
        'fin_fan/exhaust_cowl':lambda:remap(T/'fin_fan/exhaust_cowl.png',AND,3),
        'fin_fan/wet_honeycomb':lambda:remap(T/'fin_fan/wet_honeycomb.png',AND,0,6),
        'fin_fan/drift_sheets':lambda:remap(T/'fin_fan/drift_sheets.png',AND,0,6),
        'chemical/fan_shroud_inner':lambda:remap(T/'chemical/fan_shroud_inner.png',AND,0,5),
    }
    for n,f in jobs.items():
        p=out/(n+'.png');p.parent.mkdir(parents=True,exist_ok=True);f().save(p)
