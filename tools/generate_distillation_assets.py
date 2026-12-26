"""Square stacked fractionator cells; existing machine artwork is left intact."""
from pathlib import Path
from PIL import Image
import json,math
from tower_decks import composite, deck, flat_lid
from minecraft_style import grain
from generate_column_textures import PLATES, plates
R=Path(__file__).resolve().parents[1];A=R/'src/main/resources/assets/create_kombinat';D=R/'src/main/resources/data/create_kombinat';NS='create_kombinat:'
SHAPES={}
SECTIONS=('single','base','service','body','top')

def write(p,data):p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
def textures():
    for name,base in {'steel':(101,111,117),'frame':(65,75,82),'port':(121,132,138)}.items():
        im=Image.new('RGBA',(16,16));p=im.load()
        for y in range(16):
            for x in range(16):
                v=grain('distillation_'+name,x,y,1.4)
                if name in ('steel','frame'):
                    v+=(19,8,-3,-9,2,8,4,-4)[x%8]
                if name=='frame' and x in (0,15):v+=24 if x==0 else -22
                color=tuple(max(0,min(255,c+v)) for c in base)
                if name=='port':
                    radius=math.hypot(x-7.5,y-7.5);color=(42,47,50) if radius<4 else (172,181,185) if radius<5 else color
                p[x,y]=(*color,255)
        dest=A/'textures/block/fractionating_column'/f'{name}.png';dest.parent.mkdir(parents=True,exist_ok=True);im.save(dest)
    for name,base in {'deck':(69,79,86)}.items():
        im=Image.new('RGBA',(16,16));p=im.load()
        for y in range(16):
            for x in range(16):
                v=grain('column_'+name,x,y,1.3)
                if name=='deck':v+=-23 if x%4 in (1,2) and y%4 in (1,2) else 8
                p[x,y]=tuple(max(0,min(255,c+v)) for c in base)+(255,)
        im.save(A/'textures/block/fractionating_column'/f'{name}.png')
    plates()
    for i,color in enumerate(((91,80,66),(155,127,81),(176,161,114)),1):
        im=Image.new('RGBA',(16,16),(*color,255));p=im.load()
        for y in range(16):
            for x in range(16):
                if x in (0,15) or y in (0,15):p[x,y]=(70,78,81,255)
                if y in (5,9) and 3<=x<3+i*2:p[x,y]=(49,55,58,255)
        im.save(A/'textures/block/fractionating_column'/f'cut_{i}.png')

def element(b,t):
    x,y,z,X,Y,Z=b
    uv={'north':[16-X,16-Y,16-x,16-y],'south':[x,16-Y,X,16-y],'west':[z,16-Y,Z,16-y],'east':[16-Z,16-Y,16-z,16-y],'up':[x,z,X,Z],'down':[x,16-Z,X,16-z]}
    return {'from':b[:3],'to':b[3:],'faces':{f:{'uv':[min(16,max(0,v)) for v in u],'texture':'#'+t} for f,u in uv.items()}}
# Each part grows a hair more than the one before it, so coplanar faces of overlapping parts never fight over the same depth.
def grow(b,e):return [b[0]-e,b[1]-e,b[2]-e,b[3]+e,b[4]+e,b[5]+e]
def model(name,parts):
    write(A/'models/block/fractionating_column'/f'{name}.json',{'parent':'minecraft:block/block','textures':{**{t:NS+'block/fractionating_column/'+t for b,t in parts},'particle':NS+'block/fractionating_column/steel'},'elements':[element(grow(b,.001*i),t) for i,(b,t) in enumerate(parts)]})

def port(side,label=None):
    # The octagonal shell stands 12 px outside the block face, so the nozzle reaches out to it.
    boxes=[([5,4,26,11,12,29],'steel'),([4,5,26,12,11,29],'steel'),([6,6,26,10,10,29],'port')]
    if label:boxes.append(([5,12,26,11,15,29],label))
    turn={'south':0,'west':1,'north':2,'east':3}[side]
    for _ in range(turn):boxes=[([16-b[5],b[1],b[0],16-b[2],b[4],b[3]],t) for b,t in boxes]
    return boxes

