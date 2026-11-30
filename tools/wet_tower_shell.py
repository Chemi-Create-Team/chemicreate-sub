"""Baked 3×3 wet-tower cladding. Local south is the service end, X spans its width."""

def generate(models, sprites, ns, draw, save_texture, box, model, write):
    prefix = ns + 'block/fin_fan/'
    textures = {
        'particle': prefix+'wet_end_sheet', 'sheet': prefix+'wet_end_sheet',
        'slat': prefix+'wet_louver', 'frame': prefix+'wet_case_steel',
        'zinc': prefix+'wet_zinc', 'bolt': ns+'block/chemical/stainless',
    }

    def end_sheet(size):
        def pixel(x, y):
            edge = min(x,y,size-1-x,size-1-y)
            if edge == 0:
                tone = 55
            elif y in (1, size-2):
                tone = 101 if y == 1 else 74
            elif x % 16 in (2, 13) and y in (3,size-4):
                tone = 129
            else:
                tone = (67, 73, 76, 85, 95, 74, 70, 67)[x % 8] + ((x//2+3*(y//3))%3)
            return (tone-4, tone, tone+2)
        return pixel

    for size,suffix in ((16,''),(48,'_connected')):
        save_texture(draw('wet_end_sheet', (size,size), end_sheet(size), 1.7), sprites / ('wet_end_sheet'+suffix+'.png'))

    def stock(name, base, levels):
        def pixel(x, y):
            light = levels[y % len(levels)] + (1 if (x//3 + y//2) % 3 == 0 else 0)
            return tuple(t+light for t in base)
        save_texture(draw(name,(16,16),pixel,1),sprites/(name+'.png'))
    stock('wet_louver', (42,48,49), (3,1,0,0,-2,-2,1,2))
    stock('wet_case_steel', (66,76,78), (8,3,0,0,-1,-2,0,1))
    stock('wet_zinc', (98,106,108), (4,2,0,-1,0,2,3,0))

    def store(name, elements):
        write(models/(name+'.json'), model(textures,elements,ambientocclusion=False))

    def part(a, b, mat, cull, face_names=None):
        # Even the inward faces should disappear between assembled radiator blocks.
        sides = face_names or ('north','south','east','west','up','down')
        ans = box(a,b,{f:mat for f in sides})
        for face in ans['faces'].values():
            face['cullface'] = cull
            uv = face['uv']
            for axis in (0,1):
                offset = min(0,uv[axis]) or max(0,uv[axis+2]-16)
                uv[axis], uv[axis+2] = round(uv[axis]-offset,4), round(uv[axis+2]-offset,4)
        return ans

    def panel_piece(normal,u1,u2,y1,y2,d1,d2,mat='frame',sides=None):
        # Positive depth is measured inwards, independently of the side of the tower.
        if normal == 'west':
            a,b = (d1,y1,u1),(d2,y2,u2)
        elif normal == 'east':
            a,b = (16-d2,y1,u1),(16-d1,y2,u2)
        elif normal == 'north':
            a,b = (u1,y1,d1),(u2,y2,d2)
        else:
            a,b = (u1,y1,16-d2),(u2,y2,16-d1)
        return part(a,b,mat,normal,sides)

    long_sides = ('west','east')
    ends = ('north','south')

    def blades(levels,window=False):
        slats = []
        for normal in long_sides:
            for y in levels:
                for u1,u2 in ([(.57,5.1),(10.9,15.43)] if window else [(.57,15.43)]):
                    p = panel_piece(normal,u1,u2,y-.18,y+.18,.12,1.95,'slat',('up','down','west','east'))
                    # The outer lip sheds spray outwards and down. The two banks mirror each other.
                    p['rotation'] = {'angle':45 if normal=='west' else -45, 'axis':'z',
                                     'origin':[1.035 if normal=='west' else 14.965,y,8]}
                    slats.append(p)
        return slats

    # 21 blades at a two-pixel pitch. The middle band exchanges two blades' centres for the sight glass.
    common = blades((11,13,15))
    for normal in long_sides:
        for u1,u2 in ((0,.68),(15.32,16)):
            common.append(panel_piece(normal,u1,u2,0,16,.08,1.95,'zinc'))
    store('intake_frame',common)
    store('intake_low_rows',blades((1,3,5)))
    store('intake_middle_rows',blades((7,9)))
    glass = blades((7,9),window=True)
    for normal in long_sides:
        for u1,u2,y1,y2 in ((5,6,5,11),(10,11,5,11),(6,10,5,6),(6,10,10,11)):
            glass.append(panel_piece(normal,u1,u2,y1,y2,.04,1.98,'zinc'))
    store('intake_sight_glass',glass)

    rail, cap = [],[]
    for normal in (*long_sides,*ends):
        for y1,y2,d1,d2,mat in ((0,.65,0,2.1,'frame'),(.65,2.5,.76,1.34,'frame'),
                                  (2.5,3.15,0,2.1,'frame'),(3.15,6.25,.35,1.45,'zinc'),
                                  (6.25,6.75,.15,1.6,'frame')):
            # End rails meet the long rails at the corners; avoid coplanar corner faces.
            rail.append(panel_piece(normal,0,16,y1,y2,d1,d2,mat,
                                    (normal,'up','down') if normal in long_sides else (normal,)))
        cap.append(panel_piece(normal,0,16,15.68,16,.08,1.55,'frame',(normal,'up')))
    store('intake_base',rail)
    store('intake_cap',cap)

    def wall(normal,bottom,hatch):
        low = 6.75 if bottom else 0
        view = ('north','south')
        rects = ((0,16,low,16),) if not hatch else ((0,2,low,16),(14,16,low,16),(2,14,low,1.5),(2,14,14,16))
        bits = [panel_piece(normal,u1,u2,y1,y2,.6,1.15,'sheet',view) for u1,u2,y1,y2 in rects]
        for x in (3.25,11.25):
            for lo,hi in ([(low,16)] if not hatch else [(low,1.5),(14,16)]):
                bits.append(panel_piece(normal,x,x+.85,lo,hi,.22,.61,'zinc',('west','east',normal)))
        return bits

    store('end_sheet',wall('north',False,False)+wall('south',False,False))
    store('end_sill',wall('north',True,False)+wall('south',True,False))
    door_frame = wall('north',False,False)+wall('south',False,True)
    for u1,u2,y1,y2 in ((1,2,1,15),(14,15,1,15),(2,14,.6,1.5),(2,14,14,15)):
        door_frame.append(panel_piece('south',u1,u2,y1,y2,-.23,1.24,'frame'))
    for x in (2.3,11.5):
        door_frame.append(panel_piece('south',x,x+2.2,13.7,14.65,-1.5,-.16,'bolt'))
    store('hatch_frame',door_frame)

    # The cover folds upwards against the closed panel above, clearing the pipework and coil ends.
    cover = [(1.65,14.35,1.0,14.05,-.67,-.2,'frame'),
             (2.25,13.75,1.6,13.45,-.91,-.66,'zinc')]
    for x in (2.4,11.7):
        cover += [(x,x+1.8,11.8,14.1,-1.0,-.87,'frame'), (x+.45,x+1.2,2,4.45,-1.20,-.89,'frame'),
                  (x+.10,x+1.55,2.5,3.05,-1.6,-1.14,'bolt')]
    for name,opened in (('hatch_closed',False),('hatch_open',True)):
        parts = []
        for u1,u2,y1,y2,d1,d2,mat in cover:
            if opened:
                y1,y2 = 28.4-y2,28.4-y1
                d1,d2 = -2.5-d2,-2.5-d1
            parts.append(panel_piece('south',u1,u2,y1,y2,d1,d2,mat))
        store(name,parts)


def blockstates(ns):
    pieces = []
    def add(section,name,**properties):
        for facing,angle in (('south',0),('west',90),('north',180),('east',270)):
            apply={'model':ns+'block/'+name}
            if angle:
                apply['y']=angle
            pieces.append({'when':{'section':section,'facing':facing,**properties},'apply':apply})

    group='cooler_radiator/'
    formed='bottom|middle|top'
    add('none','cooler_radiator')
    add(formed,group+'intake_frame')
    add('bottom',group+'intake_base')
    add('top',group+'intake_cap')
    add('middle|top',group+'intake_low_rows')
    add(formed,group+'intake_middle_rows',panel='none|closed|open')
    add('middle',group+'intake_sight_glass',panel='window')
    add('bottom',group+'end_sill')
    add('middle|top',group+'end_sheet',panel='none|window')
    add('middle',group+'hatch_frame',panel='closed|open')
    add('middle',group+'hatch_open',panel='open')
    add('middle',group+'hatch_closed',panel='closed')
    return pieces
