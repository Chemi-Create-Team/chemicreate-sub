#!/usr/bin/env python3
"""The fluid heat exchanger's texture, models and block states. Run from anywhere; needs Pillow."""
import json, sys
from PIL import Image
from generate_stainless_pipe_assets import SILVER
from pathlib import Path
A=str(Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat') + '/'
src=Image.open(A+'textures/block/transport/stainless_steel_pipes.png').convert('RGBA')
t=Image.new('RGBA',(32,32),(0,0,0,0))
# body side 14 across x 16 along at (0,0): stretch the 8 px pipe side strip across
for x in range(14):
    sx=round(x*7/13)
    for y in range(16): t.putpixel((x,y),src.getpixel((sx,y)))
# flange band 16 x 2 at (0,16) and dark bolt dots
lite,mid,dark=((*SILVER[c].to_bytes(3, 'big'), 255) for c in (0xE3826C, 0xB26247, 0xA75A40))
hole=(28,28,30,255)
for x in range(16):
    t.putpixel((x,16),lite if x%5 else dark); t.putpixel((x,17),mid if x%5 else dark)
# end face 16x16 at (16,0): rim, wall, dark bore 10x10
for x in range(16):
    for y in range(16):
        e=min(x,y,15-x,15-y)
        c=dark if e==0 else lite if e==1 else mid if e==2 else (hole if (x-3)%3 and (y-3)%3 else mid)
        if e==1 and x in(1,14) and y in(1,14): c=dark   # bolt heads in the corners
        t.putpixel((16+x,y),c)
t.save(A+'textures/block/fluid_heat_exchanger.png')
if '--textures-only' in sys.argv: sys.exit(0)
T='create_kombinat:block/fluid_heat_exchanger'
side={'texture':'#t','uv':[0,0.5,7,7.5]}          # 14 across x 14 along
def sides(u):
    return {'up':dict(u),'down':dict(u),'east':dict(u,rotation=90),'west':dict(u,rotation=90)}
end={'texture':'#t','uv':[8,0,16,8]}
band={'texture':'#t','uv':[0,8,8,8.5]}
def flange(z0,z1,cull):
    f={'east':dict(band,rotation=90),'west':dict(band,rotation=90),'up':dict(band),'down':dict(band),
       'north':dict(end),'south':dict(end)}
    f[cull]['cullface']=cull
    for k in('east','west','up','down'): f[k]['cullface']=k
    return {'from':[0,0,z0],'to':[16,16,z1],'faces':f}
m={'parent':'minecraft:block/block','textures':{'t':T,'particle':T},'elements':[
    flange(0,1,'north'),
    {'from':[1,1,1],'to':[15,15,15],'faces':sides(side)},
    flange(15,16,'south')]}
json.dump(m,open(A+'models/block/fluid_heat_exchanger.json','w'),indent=2)
json.dump({'parent':'create_kombinat:block/fluid_heat_exchanger'},open(A+'models/item/fluid_heat_exchanger.json','w'),indent=2)
for name in ('fluid_heat_exchanger','heat_exchanger_controller'):
    v={}
    for f,y in (('north',0),('south',0),('east',90),('west',90)):
        v[f]={'model':'create_kombinat:block/fluid_heat_exchanger'} | ({'y':y} if y else {})
    json.dump({'variants':v},open(A+'blockstates/'+name+'.json','w'),indent=2)