# A column is one block wide, drawn as a regular octagon 40 px across (radius 20 about the block centre), overhanging 12 px on each side.
OCT_R=20;C=8
def span(a,b):  # keep UVs inside the sprite; values past 0..16 sample neighbouring atlas sprites
    if b-a>=16:return [0,16]
    shift=math.floor(a/16)*16;a,b=a-shift,b-shift
    return [a,b] if b<=16 else [16-(b-a),16]
def face_uv(side,lo,hi):
    if side in ('up','down'):u,v=span(lo[0],hi[0]),span(lo[2],hi[2])
    elif side in ('north','south'):u,v=span(lo[0],hi[0]),span(16-hi[1],16-lo[1])
    else:u,v=span(lo[2],hi[2]),span(16-hi[1],16-lo[1])
    return [round(u[0],4),round(v[0],4),round(u[1],4),round(v[1],4)]
def octa(R,y0,y1,caps=False):
    """Four overlapping boxes (0, 90, +-45 degrees) whose short ends are the eight walls of an octagonal prism: (from, to, faces, angle)."""
    t=R*math.tan(math.pi/8);pieces=[]
    for angle in (0,90,45,-45):
        cap=('up','down') if caps and angle==0 else ()
        if angle==90:pieces.append(([C-t,y0,C-R],[C+t,y1,C+R],('north','south')+cap,0))
        else:pieces.append(([C-R,y0,C-t],[C+R,y1,C+t],('east','west')+cap,angle))
    return pieces
def box(lo,hi):return [(lo,hi,('north','south','east','west','up','down'),0)]
def octagon_column(section):
    top=section in ('single','top');parts=[]
    parts+=[(p,'plate') for p in octa(OCT_R,0,15 if top else 16)]
    if section=='service':  # manway on the south flat
        z=C+OCT_R
        parts+=[(p,'frame') for p in box([3,4,z],[13,13,z+1])]+[(p,'steel') for p in box([4,5,z+1],[12,12,z+2])]
        parts+=[(p,'edge') for p in box([6,8,z+2],[10,9,z+3])]
    return parts
def octagon_model(section):
    elements=[];textures=set()
    panels=iter(PLATES)
    for (lo,hi,faces,angle),tex in octagon_column(section):
        material=next(panels) if tex=='plate' else tex
        el={'from':[round(v,4) for v in lo],'to':[round(v,4) for v in hi],'faces':{f:{'uv':[0,0,16,16] if tex=='plate' else face_uv(f,lo,hi),'texture':'#'+material} for f in faces}}
        if angle:el['rotation']={'origin':[C,8,C],'axis':'y','angle':angle,'rescale':False}
        elements.append(el);textures.add(material)
    if section in ('single','base'):
        elements.append(deck(OCT_R,OCT_R*math.tan(math.pi/8),0,'down','frame'))
        textures.add('frame')
    if section in ('single','top'):
        elements += flat_lid(OCT_R,15)
    x=C-OCT_R-1.1
    elements.append({'from':[x,0,2], 'to':[x,16,14], 'faces':{
        face:{'uv':uv,'texture':'#ladder'}
        for face,uv in [('west',[2,0,14,16]),('east',[14,0,2,16])]}})
    return elements,textures
def octagon_shape(section):
    """Collision: the octagons as stepped boxes."""
    top=section in ('single','top');boxes=[]
    layers=[(OCT_R,0,15 if top else 16)]
    if top:
        boxes.append([4,15,4,12,16,12])
    if section in ('single','base'):
        layers.append((OCT_R+1,0,1))
    if top:
        layers.append((OCT_R+1,14,15))
    if section in ('service','band'):
        layers.append((OCT_R+1,15,16))
    for R,y0,y1 in layers:
        d=R*math.sqrt(2)
        for step in range(6):
            a=R-step*(R-d/2)/5;b=d-a
            boxes+=[[round(C-a,4),y0,round(C-b,4),round(C+a,4),y1,round(C+b,4)],[round(C-b,4),y0,round(C-a,4),round(C+b,4),y1,round(C+a,4)]]
    return boxes

