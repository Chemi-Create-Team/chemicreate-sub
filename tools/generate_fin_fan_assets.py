#!/usr/bin/env python3
"""Fin-fan bank: cooler radiator, large cooling fan and fan shroud textures and models.

Each wet cell has louvered intakes, a service end and packed heat-exchange media.
"""
from pathlib import Path
import json, math
from PIL import Image
from minecraft_style import grain
import wet_tower_shell

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
T = A / 'textures/block/chemical'
# Connected panel sheets are 48 px, so they live apart from the 16 px chemical textures, like block/tank.
P = A / 'textures/block/fin_fan'
NS = 'create_refinery_n_reactors:'
C = NS + 'block/chemical/'
F = NS + 'block/fin_fan/'
# Fan box steel, sampled from the fin-fan reference render.
STEEL = dict(shadow=(24, 21, 17), dark=(40, 37, 33), base=(64, 60, 55), mid=(80, 76, 70), hi=(96, 92, 86), edge=(122, 118, 112))
BRASS = dict(shadow=(74, 56, 22), dark=(104, 82, 36), base=(150, 122, 58), hi=(196, 168, 96))
# Radiator panels, sampled from the two block references: copper and brass frame over slate, and riveted iron.
COPPER = dict(dark=(68, 43, 29), base=(95, 63, 43), mid=(126, 84, 57), hi=(158, 105, 71))
GOLD = dict(shadow=(124, 96, 54), dark=(165, 128, 72), base=(197, 162, 86), hi=(247, 203, 108), glint=(255, 235, 140))
SLATE = dict(line=(18, 20, 23), dark=(29, 32, 34), base=(38, 43, 46), mid=(48, 54, 57), hi=(53, 59, 62))
IRON = dict(line=(21, 21, 22), dark=(35, 35, 35), base=(44, 44, 44), mid=(57, 56, 56), rim=(78, 78, 78), rivet=(150, 149, 149), rivet_dark=(102, 96, 96))
FIN = dict(gap=SLATE['line'], face=(48, 54, 57), lit=(76, 83, 87))
BLADE = dict(dark=(92, 87, 83), base=(128, 122, 117), hi=(158, 152, 146))
THROAT = (19, 18, 13)
FLAT = (THROAT, SLATE['line'], IRON['line'])
FAN_RADIUS = 17.5
SIDES = ('north', 'south', 'east', 'west', 'up', 'down')


