"""Small stainless pipe fittings, in pixels. Local +Y is the pump outlet."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/models'
atlas = 'create_kombinat:block/transport/stainless_steel_pipes'
textures = {'particle':atlas, 'steel':atlas, 'dark':atlas, 'rim':atlas, 'body':atlas,
            'mark':'create_kombinat:block/chemical/paint_blue', 'brass':'minecraft:block/gold_block'}

def cube(a,b,t):
    # Rectangles in source pixels on the regular 32x32 stainless pipe atlas.
    # The highlight runs down V. Rotate the two vertical walls to follow Z.
    faces = {}
    for side in ('north','south','west','east','up','down'):
        end = side in ('north','south')
        rect = {'steel':(0,0,8,16), 'rim':(18,22,21,32),
                'body':(8,0,16,16), 'dark':(23,23,31,24)}.get(t)
        if end and t in ('steel','rim','body'):
            rect = (22,22,32,32)
        face = dict(texture='#'+t,uv=[v/2 for v in rect] if rect else [2,2,5,5])
        if side in ('west','east') and rect:
            face['rotation'] = 90 if side=='west' else 270
        faces[side]=face
    return {'from':a,'to':b,'faces':faces}

def flange(z):
    return cube([4.5,4.5,z],[11.5,11.5,z+1],'rim')

def save(name,parts,item=False):
    path=root/(name+'.json')
    path.parent.mkdir(exist_ok=True,parents=True)
    model=dict(parent='minecraft:block/block',textures=textures,elements=parts)
    if item:
        model['display']={'gui':dict(rotation=[28,45,0],scale=[.92]*3)}
    path.write_text(json.dumps(model,indent=2)+'\n')

save('block/narrow/flange',[flange(7)])
def fitting(a,b,band=False):
    part=cube(a,b,'steel')
    for side,face in part['faces'].items():
        if side in ('north','south'):
            face["uv"]=[4,2,8,6]
        elif band:
            face['uv']=[4,0,8,2]
        else:
            face['uv']=[4,2,8,6]
    return part

save('block/narrow/core',[fitting([5]*3,[11]*3)])
save('block/narrow/collar',[fitting([5,5,8],[11,11,12],True)])
save('block/narrow/arm',[cube([5,5,8],[11,11,12],'steel')])
save('block/narrow/link',[cube([7,7,8],[9,9,12],'dark')])
save('item/narrow_pipe',[cube([5,5,5],[11,11,11],'steel'),flange(4),flange(11)],True)
save('block/narrow_pipe',[])

# The stainless pump side sprite includes the direction triangle.
textures.update(pump='create_kombinat:block/material_pump/stainless_steel_pump',wood='minecraft:block/dark_oak_log')
def pump_end(y):
    end=cube([4.5,y,4.5],[11.5,y+3,11.5],'rim')
    for side in ('north','south','east','west'):
        end['faces'][side]=dict(texture='#pump',uv=[8,0,6.5,6],rotation=270)
    for side in ('up','down'):
        end['faces'][side]=dict(texture='#steel',uv=[11,11,16,16])
    return end

pump=[pump_end(0),pump_end(13)]
save('block/narrow/pump',pump)
# Octagonal sleeve between the two solid end plates. Even at a corner
# the radius stays below 3.5 px, and across flats it exceeds the 6 px pipe.
r=3.225
h=r*(2**0.5-1)
drum=[]
for angle in (0,45):
    for dx,dz,sides in [(r,h,('west','east')),(h,r,('north','south'))]:
        part=cube([8-dx,3,8-dz],[8+dx,13,8+dz],'wood')
        part['faces']={side:dict(texture='#wood',uv=[6.5,3,9.5,13]) for side in sides}
        if angle:
            part['rotation']=dict(origin=[8,8,8],axis='y',angle=angle)
        drum.append(part)
save('block/narrow/pump_drum',drum)
save('item/narrow_pump',pump+drum,True)