def column_model(section):
    elements,tex=octagon_model(section)
    path=A/'models/block/fractionating_column'/f'1_0_{section}.json'
    textures={t:NS+'block/fractionating_column/'+t for t in sorted(tex)}
    if section == 'service':
        for key in PLATES:
            textures[key] += '_upper'
    textures['ladder']='create:block/ladder_brass'
    textures['particle']=NS+'block/fractionating_column/steel'
    write(path,composite(path,{'parent':'minecraft:block/block','render_type':'minecraft:cutout_mipped','textures':textures,'elements':elements}))


def column_apply(section):
    key='1_0_'+section
    model=NS+'block/fractionating_column/'+key
    if section not in ('body','band'):
        return {'model':model}
    return [{'model':model+plate.removeprefix('plate')} for plate in PLATES]


def column_walls():
    for section in SECTIONS:
        column_model(section)
    for section, suffix in [('body', ''), ('band', '_upper')]:
        for shift, plate in enumerate(PLATES):
            if section == 'body' and shift == 0:
                continue
            stem = '1_0_' + section + plate.removeprefix('plate')
            path = A/'models/block/fractionating_column'/(stem+'.json')
            write(path, {'parent': NS+'block/fractionating_column/1_0_body',
                         'textures': {key: NS+'block/fractionating_column/'+value+suffix
                                      for key,value in zip(PLATES,PLATES[shift:]+PLATES[:shift])}})


def column_rims(multipart):
    from generate_stirred_tank_vessel import octagon, obj_model, vertical_face
    outer, inner = octagon(OCT_R+1), octagon(OCT_R)
    for name, y, sections in [('foot',0,'single|base'), ('rim',14,'single|top'), ('band',15,'service|band')]:
        faces=[]
        for i,a in enumerate(outer):
            b=outer[i-1]
            mat,vertices,normal=vertical_face(a,b,y,y+1,'edge')
            faces.append((mat,[(x,h,z,u/vertices[-1][3],.25+v) for x,h,z,u,v in vertices],normal))
            for up in (False,True):
                strip=[a,b,inner[i-1],inner[i]]
                if not up:
                    strip.reverse()
                faces.append(('edge',[(x,y+int(up),z,u,v) for (x,z),(u,v) in
                    zip(strip,[(0,.25),(1,.25),(1,.3125),(0,.3125)])],(0,1 if up else -1,0)))
        path='block/fractionating_column/'+name
        texture=NS+'block/fractionating_column/edge'
        write(A/'models'/(path+'.json'),obj_model(path,faces,{'edge':texture,'particle':texture}))
        multipart.append({'when':{'width':1,'section':sections},'apply':{'model':NS+path}})


def column_corners(multipart):
    """Fold a one-texel lip over each side of each corner, just inside the horizontal rims."""
    from generate_stirred_tank_vessel import octagon, obj_model, vertical_face
    outer, inner = octagon(OCT_R + .875), octagon(OCT_R)

    def along(a, b):
        length = math.dist(a, b)
        return tuple(x + (y - x) / length for x, y in zip(a, b))

    # The ends sit inside the foot and band. Stop at the top rim below the lid.
    for name, height, sections in [('corners', 16, 'base|service|body|band'),
                                   ('corners_top', 14, 'single|top')]:
        faces = []
        for i, corner in enumerate(outer):
            after = (i + 1) % 8
            profile = [along(inner[i], inner[after]), along(corner, outer[after]),
                       corner, along(corner, outer[i-1]), along(inner[i], inner[i-1])]
            for a, b, u in zip(profile, profile[1:], (1, 5, 8, 7)):
                mat, vertices, normal = vertical_face(a, b, 0, height, 'edge')
                faces.append((mat, [(x, y, z, (u + int(s > 0))/16, v)
                                    for x, y, z, s, v in vertices], normal))
        path = 'block/fractionating_column/' + name
        texture = NS + 'block/fractionating_column/edge'
        write(A/'models'/(path+'.json'), obj_model(path, faces, {'edge': texture, 'particle': texture}))
        multipart.append({'when': {'width': 1, 'section': sections}, 'apply': {'model': NS + path}})