def draw(name, size, pixel, roughness=1):
    im = Image.new('RGBA', size)
    for y in range(size[1]):
        for x in range(size[0]):
            c = pixel(x, y)
            if c is None:
                continue
            n = grain(name, x, y, roughness) if c not in FLAT else 0
            im.putpixel((x, y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return im


def save_texture(image, path):
    # Keep the shipped, optimized PNG when the generated pixels are identical.
    if path.exists():
        with Image.open(path) as current:
            if current.size == image.size and current.convert('RGBA').tobytes() == image.tobytes():
                return
    image.save(path)


def save(name, pixel, roughness=1):
    save_texture(draw(name, (16, 16), pixel, roughness), T / f'{name}.png')


def write(path, data):
    text = json.dumps(data, ensure_ascii=False, indent=2) + '\n'
    path.write_text(text, encoding='utf-8', newline='\n')


def edge_of(x, y, size):
    """Distance to the panel edge, and whether the pixel is on the lit (top or left) half of the frame."""
    edge = min(x, y, size - 1 - x, size - 1 - y)
    return edge, min(x, y) <= min(size - 1 - x, size - 1 - y)


def framed(size, inside):
    """First block reference: copper rim, bevelled brass frame, then a sunken slate field."""
    def pixel(x, y):
        edge, lit = edge_of(x, y, size)
        along = x if edge in (y, size - 1 - y) else y
        if edge == 0:
            return COPPER['dark'] if x in (0, size - 1) and y in (0, size - 1) else COPPER['base']
        if edge == 1:
            return COPPER['hi'] if lit else COPPER['mid']
        if edge == 2:
            return GOLD['glint'] if lit and along % 13 == 5 else GOLD['hi'] if lit else GOLD['dark']
        if edge == 3:
            return GOLD['base'] if lit else GOLD['shadow']
        if edge == 4:
            return SLATE['line']
        if edge == 5:
            return SLATE['dark'] if lit else SLATE['hi']
        return inside(x, y)
    return pixel


def slate(x, y):
    return SLATE['base']


def fins(x, y):
    """Round fin tubes, four per block, under the frame's shadow."""
    if x % 4 == 0:
        return FIN['gap']
    return (FIN['lit'], FIN['face'], SLATE['dark'])[x % 4 - 1]


def riveted(size):
    """Second block reference: dark iron with a raised rim and corner rivets."""
    rivets = {1, size - 3} | ({size // 2 - 1} if size > 16 else set())
    def pixel(x, y):
        edge, lit = edge_of(x, y, size)
        for rx in rivets:
            for ry in rivets:
                if (rx in (1, size - 3) or ry in (1, size - 3)) and 0 <= x - rx < 2 and 0 <= y - ry < 2:
                    return IRON['rivet'] if (x - rx, y - ry) == (0, 0) else IRON['rivet_dark']
        if edge == 0:
            return IRON['line']
        if edge in (1, 2):
            return IRON['rim'] if lit and edge == 1 else IRON['mid']
        if edge == 3:
            return IRON['line']
        blotch = (x // 2 * 73 + y // 2 * 151 + x // 5 * 29) % 7
        return IRON['dark'] if blotch < 2 else IRON['mid'] if blotch == 6 else IRON['base']
    return pixel


def frame(x, y):
    """Brass stock for the central port frame."""
    if y == 0 or x == 0:
        return BRASS['hi']
    if y == 15 or x == 15:
        return BRASS['shadow']
    return BRASS['dark'] if y in (1, 14) else BRASS['base']


def grille(x, y):
    """Port grating and the loose radiator top."""
    if x % 4 == 0:
        return SLATE['mid']
    return THROAT if x % 2 else SLATE['line']


def drive(x, y):
    """Bottom of the drive column: a brass bushing around the shaft socket."""
    d = math.hypot(x - 7.5, y - 7.5)
    if d < 2.6:
        return THROAT
    if d < 4.2:
        return BRASS['hi'] if x + y < 15 else BRASS['dark']
    if d < 5.2:
        return IRON['line']
    return riveted(16)(x, y)


def deck(x, y):
    """One pixel of the 48 px fan box top: rim band, riveted plate, toothed throat edge."""
    edge = min(x, y, 47 - x, 47 - y)
    d = math.hypot(x - 23.5, y - 23.5)
    if d < FAN_RADIUS:
        return None
    if edge == 0:
        return STEEL['edge']
    if edge < 4:
        along = x if edge in (y, 47 - y) else y
        if edge == 2 and along in (2, 45):
            return STEEL['edge']
        return STEEL['hi'] if edge == 1 else STEEL['mid']
    if edge == 4:
        return STEEL['shadow']
    if d < FAN_RADIUS + 1.5:
        tooth = int((math.atan2(y - 23.5, x - 23.5) + math.pi) / (2 * math.pi) * 48) % 2
        return STEEL['base'] if tooth else STEEL['shadow']
    if d < FAN_RADIUS + 2.5:
        return STEEL['edge']
    if x in (8, 39) and y in (8, 39):
        return STEEL['edge']
    if x in (8, 39) and y in (9, 40) or x in (9, 40) and y in (8, 39):
        return STEEL['shadow']
    return STEEL['hi'] if edge == 5 else STEEL['mid']


def wall(x, y):
    """Outer side of a fan box with a bevelled top edge and corner rivets."""
    if y == 0:
        return STEEL['edge']
    if y in (1, 2):
        return STEEL['hi'] if y == 1 else STEEL['base']
    if y in (3, 15):
        return STEEL['shadow']
    if y in (5, 13) and x in (2, 13):
        return STEEL['edge']
    return STEEL['dark'] if y == 14 else STEEL['mid']


def inner(x, y):
    """Shadowed inside of the fan box."""
    return STEEL['dark'] if y < 2 else STEEL['shadow']


def guard(x, y):
    """Loose shroud plate: a coarse grating inside a steel edge."""
    if x in (0, 15) or y in (0, 15):
        return STEEL['hi'] if x == 0 or y == 0 else STEEL['shadow']
    if x % 5 == 0 or y % 5 == 0:
        return STEEL['base']
    return THROAT


def blade(x, y):
    """Blade stock; rows run across the blade: lit leading edge, dark trailing edge, darker root."""
    if y == 0:
        return BLADE['hi']
    if y >= 6 or x < 2:
        return BLADE['dark']
    return BLADE['hi'] if y == 1 and x % 5 == 2 else BLADE['base']


def hub(x, y):
    """Dark hub cap with a bolt ring."""
    d = math.hypot(x - 7.5, y - 7.5)
    if 2.5 < d < 3.5 and (x + y) % 3 == 0:
        return STEEL['edge']
    if x in (0, 15) or y in (0, 15):
        return STEEL['shadow']
    return STEEL['dark'] if d < 2.5 else STEEL['base']


def textures():
    save('radiator_fins', framed(16, fins))
    for name, pixel in (('radiator_fin_panel', lambda size: framed(size, fins)), ('radiator_side_panel', lambda size: framed(size, slate)),
                        ('radiator_end_panel', riveted)):
        save_texture(draw(name, (16, 16), pixel(16), 1.5), P / f'{name}.png')
        save_texture(draw(name, (48, 48), pixel(48), 1.5), P / f'{name}_connected.png')
    save('radiator_top', riveted(16), 1.5)
    save('radiator_frame', frame)
    save('radiator_grille', grille)
    save('radiator_drive', drive, 1.5)
    sheet = draw('fan_deck', (48, 48), deck)
    save_texture(sheet.crop((16, 0, 32, 16)), T / 'fan_deck_side.png')
    save_texture(sheet.crop((0, 0, 16, 16)), T / 'fan_deck_corner.png')
    save('fan_guard', guard, 1.5)
    save('fan_shroud_wall', wall, 1.5)
    save('fan_shroud_inner', inner)
    save('fan_blade', blade)
    save('fan_hub', hub, 1.5)


def uv(f, t, face):
    """Vanilla UVs from position, which FinFanModels relies on for the panel orientation."""
    x1, y1, z1 = f
    x2, y2, z2 = t
    return {'north': [16 - x2, 16 - y2, 16 - x1, 16 - y1], 'south': [x1, 16 - y2, x2, 16 - y1], 'west': [z1, 16 - y2, z2, 16 - y1],
            'east': [16 - z2, 16 - y2, 16 - z1, 16 - y1], 'up': [x1, z1, x2, z2], 'down': [x1, 16 - z2, x2, 16 - z1]}[face]


def box(f, t, faces, cull=()):
    """faces maps each drawn side to a texture key or (key, uv)."""
    out = {}
    for side, spec in faces.items():
        key, area = spec if isinstance(spec, tuple) else (spec, uv(f, t, side))
        out[side] = {'uv': area, 'texture': '#' + key}
        if side in cull:
            out[side]['cullface'] = side
    return {'from': list(f), 'to': list(t), 'faces': out}


def model(textures, elements, **extra):
    return {'parent': 'minecraft:block/block', **extra, 'textures': textures, 'elements': elements}


def pierced_plate(edge, bore, base, top, upper, lower, side_material='steel'):
    # Preserve the whole panel's UV layout around a square opening for the rotating shaft.
    spans = [(edge,edge,16-edge,bore), (edge,16-bore,16-edge,16-edge),
             (edge,bore,bore,16-bore), (16-bore,bore,16-edge,16-bore)]
    faces = {side:side_material for side in SIDES}
    faces.update(up=upper, down=lower)
    return [box((x1,base,z1), (x2,top,z2), faces) for x1,z1,x2,z2 in spans]


def radiators():
    """Double-sided metal skins and the internal parts of a wet cell."""
    folder = A / 'models/block/cooler_radiator'
    material = {
        'particle': C + 'radiator_fins', 'steel': F + 'wet_frame',
        'tube': F + 'process_copper', 'fitting': C + 'radiator_frame', 'dark': C + 'fan_shroud_inner',
        'pipe': F + 'spray_pipe', 'water_band': F + 'water_band', 'drive': C + 'radiator_drive',
        'drop': F + 'spray_drop',
    }

    def metal(name, colors):
        def pixel(x, y):
            band = y % 8
            weight = 1 if band in (1, 2) else 0 if band < 5 else 2
            return colors[weight]
        draw(name, (16, 16), pixel, 2).save(P / (name + '.png'))
    metal('process_copper', ((155, 91, 62), (199, 135, 89), (108, 64, 49)))
    metal('spray_pipe', ((89, 126, 129), (140, 176, 173), (64, 96, 101)))
    metal('wet_frame', ((101, 114, 115), (137, 151, 148), (74, 84, 87)))
    metal('water_band', ((67, 128, 158), (113, 177, 196), (43, 85, 112)))
    metal('spray_drop', ((94, 179, 226), (184, 235, 244), (64, 138, 202)))

    def solid(f, t, mat, overrides=None):
        # Large fittings repeat a small piece of stock on each face without bleeding into the atlas.
        faces = {}
        for side in SIDES:
            u1, v1, u2, v2 = uv(f, t, side)
            faces[side] = (mat, [0, 0, min(16, u2-u1), min(16, v2-v1)])
        if overrides:
            faces.update(overrides)
        return box(f, t, faces)
    def save_model(name, parts):
        write(folder / (name + '.json'), model(material, parts, render_type='minecraft:cutout', ambientocclusion=False))

    wet_tower_shell.generate(folder, P, NS, draw, save_texture, box, model, write)
    floor_material = {'particle': C+'radiator_top', 'steel': F+'wet_frame', 'underside': C+'radiator_top'}
    floor = box((0,3.1,0), (16,4.5,16), {'up':'steel', 'down':'underside'})
    write(folder / 'sump_floor.json', model(floor_material, [floor], ambientocclusion=False))
    floor_material['underside'] = C+'radiator_drive'
    floor = pierced_plate(0,3,3.1,4.5,'steel','underside') + pierced_plate(3,5,3.8,5,'underside','underside')
    write(folder / 'formed_drive.json', model(floor_material, floor, ambientocclusion=False))

    # Both collars project beyond the solid end plate and meet a centred Create pipe.
    def port(band):
        parts = [solid((4,4,14),(12,12,16.3),'steel'),
                 solid((4.6,4.6,16.3),(11.4,11.4,17.25),band),
                 solid((5.5,5.5,17.25),(10.5,10.5,17.4),'dark')]
        for x in (4.5,10.5):
            for y in (4.5,10.5):
                parts.append(solid((x,y,16.3),(x+1,y+1,16.95),'fitting'))
        return parts
    save_model('central_port', port('tube') + [solid((6.8,6.8,12),(9.2,9.2,14.25),'tube')])
    save_model('water_port', port('water_band') + [solid((7,7,8),(9,9,14),'pipe'), solid((7,2,8),(9,7,10),'pipe')])

    from wet_radiator_core import packed_core
    packed_core(P, F, material, solid, box, save_model)

    # A loose casing retains the original finned-panel icon.
    loose_material = {'particle': C+'radiator_fins', 'fin': F+'radiator_fin_panel', 'side': F+'radiator_side_panel',
                      'end': F+'radiator_end_panel', 'grille': C+'radiator_grille', 'base': C+'radiator_top'}
    loose = []
    for normal,back,mat,f,t in (
        ('north','south','end',(0,0,0),(16,16,.25)),('south','north','end',(0,0,15.75),(16,16,16)),
        ('west','east','side',(0,0,0),(.25,16,16)),('east','west','fin',(15.75,0,0),(16,16,16))):
        skin = box(f,t,{normal:mat,back:mat})
        for face in skin['faces'].values():
            face['cullface'] = normal
        loose.append(skin)
    loose.append(box((0,0,0),(16,16,16),{'up':'grille','down':'base'},('up','down')))
    write(A / 'models/block/cooler_radiator.json', model(loose_material,loose,render_type='minecraft:cutout',ambientocclusion=False))
    # An otherwise identical loose open casing shows the blue basin through its top grating.
    def basin_grille(x,y):
        if min(x,y,15-x,15-y)<1:
            return IRON['rim']
        if x in (2,7,12):
            return (100,113,115) if y%5==0 else (70,82,86)
        if x in (3,8,13):
            return (44,53,56)
        if y in (4,5):
            return (105,137,138) if y==4 else (53,76,81)
        return (49,79,90) if (x+2*y)%7==0 else (31,51,62)
    save_texture(draw('open_spray_grate',(16,16),basin_grille,1),P/'open_spray_grate.png')
    write(A/'models/block/open_cooling_radiator.json',{'parent':NS+'block/cooler_radiator',
          'textures':{'grille':F+'open_spray_grate'}})
    pieces = wet_tower_shell.skins(NS)
    for drive, name in (('true','formed_drive'),('false','sump_floor')):
        pieces.append({'when':{'section':'bottom','drive':drive},'apply':{'model':NS+'block/cooler_radiator/'+name}})
    for section, outlet, name in (('top','false','central_port'), ('bottom','true','central_port'), ('bottom','false','water_port'),
                                 ('middle','true','central_port'), ('middle','false','water_port')):  # middle: row-end outlet / make-up

        for facing,y in (('south',0),('west',90),('north',180),('east',270)):
            pieces.append({'when':{'section':section,'port':'true','outlet':outlet,'facing':facing},
                           'apply':{'model':NS+'block/cooler_radiator/'+name, **({'y':y} if y else {})}})
    for block,tiers in (
        ('cooler_radiator',('sump_riser','process_bundle','spray_header')),
        ('open_cooling_radiator',('open_sump','open_riser','open_shower')),
    ):
        parts=pieces.copy()
        for facing,angle in (('south',0),('west',90),('north',180),('east',270)):
            parts.append({'when':{'section':'none','facing':facing},'apply':{'model':NS+'block/'+block, **({'y':angle} if angle else {})}})
            for tier,part in zip(('bottom','middle','top'),tiers):
                parts.append({'when':{'section':tier,'drive':'true','facing':facing},
                              'apply':{'model':NS+'block/cooler_radiator/'+part, **({'y':angle} if angle else {})}})
        write(A / ('blockstates/'+block+'.json'), {'multipart':parts})
    write(A / 'models/item/open_cooling_radiator.json', {'parent':NS+'block/open_cooling_radiator'})


def bearing_support():
    # Seat the arms on the lower bearing plate, around the opening for the vertical shaft.
    beams = []
    for x,z in ((-1,0),(1,0),(0,-1),(0,1)):
        def beam(start,end,half,y1,y2,material):
            a=(8+min(start*x,end*x)-abs(z)*half,y1,8+min(start*z,end*z)-abs(x)*half)
            b=(8+max(start*x,end*x)+abs(z)*half,y2,8+max(start*z,end*z)+abs(x)*half)
            return box(a,b,{s:material for s in SIDES})
        beams.append(beam(4,8,.54,.1,1.57,'cast_iron'))
        beams.append(beam(4,8,.9,1.57,2,'lining'))
    return beams


def fan():
    rotor_textures = {'cast_iron': C + 'fan_hub', 'axis': 'create:block/axis', 'axis_top': 'create:block/axis_top', 'particle': C + 'fan_hub'}
    rotor = json.loads((A / 'models/block/cooling_fan/rotor.json').read_text(encoding='utf-8'))
    rotor_textures['lining'] = C + 'stainless'
    rotor['textures'] = rotor_textures
    rotor['elements'] = [e for e in rotor['elements'] if any(f['texture'] in ('#axis', '#cast_iron') for f in e['faces'].values())]
    for e in rotor['elements']:
        if e['faces']['down']['texture'] == '#cast_iron':
            e['faces']['down']['texture'] = '#lining'
    write(A / 'models/block/cooling_fan/rotor.json', rotor)
    fan_path = NS + 'block/cooling_fan/'
    # Rotate a single pitched paddle about the hub, keeping its UVs and pitch on every spoke.
    blades = {f'blade_{angle}': {'parent': fan_path + 'blade', 'transform': {'origin': 'center', 'rotation': [0, angle, 0]}}
              for angle in range(0, 360, 45)}
    write(A / 'models/block/cooling_fan/blades.json',
          {'loader': 'neoforge:composite', 'textures': {'particle': C + 'fan_blade'}, 'children': blades})
    block = json.loads((A / 'models/block/cooling_fan/block.json').read_text(encoding='utf-8'))
    block['textures']['lining'] = C + 'stainless'
    block['elements'] = pierced_plate(4,5,0,2,'cast_iron','lining','cast_iron') + bearing_support()
    write(A / 'models/block/cooling_fan/block.json', block)
    item = json.loads((A / 'models/item/cooling_fan.json').read_text(encoding='utf-8'))
    item['loader'] = 'neoforge:composite'
    item['textures'] = {'particle': C + 'fan_hub'}
    item['children'] = {'support': {'parent': fan_path + 'block'}, 'rotor': {'parent': fan_path + 'rotor'}, **blades}
    write(A / 'models/item/cooling_fan.json', item)


def exhaust_rim(corner):
    # Four identical corner/side pairs complete a sixteen-sided rolled steel cowl.
    # The cardinal face lives in a side piece, the three turns between cardinals in a corner.
    cx, cz = (24, 24) if corner else (8, 24)
    parts = []
    for deg in ((22.5, 45, 67.5) if corner else (0,)):
        for inside, outside, bottom, top, material in (
            (17.65, 19.8, 9.85, 10.9, 'hem'),
            # The stack rises 8px above the shroud so it reads as an exhaust stack from the side.
            (17.85, 19.05, 10.85, 23, 'sheet'),
            (17.65, 19.55, 22.95, 23.98, 'hem'),
        ):
            angle = math.radians(deg)
            r = (inside + outside) / 2
            x, z = cx - r*math.sin(angle), cz - r*math.cos(angle)
            half = outside * math.tan(math.pi/16)
            width = (outside - inside) / 2
            # Keep coplanar caps at neighbouring mitres from z-fighting.
            step = .015 if deg in (22.5, 67.5) else 0
            y1, y2 = bottom+step, top+step
            along_x = deg <= 45
            dx, dz = (half, width) if along_x else (width, half)
            outer, inner = ('north', 'south') if along_x else ('west', 'east')
            wall_uv = [0, 0, round(2*half, 3), round(y2-y1, 3)]
            cap_uv = [0, 0, round(2*dx, 3), round(2*dz, 3)]
            element = box([round(x-dx, 4), y1, round(z-dz, 4)], [round(x+dx, 4), y2, round(z+dz, 4)],
                          {outer: (material, wall_uv), inner: (material, wall_uv), 'up': ('hem', cap_uv),
                           'down': ('hem', cap_uv)})
            turn = deg if along_x else deg - 90
            if turn:
                element['rotation'] = {'angle': turn, 'axis': 'y', 'origin': [round(x, 4), 0, round(z, 4)]}
            parts.append(element)
    return parts


def shroud():
    """The rectangular steel deck sits below the open exhaust cowl around each hub."""
    # Folded sheet has horizontal swages and rivets visible on the inside and outside of the rim.
    def cowl_plate(x, y):
        if y == 0:
            return (105, 113, 116)
        if y == 1 and x in (1, 6, 13):
            return (127, 134, 134)
        if y == 3:
            return (66, 72, 76)
        return (81, 89, 93) if x%8 else (72, 80, 84)
    save_texture(draw('exhaust_cowl', (16,16), cowl_plate, 1.5), P / 'exhaust_cowl.png')

    # Layer four is only the flat top plate of the third tier; the round stack stands on it around the fan.
    def plate(walls):
        faces = {'up': ('deck', [0,0,16,16]), 'down': ('deck_lining', [0,16,16,0])}
        faces.update({s: ('wall' if s in walls else 'lining', [0,0,16,1]) for s in ('north','south','east','west')})
        element = box((0,0,0), (16,1,16), faces)
        for s in walls + ('down',):
            element['faces'][s]['cullface'] = s
        return element
    def lowered(elements):
        # The stack foot drops onto the plate; its top stays at the old 23.98 height,
        # so the sheet is split in two courses to keep the texture unstretched.
        out = []
        for e in elements:
            if any(f['texture'] == '#sheet' for f in e['faces'].values()):
                lo = e['from'][1] - 9; mid = round((lo + 23) / 2, 4)
                for a, b in ((lo, mid), (mid, 23)):
                    n = copy.deepcopy(e); n['from'][1] = a; n['to'][1] = b
                    for f in n['faces'].values():
                        if f['texture'] == '#sheet': f['uv'][3] = round(b - a, 4)
                    out.append(n)
            elif e['from'][1] < 20:
                e['from'][1] -= 9; e['to'][1] -= 9; out.append(e)
            else:
                out.append(e)
        return out
    side = [plate(('north',))] + lowered(exhaust_rim(False))
    # Each beam runs from the hub to the stack wall.
    side += [box((7.46,.1,4.5),(8.54,1.57,16),{s:'wall' for s in SIDES}),
             box((7.1,1.57,4.5),(8.9,2,16),{s:'lining' for s in SIDES})]
    corner = [plate(('north','west'))] + lowered(exhaust_rim(True))
    for part, elements in (('side', side), ('corner', corner)):
        with Image.open(T / 'stainless.png') as steel, Image.open(T / f'fan_deck_{part}.png') as deck:
            lining = steel.convert('RGBA')
            # Open the plate inside the stack so the fan draws through to the drift eliminators below.
            hx = 8 if part == 'side' else 24
            plate_top = deck.convert('RGBA')
            for u in range(16):
                for v in range(16):
                    if (u+.5-hx)**2 + (v+.5-24)**2 < 17.8**2: plate_top.putpixel((u, v), (0, 0, 0, 0))
            plate_top.save(P / f'fan_top_plate_{part}.png')
            lining.putalpha(plate_top.getchannel('A'))
            lining.save(P / f'fan_deck_lining_{part}.png')
        textures = {'wall': C+'fan_shroud_wall', 'lining': C+'stainless', 'sheet': F+'exhaust_cowl',
                    'hem': NS+'block/stainless_steel_block', 'deck': F+f'fan_top_plate_{part}',
                    'deck_lining': F+f'fan_deck_lining_{part}', 'particle': C+'fan_shroud_wall'}
        write(A / f'models/block/cooling_fan_shroud/{part}.json', model(textures, elements, render_type='minecraft:cutout'))


if __name__ == '__main__':
    textures()
    radiators()
    fan()
    shroud()
    print('Generated fin-fan radiator, fan and shroud textures and models')
