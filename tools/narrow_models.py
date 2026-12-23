"""Small stainless pipe fittings, in pixels. Local +Z is the pump outlet."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/models'
textures = {k:'create_kombinat:block/chemical/'+v for k,v in
            [('particle','stainless'),('steel','stainless'),('dark','cast_iron'),('seal','rubber'),('mark','paint_blue')]}
textures['brass']='minecraft:block/gold_block'

def cube(a,b,t):
    x,y,z=[q-p for p,q in zip(a,b)]
    return dict(from_=a,to=b,faces={d:dict(texture='#'+t,uv=[2,2,2+w,2+h])
          for d,(w,h) in zip(('north','south','west','east','up','down'),
                             [(x,y)]*2+[(z,y)]*2+[(x,z)]*2)})

def save(name,parts,item=False):
    path=root/(name+'.json')
    path.parent.mkdir(exist_ok=True,parents=True)
    for part in parts:
        if 'from_' in part: part['from']=part.pop('from_')
    model=dict(parent='minecraft:block/block',textures=textures,elements=parts)
    if item:
        model['display']={'gui':dict(rotation=[28,45,0],scale=[.92]*3)}
    path.write_text(json.dumps(model,indent=2)+'\n')

save('block/narrow/core',[cube([6]*3,[10]*3,'steel')])
save('block/narrow/arm',[cube([6,6,8],[10,10,12],'steel')])
save('block/narrow/link',[cube([7,7,8],[9,9,12],'dark')])
pump=[cube([5,5,5],[11,11,11],'dark'),cube([4.95,4.95,6],[11.05,11.05,9],'steel'),
      cube([5.35,5.35,10.5],[10.65,10.65,11.5],'brass')]
for k in range(4):
    for x,z in [(0,0),(-1,1),(1,1),(0,2),(0,-1)]:
        a=[7.5+x,11.06,7+z];b=[8.5+x,11.13,8+z]
        for _ in range(k):
            a,b=[16-b[1],a[0],a[2]],[16-a[1],b[0],b[2]]
        pump.append(cube(a,b,'mark'))
save('block/narrow/pump',pump)
tube=[cube([6,6,0],[10,10,8],'steel'),cube([6,6,8],[10,10,16],'steel')]
for z in [1,14]:
    tube.append(cube([5.5,5.5,z],[10.5,10.5,z+1],'dark'))
save('item/narrow_pipe',tube,True)
save('item/narrow_pump',tube+pump+[cube([0,6,6],[5,10,10],'dark'),cube([11,6,6],[16,10,10],'dark')],True)
save('block/narrow_pipe',[])