def column_assets():
    column_walls()
    multipart=[]
    for c in range(9):
        for section in SECTIONS:
            key=f'1_0_{section}'
            if key not in SHAPES:
                SHAPES[key]=octagon_shape(section)
            multipart.append({'when':{'width':1,'cell':c,'section':section},'apply':column_apply(section)})
    SHAPES['1_0_band']=octagon_shape('band')
    multipart.append({'when':{'width':1,'section':'band'},'apply':column_apply('band')})
    column_rims(multipart)
    column_corners(multipart)
    return multipart


def main():
    textures()
    multipart=column_assets()
    for cut in range(1,4):
        model('outlet_'+str(cut),port('north','cut_'+str(cut)))
        multipart.append({'when':{'cut':cut},'apply':{'model':NS+'block/fractionating_column/outlet_'+str(cut)}})
    for inlet in range(1,2):
        model('inlet_'+str(inlet),port('east','cut_'+str(inlet)))
        multipart.append({'when':{'inlet':inlet},'apply':{'model':NS+'block/fractionating_column/inlet_'+str(inlet)}})
    write(A/'blockstates/fractionating_column.json',{'multipart':multipart})
    from vessel_icons import vessel
    vessel('fractionating_column')
    SHAPES['outlet']=[b for b,t in port('north','cut_1')]
    SHAPES['inlet']=[b for b,t in port('east','cut_1')]
    write(A/'fractionating_column_shapes.json',SHAPES)
    ids=('fractionating_column',)
    for name in ids:write(D/'loot_table/blocks'/f'{name}.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':NS+name}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    for path in (R/'src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json',R/'src/main/resources/data/create/tags/block/non_movable.json'):
        data=json.loads(path.read_text()) if path.exists() else {'replace':False,'values':[]};data['values']=list(dict.fromkeys(data['values']+[NS+n for n in ids]));write(path,data)
    en={'size':'2×2 tower: %s×%s×%s; selected feed needs %s layers','performance':'Feed: up to %s mB air per %s ticks','progress':'Separation %s / %s ticks','ports':'East face: layer 3 compressed cooled air in. North face: layer 1 liquid oxygen out, layer 10 crude argon out, layer 14 nitrogen out','buffer':'%s: %s / %s mB','draw':'Layer %s outlet: %s','inlet':'Layer %s inlet: %s'}
    ja={'size':'2×2専用 %s×%s×%s・選択原料は%s段必要','performance':'原料：空気 最大%s mB / %s tick','progress':'分離 %s / %s tick','ports':'東面：3段目 圧縮・冷却した空気の搬入。北面：1段目 液化酸素、10段目 粗アルゴン、14段目 窒素の搬出','buffer':'%s：%s / %s mB','draw':'%s段目の搬出口：%s','inlet':'%s段目の搬入口：%s'}
    statuses={'width':('Use a complete 2×2 cross-section; other widths cannot operate','断面を2×2にしてください。ほかの幅では運転できません'),'height':('Too short for the selected feed; see its required height','選択原料に必要な高さが足りません'),'structure':('Incomplete column cross-section','塔の断面が完成していません'),'overhang':('Remove irregular extensions; leave a gap between independent columns','断面外の部品を取り除いてください。別の塔とは間隔を空けます'),'unloaded':('A required neighbouring chunk is unloaded','必要な周辺チャンクが読み込まれていません'),'idle':('Column ready','蒸留塔の準備完了'),'redstone':('Stopped by redstone','レッドストーン信号で停止中'),'running':('Separating air','空気を分離中'),'products_full':('An outlet buffer is full; drain every product','搬出側のバッファが満杯です。各生成物を搬出してください'),'feed':('Supply compatible feed to the east inlet; air needs 14 layers','東面へ原料を供給してください。空気は14段必要です')}
    for lang,index in [('en_us',0),('ja_jp',1)]:
        path=A/'lang'/f'{lang}.json';data=json.loads(path.read_text())
        data['block.create_kombinat.fractionating_column']=('Fractionation Tower','分留塔')[index]
        for k in [k for k in data if k.startswith('distillation.create_kombinat.')]:del data[k]
        for k,v in (en if index==0 else ja).items():data['distillation.create_kombinat.'+k]=v
        for k,v in statuses.items():data['distillation.create_kombinat.status.'+k]=v[index]
        write(path,data)
    print('Generated square column assets, 16px dark steel textures, collision shapes, recipe and bilingual text')
if __name__=='__main__':main()
