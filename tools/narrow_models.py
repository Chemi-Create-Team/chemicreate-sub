"""Small stainless pipe fittings, in pixels. Local +Z is the pump outlet."""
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
pump=[cube([5,5,5],[11,11,11],'body'),cube([4.95,4.95,5.5],[11.05,11.05,6],'dark'),
      cube([5.35,5.35,10.5],[10.65,10.65,11.5],'brass')]
for k in range(4):
    for x,z in [(0,0),(-1,1),(1,1),(0,2),(0,-1)]:
        a=[7.5+x,11.01,7+z];b=[8.5+x,11.07,8+z]
        for _ in range(k):
            a,b=[16-b[1],a[0],a[2]],[16-a[1],b[0],b[2]]
        pump.append(cube(a,b,'mark'))
save('block/narrow/pump',pump)
tube=[cube([5,5,1],[11,11,5],'steel'),cube([5,5,11],[11,11,15],'steel'),flange(0),flange(15)]
save('item/narrow_pipe',[cube([5,5,5],[11,11,11],'steel'),flange(4),flange(11)],True)
save('item/narrow_pump',tube+pump,True)
save('block/narrow_pipe',[])
