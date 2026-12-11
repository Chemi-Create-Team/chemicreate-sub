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

    # Each skin faces local south. The blockstate places one only on a perimeter block.
    def edge(u1,u2,y1,y2,d1,d2,mat,sides=None):
        sides = sides or ('north','south','east','west','up','down')
        element = box((u1,y1,16-d2),(u2,y2,16-d1),{f:mat for f in sides})
        return element

    def blades(levels):
        slats = []
        for y in levels:
            # Full block width so the slats run on across neighbouring blocks.
            p = edge(0,16,y-.18,y+.18,.12,1.95,'slat')
            p['rotation'] = {'angle':45, 'axis':'x', 'origin':[8,y,14.965]}
            slats.append(p)
        return slats

    for name, levels in (('intake_full',(1,3,5,7,9,11,13,15)),('intake_sill',(7,9,11,13,15))):
        store(name,blades(levels))
    # One post per vertical tower edge instead of one at every block seam.
    store('corner_post',[box((0,0,14.6),(1.4,16,16),{f:'zinc' for f in ('north','south','east','west','up','down')})])

    def end_wall(low):
        # A plain sheet: the connected texture draws one panel across the 3x3 face.
        return [edge(0,16,low,16,.6,1.15,'sheet',('north','south'))]
    store('end_sheet',end_wall(0))
    store('end_sill',end_wall(6.75))
    store('intake_base',[edge(0,16,y1,y2,d1,d2,mat,('north','south','up','down'))
                         for y1,y2,d1,d2,mat in ((0,.65,.04,2.1,'frame'),(.65,2.5,.76,1.34,'frame'),
                         (2.5,3.15,.04,2.1,'frame'),(3.15,6.25,.35,1.45,'zinc'),(6.25,6.75,.15,1.6,'frame'))])
    store('intake_cap',[edge(0,16,15.68,16,.08,1.55,'frame',('north','south','up','down'))])


def skins(ns):
    pieces = []
    directions = (('south',0,'cell_z','2'),('west',90,'cell_x','0'),
                  ('north',180,'cell_z','0'),('east',270,'cell_x','2'))

    def add(section,name,angle,**extra):
        apply={'model':ns+'block/'+name}
        if angle:
            apply['y']=angle
        pieces.append({'when':{'section':section,**extra},'apply':apply})

    for facing,angle,cell,edge in directions:
        for section,model in (('bottom','intake_base'),('top','intake_cap')):
            add(section,'cooler_radiator/'+model,angle,**{cell:edge})
        # Both process-port ends are sheeted. The other pair are intake louvers.
        same_axis,across = ('north|south','east|west') if cell=='cell_z' else ('east|west','north|south')
        for section,end,intake in (('bottom','end_sill','intake_sill'),('middle|top','end_sheet','intake_full')):
            add(section,'cooler_radiator/'+end,angle,**{cell:edge,'facing':same_axis})
            add(section,'cooler_radiator/'+intake,angle,**{cell:edge,'facing':across})
    for cx,cz,angle in (('0','2',0),('0','0',90),('2','0',180),('2','2',270)):
        add('bottom|middle|top','cooler_radiator/corner_post',angle,cell_x=cx,cell_z=cz)
    return pieces
