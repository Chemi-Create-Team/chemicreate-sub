#!/usr/bin/env python3
"""Fin-fan bank: cooler radiator, large cooling fan and fan shroud textures and models.

Each wet radiator cell uses the original metal panels with a four-pixel sight
glass on each long side, above a sump under the original fan box.
"""
from pathlib import Path
import json, math
from PIL import Image
from minecraft_style import grain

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
PITCH = 22.5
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

    def sight_glass(image):
        # A one-pixel metal bezel and a recessed 4 x 4 clear pane. The surrounding pixels are the original panel.
        half = image.width // 2
        for y in range(half-3, half+3):
            for x in range(half-3, half+3):
                if half-2 <= x < half+2 and half-2 <= y < half+2:
                    color = (0, 0, 0, 0)
                elif x == half-3 or y == half-3:
                    color = (79, 90, 90, 255)
                else:
                    color = (155, 173, 171, 255)
                image.putpixel((x, y), color)
        return image

    for panel in ('fin_panel', 'side_panel'):
        for suffix in ('', '_connected'):
            with Image.open(P / f'radiator_{panel}{suffix}.png') as original:
                sight_glass(original.convert('RGBA')).save(P / f'wet_{panel}{suffix}.png')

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

    # Inner faces cull against the same exterior neighbour: adjoining cells have no partition.
    casing = {'particle': C+'radiator_fins', 'fin': F+'wet_fin_panel', 'side': F+'wet_side_panel',
              'end': F+'radiator_end_panel', 'lining': F+'wet_fill_mesh', 'grille': C+'radiator_grille',
              'base': C+'radiator_top'}
    walls = []
    for normal, back, outside, inside, f, t in (
        ('north', 'south', 'end', 'end', (0,0,0), (16,16,.25)),
        ('south', 'north', 'end', 'end', (0,0,15.75), (16,16,16)),
        ('west', 'east', 'side', 'lining', (0,0,0), (.25,16,16)),
        ('east', 'west', 'fin', 'lining', (15.75,0,0), (16,16,16)),
    ):
        skin = box(f, t, {normal: outside, back: inside})
        for face in skin['faces'].values():
            face['cullface'] = normal
        walls.append(skin)
    write(folder / 'formed.json', model(casing, walls, render_type='minecraft:cutout', ambientocclusion=False))
    floor_material = {'particle': C+'radiator_top', 'steel': F+'wet_frame', 'underside': C+'radiator_top'}
    floor = box((0,0,0), (16,2,16), {'up':'steel', 'down':'underside'}, ('down',))
    write(folder / 'sump_floor.json', model(floor_material, [floor], ambientocclusion=False))

    floor_material['underside'] = C+'radiator_drive'
    # The recessed gland leaves six pixels clear for the diagonal of Create's four-pixel axle.
    floor = pierced_plate(0,3,0,2,'steel','underside') + pierced_plate(3,5,1,3,'underside','underside')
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
    header = [solid((6.8,6.8,9),(9.2,9.2,14),'tube'), solid((-11.1,6.9,8),(27.1,9.1,10.2),'tube')]
    for x in (-10,26):
        header.append(solid((x-1.1,1.5,8),(x+1.1,6.9,10.2),'tube'))
    save_model('central_port', port('tube') + header)
    save_model('water_port', port('water_band') + [solid((7,7,8),(9,9,14),'pipe'), solid((7,2,8),(9,7,10),'pipe')])

    # The drive block sits under the middle of a 48×48 px cell. Local Z follows
    # the bank; tiers share their coordinates and the siding has a 4 px eyepiece.
    def mesh_pixel(x, y):
        # Stagger narrow perforations. The small, muted pattern reads behind
        # the galvanized pipes without a high-contrast checkerboard at distance.
        slot = (x + 2*(y//4)) % 4
        if y%4 < 3 and slot == 0:
            return (55, 65, 69)
        if y%4 == 0 and slot == 1:
            return (92, 103, 104)
        return (78, 89, 92)
    fill_tile = draw('radiator_fill_mesh', (16, 16), mesh_pixel, 1.2)

    # Raised galvanized tread plate over the sump. Tiling these plates along Z
    # keeps the service walk continuous across adjoining fan cells.
    def tread_pixel(x, y):
        if (x % 8, y % 8) in ((1, 1), (2, 2), (5, 6), (6, 5)):
            return (165, 176, 172)
        if (x % 8, y % 8) in ((1, 2), (2, 3), (5, 7), (6, 6)):
            return (99, 113, 115)
        return (132, 145, 143)
    draw('radiator_tread', (16, 16), tread_pixel, 1.5).save(P / 'radiator_tread.png')
    deck = []
    for z in (-16, 16):
        deck.append(solid((4,13.6,z), (12,14.6,z+16), 'steel',
                          {'up': ('tread', [4,0,12,16])}))
    deck.extend(pierced_plate(0,5,13.6,14.6,'tread','steel'))
    for x in (3.6, 12):
        for z in (-16,16):
            deck.append(solid((x,12.65,z), (x+.4,14.75,z+16), 'steel'))
    for x in (-.4,16):
        deck.append(solid((x,12.65,0), (x+.4,14.75,16), 'steel'))
    for z in (-11, 13):
        deck.append(solid((-15.4,12.5,z), (31.4,13.5,z+1.5), 'steel'))

    wet_middle, wet_top = [], []
    for sign in (-1, 1):
        # Reflect a part across the aisle, keeping wall racks tight to the sides.
        def wall_part(tier, inner, outer, y1, y2, z1, z2, mat):
            x1, x2 = sorted((8 + sign*inner, 8 + sign*outer))
            element = solid((x1,y1,z1), (x2,y2,z2), mat)
            tier.append(element)
            return element

        # Supply riser and elbow into its overhead spray line. Narrow reinforcing
        # frames and diagonal tie rods stand proud of the expanded-metal fill.
        wall_part(deck, 16.3,19.7,2,16,-11.7,-8.3,'pipe')
        wall_part(wet_middle, 16.3,19.7,0,16,-11.7,-8.3,'pipe')
        wall_part(wet_top, 16.3,19.7,0,10,-11.7,-8.3,'pipe')
        for layer, y in ((deck,6), (wet_middle,11), (wet_top,7)):
            wall_part(layer, 15.95,20.05,y,y+1.3,-12.05,-7.95,'steel')
        wall_part(wet_top, 12.2,18.6,9.3,11.6,-11.2,-8.8,'pipe')

        for z in (-14, 29):
            wall_part(deck, 21.2,22.65,3,16,z,z+1.45,'steel')
            wall_part(wet_middle, 21.2,22.65,0,16,z,z+1.45,'steel')
            wall_part(wet_top, 21.2,22.65,0,14.75,z,z+1.45,'steel')
        for y in (1.6,13.2):
            wall_part(wet_middle, 17.15,18.85,y,y+1.7,-16,32,'tube')
        wall_part(wet_middle, 21.4,22.65,-2.5,-1.35,-16,32,'steel')
        wall_part(wet_top, 21.4,22.65,13.5,14.75,-16,32,'steel')
        for z, angle in ((-5,22.5), (20,-22.5)):
            tie = wall_part(wet_middle, 20.3,20.85,-2.15,30.25,z-.38,z+.38,'steel')
            tie['rotation'] = {'origin': [8+sign*20.55,14,z], 'angle': angle, 'axis':'x'}

        wall_part(wet_top, 12.4,14.6,9.3,11.6,-16,32,'pipe')
        for z in (-10,2,14,26):
            wall_part(wet_top, 12.25,14.75,7.85,9.5,z-1.25,z+1.25,'fitting')
            wall_part(wet_top, 12.6,14.4,7.35,7.85,z-.9,z+.9,'dark')

    # The ninth nozzle hangs off the cross-feed at the upstream roof truss;
    # the remaining eight spray the two fill banks beside the central walkway.
    wet_top.extend([solid((-5.5,9.6,-10.85),(21.5,11.2,-9.15),'pipe'),
                    solid((-1.25,7.85,-11.25),(1.25,9.65,-8.75),'fitting'),
                    solid((-.9,7.35,-10.9),(.9,7.85,-9.1),'dark')])
    write(folder / 'sump_riser.json', model(dict(material, tread=F+'radiator_tread'), deck,
                                            render_type='minecraft:cutout', ambientocclusion=False))
    save_model('process_bundle', wet_middle)
    save_model('spray_header', wet_top)
    save_model('drop', [solid((-.39,-.84,-.39),(.39,.26,.39),'drop'),
                        solid((-.2,.26,-.2),(.2,.74,.2),'drop')])

    # The lining repeats galvanized fill, with the bottom tier changing to the original sump plate.
    sheet = Image.new('RGBA', (48,48))
    for y in (0,16,32):
        for x in (0,16,32):
            sheet.paste(fill_tile,(x,y))
    with Image.open(P / 'radiator_end_panel_connected.png') as plate:
        sheet.paste(plate.crop((0,32,48,48)),(0,32))
    sight_glass(sheet).save(P / 'wet_fill_mesh_connected.png')
    sight_glass(fill_tile).save(P / 'wet_fill_mesh.png')

    # A single unformed casing keeps the small sight glass and the original grille on top.
    loose = walls + [box((0,0,0),(16,16,16),{'up':'grille','down':'base'},('up','down'))]
    write(A / 'models/block/cooler_radiator.json', model(casing, loose, render_type='minecraft:cutout', ambientocclusion=False))
    pieces = []
    for facing, y in (('south',0),('west',90),('north',180),('east',270)):
        rotation = {'y':y} if y else {}
        for section, name in (('none', 'block/cooler_radiator'), ('bottom|middle|top', 'block/cooler_radiator/formed')):
            pieces.append({'when':{'section':section,'facing':facing}, 'apply':{'model':NS+name, **rotation}})
    for drive, name in (('true','formed_drive'),('false','sump_floor')):
        pieces.append({'when':{'section':'bottom','drive':drive},'apply':{'model':NS+'block/cooler_radiator/'+name}})
    for section, name in (('bottom','water_port'),('middle','central_port')):
        for facing, y in (('south',0),('west',90),('north',180),('east',270)):
            pieces.append({'when':{'section':section,'port':'true','facing':facing},
                           'apply':{'model':NS+'block/cooler_radiator/'+name, **({'y':y} if y else {})}})
    write(A / 'blockstates/cooler_radiator.json', {'multipart':pieces})


def blade_element(f, t, along_x, rotation):
    long_side, end = ('blade', [0, 6, 13, 7]), ('blade', [0, 6, 7, 7])
    sides = {'north': long_side, 'south': long_side, 'east': end, 'west': end} if along_x else \
        {'north': end, 'south': end, 'east': long_side, 'west': long_side}
    element = box(f, t, {'up': ('blade', [0, 0, 13, 7]), 'down': ('lining', [0, 0, 13, 7]), **sides})
    if not along_x:
        element['faces']['up']['rotation'] = element['faces']['down']['rotation'] = 90
    element['rotation'] = rotation
    return element


def blades(pitched=True):
    """Four wide paddle blades, each pitched about its own length; the renderer draws them twice 45 degrees apart."""
    elements = []
    for f, t, axis, sign in (((12, 7, 4.5), (25, 8, 11.5), 'x', 1), ((-9, 7, 4.5), (4, 8, 11.5), 'x', -1),
                             ((4.5, 7, 12), (11.5, 8, 25), 'z', 1), ((4.5, 7, -9), (11.5, 8, 4), 'z', -1)):
        rotation = {'angle': sign * PITCH, 'axis': axis, 'origin': [8, 7.5, 8]} if pitched else {'angle': 45, 'axis': 'y', 'origin': [8, 7.5, 8]}
        elements.append(blade_element(f, t, axis == 'x', rotation))
    return elements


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
    write(A / 'models/block/cooling_fan/blades.json', {'textures': {'blade': C + 'fan_blade', 'lining': C + 'stainless', 'particle': C + 'fan_blade'}, 'elements': blades()})
    block = json.loads((A / 'models/block/cooling_fan/block.json').read_text(encoding='utf-8'))
    block['textures']['lining'] = C + 'stainless'
    block['elements'] = pierced_plate(4,5,0,2,'cast_iron','lining','cast_iron')
    write(A / 'models/block/cooling_fan/block.json', block)
    item = json.loads((A / 'models/item/cooling_fan.json').read_text(encoding='utf-8'))
    # An item model has no renderer, so its diagonal set is flat.
    item['textures'] = {**rotor_textures, 'blade': C + 'fan_blade'}
    item['elements'] = block['elements'] + rotor['elements'] + blades() + blades(False)
    write(A / 'models/item/cooling_fan.json', item)


def shroud():
    """Fan box pieces: the hub lies to +Z of a side and to +X+Z of a corner; the deck sits 1 px under the rim."""
    rim_top = ('wall', [0, 0, 16, 3])
    def skirt(f, t, faces, edge):
        # The inward face and underside disappear with the outer face at a shared roof edge.
        element = box(f, t, faces)
        for face in element['faces'].values():
            face['cullface'] = edge
        return element

    north = skirt((0,0,0), (16,13,3), {'north':('wall',[0,3,16,16]), 'south':'lining', 'down':'lining'}, 'north')
    west = skirt((0,0,0), (3,13,16), {'west':('wall',[0,3,16,16]), 'east':'lining'}, 'west')
    # Keep bottom plates disjoint at a corner.
    west_foot = skirt((0,0,3), (3,0,16), {'down':'lining'}, 'west')
    side = [north,
            box((0,13,0), (16,16,4), {'up':'deck', 'north':rim_top, 'south':'lining', 'down':'lining'}, ('north','up')),
            box((0,13,4), (16,15,16), {'up':'deck', 'down':('deck_lining',[0,16,16,4])})]
    corner = [north, west, west_foot,
              box((0,13,0), (16,16,4), {'up':'deck', 'north':rim_top, 'west':('wall',[0,0,4,3]), 'south':'lining', 'down':'lining'},
                  ('north','west','up')),
              box((0,13,4), (4,16,16), {'up':'deck', 'west':('wall',[4,0,16,3]), 'east':'lining', 'down':'lining'}, ('west','up')),
              box((4,13,4), (16,15,16), {'up':'deck', 'down':('deck_lining',[4,16,16,4])})]
    for part, elements in (('side', side), ('corner', corner)):
        with Image.open(T / 'stainless.png') as steel, Image.open(T / f'fan_deck_{part}.png') as deck:
            lining = steel.convert('RGBA')
            lining.putalpha(deck.getchannel('A'))
            lining.save(P / f'fan_deck_lining_{part}.png')
        textures = {'wall': C+'fan_shroud_wall', 'lining': C+'stainless', 'deck': C+f'fan_deck_{part}',
                    'deck_lining': F+f'fan_deck_lining_{part}', 'particle': C+'fan_shroud_wall'}
        write(A / f'models/block/cooling_fan_shroud/{part}.json', model(textures, elements, render_type='minecraft:cutout'))


if __name__ == '__main__':
    textures()
    radiators()
    fan()
    shroud()
    print('Generated fin-fan radiator, fan and shroud textures and models')
