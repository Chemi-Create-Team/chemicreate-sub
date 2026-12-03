#!/usr/bin/env python3
"""Draw the smart control pipe and the instrument panel: block models, moving-part partials and 16x16 textures, in Create's brass palette.

Valve models are authored with the actuator on +Y and the pipe along X, then turned for the other axes. Panel models face north;
the front face is 16x16 pixels (x from the viewer's left, y up) and follows InstrumentPanelBlock: an upright plane 4 px deep on the
wall (PLATE) or 12 px deep as a floor cabinet (CABINET), always on the side away from the viewer. Partials are authored on the wall
frame with their pivot at (8, 8, 8) and the face plane at z = 8, so the renderers only translate, turn and scale them.
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw
from generate_flow_regulator_assets import DIRECTIONS, FACES, write

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
TEXTURES = ASSETS / 'textures/block/instrument'
MODELS = ASSETS / 'models/block/instrument'
NS = 'create_refinery_n_reactors:'
PARTS = NS + 'block/instrument/parts'
GOLD, CASING = 'create:block/brass_block', 'create:block/brass_casing'
PLATE, CABINET = 4, 12

# Create's brass_casing / brass_block pixels: bright chamfer, body, edge, dark rim and the dark inner well.
BRASS_HI, BRASS_LT, BRASS_MID, BRASS, BRASS_EDGE, BRASS_LO, BRASS_DK = (255, 235, 140), (247, 203, 108), (228, 183, 99), (206, 160, 90), (158, 105, 71), (114, 71, 49), (73, 47, 23)
WELL, WELL_DK = (58, 36, 17), (48, 30, 14)
PANEL, PANEL_BLOB, STEEL, STEEL_DK = (88, 86, 84), (78, 76, 75), (74, 72, 70), (38, 37, 36)
CREAM, CREAM_SH, INK = (196, 190, 166), (166, 160, 138), (38, 36, 34)
RED, BLACK, LENS = (172, 52, 44), (20, 20, 22), (214, 218, 214)
# Flat colours of the partial sheet: name -> swatch index; each swatch is 2x2 pixels of one colour.
SWATCHES = {'black': BLACK, 'red': RED, 'brass': BRASS, 'brass_hi': BRASS_HI, 'brass_lt': BRASS_LT, 'brass_mid': BRASS_MID, 'brass_edge': BRASS_EDGE, 'brass_lo': BRASS_LO,
            'brass_dk': BRASS_DK, 'steel': STEEL, 'steel_dk': STEEL_DK, 'lens': LENS, 'cream': CREAM, 'ink': INK,
            'ss_hi': (215, 222, 230), 'ss': (186, 194, 203), 'ss_mid': (165, 173, 183), 'ss_lo': (146, 153, 163), 'ss_dk': (112, 119, 128)}

# Minecraft's default texture axes (u, v) of each cuboid face.
AXES = {'up': ((1, 0, 0), (0, 0, 1)), 'down': ((1, 0, 0), (0, 0, -1)), 'north': ((-1, 0, 0), (0, -1, 0)),
        'south': ((1, 0, 0), (0, -1, 0)), 'west': ((0, 0, 1), (0, -1, 0)), 'east': ((0, 0, -1), (0, -1, 0))}
ALL = tuple(DIRECTIONS)


def flat(name):
    index = list(SWATCHES).index(name)
    x, y = index % 8 * 2, index // 8 * 2
    return [x + .5, y + .5, x + 1.5, y + 1.5]


def box(start, end, texture, uv=None, faces=ALL, name=None):
    """A cuboid; `texture` and `uv` are one value or a dict by face, `uv` None leaves Minecraft's automatic mapping."""
    part = {'from': list(start), 'to': list(end), 'faces': {}}
    if name:
        part['name'] = name
    for face in faces:
        entry = {'texture': texture[face] if isinstance(texture, dict) else texture}
        window = uv[face] if isinstance(uv, dict) and face in uv else None if isinstance(uv, dict) else uv
        if window is not None:
            entry['uv'] = list(window)
        part['faces'][face] = entry
    return part


def swatch(start, end, colour, faces=ALL, name=None):
    return box(start, end, '#parts', flat(colour), faces, name)


def turn(elements, rotate):
    """Turn a model about the block centre by an axis permutation, rotating each face's texture with it."""
    def point(position):
        return [round(value + 8, 5) for value in rotate(*(value - 8 for value in position))]

    parts = []
    for original in elements:
        part = json.loads(json.dumps(original))
        first, last = point(part['from']), point(part['to'])
        part['from'] = [min(a, b) for a, b in zip(first, last)]
        part['to'] = [max(a, b) for a, b in zip(first, last)]
        faces = {}
        for face, value in part['faces'].items():
            target = FACES[rotate(*DIRECTIONS[face])]
            u, v = (rotate(*axis) for axis in AXES[face])
            new_u, new_v = AXES[target]
            neg = lambda a: tuple(-c for c in a)
            for turns, pair in enumerate(((new_u, new_v), (new_v, neg(new_u)), (neg(new_u), neg(new_v)), (neg(new_v), new_u))):
                if pair == (u, v):
                    break
            value = dict(value)
            if turns:
                value['rotation'] = turns * 90
            faces[target] = value
        part['faces'] = faces
        parts.append(part)
    return parts


def model(textures, elements):
    return {'parent': 'block/block', 'textures': textures | {'parts': PARTS}, 'elements': elements}

# ---------------------------------------------------------------- textures

def canvas():
    image = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    return image, ImageDraw.Draw(image)




BRASS_TONES = ((255, 235, 140), (251, 220, 125), (247, 203, 108), (238, 193, 104), (228, 183, 99), (215, 170, 94), (206, 160, 90), (199, 151, 88),
               (191, 142, 85), (175, 121, 79), (158, 105, 71), (114, 71, 49))
CAST_TONES = ((215, 222, 230), (186, 194, 203), (165, 173, 183), (146, 153, 163), (112, 119, 128), (88, 94, 102))


def grain(u, v, seed):
    """A fixed speckle of -1, 0 or +1 tone steps, so cast and pressed surfaces are not one flat colour."""
    h = (u * 73856093 ^ v * 19349663 ^ seed * 83492791) % 7
    return -1 if h == 0 else 1 if h == 1 else 0


def tone(tones, index, u, v, seed):
    return tones[max(0, min(len(tones) - 1, round(index) + grain(u, v, seed)))]


def valve_diaphragm():
    """The pressed brass actuator dishes (Create's brass_block palette): the 12x12 top (u, v 0..11, x 2..14 of the model) lit from the north-west and darkening
    to the rim, with a ring where the dome rises; u 12..15 v 0..3 the lower dish top, v 4..7 the undersides; side strips v 12..13 the upper dish and dome,
    v 14..15 the lower dish."""
    image = Image.new('RGBA', (16, 16))
    for v in range(12):
        for u in range(12):
            r = math.hypot(u + .5 - 6, v + .5 - 6) / 6
            index = 5 + 2.5 * (u + v - 11) / 11 + (3 if r > .8 else 0) + (2 if .7 < r <= .8 else 0) - (2 if r < .3 else 0)
            image.putpixel((u, v), tone(BRASS_TONES, index, u, v, 1))
    for v in range(8):
        for u in range(12, 16):
            image.putpixel((u, v), tone(BRASS_TONES, 6 if v < 4 else 10, u, v, 2))
    for v, index in ((12, 4), (13, 6), (14, 6), (15, 9)):
        for u in range(16):
            image.putpixel((u, v), tone(BRASS_TONES, index, u, v, 3))
    return image


def valve_yoke():
    """Cast stainless for the bonnet and yoke (u, v 0..11, lighter at the top); u 12..13 v 0..2 the brass travel scale with ink ticks; u 12..15 v 4..7 the
    positioner face: a name plate on the left and two round gauges stacked on the right."""
    image = Image.new('RGBA', (16, 16))
    for v in range(16):
        for u in range(16):
            image.putpixel((u, v), tone(CAST_TONES, 1 + v / 8, u, v, 4))
    for v in range(3):
        image.putpixel((12, v), INK if v != 1 else BRASS_EDGE)
        image.putpixel((13, v), BRASS_LT if v != 1 else BRASS)
    # Each gauge is a 2x2 cream dial with one ink needle pixel; the plate is a lighter strip in a dark frame.
    for v, row in enumerate(('dccc', 'pcci', 'pccc', 'dcic')):
        for u, pixel in enumerate(row):
            image.putpixel((12 + u, 4 + v), {'d': CAST_TONES[4], 'p': CAST_TONES[0], 'c': CREAM, 'i': INK}[pixel])
    return image


COPPER_TONES = ((227, 130, 108), (214, 123, 91), (194, 107, 76), (178, 98, 71), (154, 80, 56))


def valve_trim():
    """The small metal parts, two texels a pixel so a 1 px part still shows a lit and a shaded side: u 0..1 the polished stem (lit and shaded column, v along
    it), u 2..3 v 0..1 its ends; u 4..6 the brass stem connector (v 0..1 its sides, a dark clamp bolt in the middle; v 4..6 its top); u 8..9 v 0..1 a domed
    brass rivet; u 10..11 v 0..1 a stainless nut; u 12..13 v 0..3 the copper air line; u 8..15 v 4..7 the dark groove between the dishes."""
    image = Image.new('RGBA', (16, 16))
    for v in range(16):
        image.putpixel((0, v), tone(CAST_TONES, 0, 0, v, 6))
        image.putpixel((1, v), tone(CAST_TONES, 3, 1, v, 6))
    for u, v, index in ((2, 0, 1), (3, 0, 2), (2, 1, 2), (3, 1, 3)):
        image.putpixel((u, v), CAST_TONES[index])
    for u in range(4, 7):
        image.putpixel((u, 0), BRASS_TONES[1 + u % 2])
        image.putpixel((u, 1), BRASS_TONES[11 if u == 5 else 7])
        for v in range(4, 7):
            image.putpixel((u, v), BRASS_TONES[2 + (u - 4) + (v - 4)])
    for (u, v), index in {(8, 0): 1, (9, 0): 4, (8, 1): 5, (9, 1): 9}.items():
        image.putpixel((u, v), BRASS_TONES[index])
    for (u, v), index in {(10, 0): 0, (11, 0): 2, (10, 1): 2, (11, 1): 4}.items():
        image.putpixel((u, v), CAST_TONES[index])
    for v in range(4):
        image.putpixel((12, v), tone(COPPER_TONES, 1, 12, v, 7))
        image.putpixel((13, v), tone(COPPER_TONES, 3, 13, v, 7))
    for v in range(4, 8):
        for u in range(8, 16):
            image.putpixel((u, v), tone(BRASS_TONES, 10.6, u, v, 8))
    return image


def valve_body():
    """The cast globe body (speckled stainless, u, v 0..15) with the flow arrow cast in at u 10..14, v 9..13, pointing to +u."""
    image = Image.new('RGBA', (16, 16))
    for v in range(16):
        for u in range(16):
            image.putpixel((u, v), tone(CAST_TONES, 2 + v / 10, u, v, 5))
    for v, row in enumerate(('..#..', '...#.', '#####', '...#.', '..#..')):
        for u, pixel in enumerate(row):
            if pixel == '#':
                image.putpixel((10 + u, 9 + v), CAST_TONES[5])
    return image


def parts_sheet():
    image, d = canvas()
    for index, colour in enumerate(SWATCHES.values()):
        x, y = index % 8 * 2, index // 8 * 2
        d.rectangle((x, y, x + 1, y + 1), fill=colour)
    return image


def panel_face(left_open, right_open):
    """The 16x16 front: a dark grey steel board with brass rails. A side that joins a neighbour has no rail, so a row of panels reads as one board."""
    image, d = canvas()
    for y in range(16):
        for x in range(16):
            d.point((x, y), fill=PANEL_BLOB if (x // 2 + y // 2 * 3) % 5 == 0 else PANEL)
    d.line((1, 1, 14, 1), fill=BRASS_HI)
    d.line((1, 14, 14, 14), fill=BRASS_LO)
    if left_open:
        d.line((1, 2, 1, 13), fill=BRASS_LT)
    if right_open:
        d.line((14, 2, 14, 13), fill=BRASS_EDGE)
    d.line((0, 0, 15, 0), fill=BRASS_MID)
    d.line((0, 15, 15, 15), fill=BRASS_EDGE)
    if left_open:
        d.line((0, 1, 0, 14), fill=BRASS)
    if right_open:
        d.line((15, 1, 15, 14), fill=BRASS_LO)
    # Meter at (8, 10) from the bottom: an 8 px dial in a brass bezel; the centre is the corner between pixels (8, 6).
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + .5 - 8, y + .5 - 6)
            if r <= 4:
                d.point((x, y), fill=CREAM_SH if x + y > 14 and r > 3.2 else CREAM)
            elif r <= 5.2:
                d.point((x, y), fill=BRASS_DK)
    for step in range(0, 21, 5):
        angle = math.radians(-120 + 12 * step)
        for r in (2.8, 3.4):
            d.point((math.floor(8 + r * math.sin(angle)), math.floor(6 - r * math.cos(angle))), fill=INK)
    # The AUTO/MANUAL toggle (8, 3) sits on a brass plate; the lamp (13, 14) in a brass bezel.
    d.rectangle((6, 11, 9, 14), fill=STEEL_DK)
    d.rectangle((11, 0, 14, 3), fill=STEEL_DK)
    return image


# ---------------------------------------------------------------- smart control pipe

PIPE_TEXTURE = NS + 'block/transport/stainless_steel_pipes'
TRIM = NS + 'block/instrument/valve_trim'
# Create's pipe sprite (32x32, uv in sixteenths of it): the 8 px tube strip and the 10x10 rim with its 2 px wall, as in create:block/fluid_pipe/connection and rim.
TUBE_UV = {'north': ([0, 0, 4, 8], 90), 'south': ([0, 8, 4, 0], 90), 'up': ([0, 8, 4, 0], 90), 'down': ([0, 0, 4, 8], 270)}
RIM_UV = {'east': {'north': ([9.5, 16, 10.5, 11], 0), 'east': ([11, 11, 16, 16], 0), 'south': ([10.5, 11, 9.5, 16], 0), 'west': ([11, 11, 16, 16], 0),
                   'up': ([9.5, 16, 10.5, 11], 180), 'down': ([10.5, 11, 9.5, 16], 0)},
          'west': {'north': ([10.5, 11, 9.5, 16], 0), 'east': ([11, 11, 16, 16], 0), 'south': ([9.5, 16, 10.5, 11], 0), 'west': ([11, 11, 16, 16], 0),
                   'up': ([10.5, 11, 9.5, 16], 180), 'down': ([9.5, 16, 10.5, 11], 0)}}


def pipe_faces(uv):
    faces = {}
    for name, (window, rotation) in uv.items():
        faces[name] = {'texture': '#pipe', 'uv': window} | ({'rotation': rotation} if rotation else {})
    return faces


SIDES = ('north', 'south', 'west', 'east')


def trim(start, end, sides, ends, name):
    """A small part in the trim texture: `sides` is the window on its four sides (v along Y), `ends` on its top and bottom."""
    return box(start, end, '#trim', {face: ends if face in ('up', 'down') else sides for face in ALL}, name=name)


def cast(start, end, name, texture='#yoke', uv=None):
    """A cuboid in a speckled texture: each face gets a window of its own size from u, v 0..11, so the grain keeps its pixel size; `uv` overrides faces."""
    size = [b - a for a, b in zip(start, end)]
    spans = {'north': (0, 1), 'south': (0, 1), 'west': (2, 1), 'east': (2, 1), 'up': (0, 2), 'down': (0, 2)}
    windows = {face: [0, 0, min(12, size[i]), min(12, size[j])] for face, (i, j) in spans.items()} | (uv or {})
    return box(start, end, texture, windows, name=name)


NUT, RIVET = ([10, 1, 12, 2], [10, 0, 12, 2]), ([8, 0, 10, 2], [8, 0, 10, 2])


def nut(x, y, z, name, size=.8, height=.6):
    return trim((x - size / 2, y, z - size / 2), (x + size / 2, y + height, z + size / 2), *NUT, name)


def rivet(centre, normal, name):
    """A 1 px brass rivet head standing .5 px proud of a face: `centre` is the point on the face, `normal` the face's outward axis (index, sign)."""
    axis, sign = normal
    start = [c - .5 for c in centre]
    end = [c + .5 for c in centre]
    start[axis], end[axis] = sorted((centre[axis], centre[axis] + sign * .5))
    return trim(start, end, *RIVET, name)


def dish(half, chamfer, lo, hi, side_rows, name):
    """An octagonal brass dish about the block centre, `half` px to each flat side with the corners cut by `chamfer`, standing lo..hi: three boxes that do not
    overlap, their tops windowed into the shared 12x12 top (so the shading runs across them) and their sides into the strip rows `side_rows`."""
    inner = half - chamfer
    parts = []
    for index, (x0, x1, z0, z1) in enumerate(((-half, half, -inner, inner), (-inner, inner, inner, half), (-inner, inner, -half, -inner))):
        start, end = (8 + x0, lo, 8 + z0), (8 + x1, hi, 8 + z1)
        top = [start[0] - 2, start[2] - 2, end[0] - 2, end[2] - 2]
        sides = {face: [8 - w / 2, side_rows[0], 8 + w / 2, side_rows[1]] for face, w in (('north', x1 - x0), ('south', x1 - x0), ('west', z1 - z0), ('east', z1 - z0))}
        parts.append(box(start, end, '#diaphragm', {'up': top, 'down': [12, 4, 16, 8]} | sides, name=f'{name}{index}'))
    return parts


def stem_elements():
    """Authored at opening 0 (fully down, the spring-closed position) in the pipe-along-X frame; the renderer lifts it by STEM_TRAVEL (2 px) as the diaphragm rises.
    A 2 px stem from inside the bonnet into the dishes, so it never shows an end, and a brass connector whose pointer runs over the travel scale."""
    return [trim((7, 12, 7), (9, 20, 9), [0, 0, 2, 8], [2, 0, 4, 2], 'Stem'), trim((6.6, 15.25, 6.6), (9.4, 16, 9.4), [4, 0, 7, 2], [4, 4, 7, 7], 'Connector'),
            trim((9.4, 15.45, 6.3), (10.6, 15.8, 6.6), [4, 0, 5, 1], [4, 4, 5, 5], 'Pointer')]


def valve_elements():
    """Pipe along X, actuator on +Y; the stainless tube and rims are Create's pipe cross-section in the stainless sprite, so a stainless pipe joins it without a seam.
    Between two riveted flange plates a cast globe body bulges to the sides and rounds underneath, with a flow arrow toward +X. On its bonnet stands an open
    U yoke (two posts and two beams) round the moving stem with a brass travel scale, then two stacked octagonal brass dishes split by a dark groove, the upper
    one domed and the lower one riveted all round. A positioner with two gauges hangs on the yoke and feeds the lower dish through a 1 px copper line."""
    textures = {'pipe': PIPE_TEXTURE, 'body': NS + 'block/instrument/valve_body', 'diaphragm': NS + 'block/instrument/valve_diaphragm',
                'yoke': NS + 'block/instrument/valve_yoke', 'trim': TRIM}
    tube = {'from': [0, 4, 4], 'to': [16, 12, 12], 'name': 'Pipe', 'faces': pipe_faces(TUBE_UV)}
    rim_left = {'from': [0, 3, 3], 'to': [2, 13, 13], 'name': 'RimLeft', 'faces': pipe_faces(RIM_UV['west'])}
    rim_right = {'from': [14, 3, 3], 'to': [16, 13, 13], 'name': 'RimRight', 'faces': pipe_faces(RIM_UV['east'])}
    arrow = [10, 8, 15, 15]
    body = [cast((4.5, 3.5, 3), (11.5, 12.5, 13), 'Body', '#body'),
            cast((5.5, 4.5, 2), (10.5, 11.5, 14), 'BodyBulge', '#body', {'south': arrow, 'north': [arrow[2], arrow[1], arrow[0], arrow[3]]}),
            cast((5.5, 2.5, 4), (10.5, 3.5, 12), 'BodyBottom', '#body')]
    flanges = []
    for x0, x1, face, sign in ((3, 4.5, 'Left', -1), (11.5, 13, 'Right', 1)):
        flanges.append(cast((x0, 2.5, 2.5), (x1, 13.5, 13.5), 'Flange' + face))
        flanges += [rivet((x0 if sign < 0 else x1, y, z), (0, sign), f'FlangeRivet{face}{i}') for i, (y, z) in enumerate(((3.5, 3.5), (3.5, 12.5), (12.5, 3.5), (12.5, 12.5)))]
    bonnet = [cast((5, 12.5, 5), (11, 13.5, 11), 'Bonnet'), cast((6, 13.5, 6), (10, 14, 10), 'BonnetNeck'),
              *(nut(x, 13.5, z, f'BonnetNut{i}') for i, (x, z) in enumerate(((5.5, 5.5), (10.5, 5.5), (5.5, 10.5), (10.5, 10.5))))]
    yoke = [cast((4.5, 14, 6.5), (11.5, 15, 9.5), 'YokeBottom'), cast((4.5, 18, 6.5), (11.5, 19, 9.5), 'YokeTop'),
            cast((4.5, 15, 7), (6, 18, 9), 'YokeLeft'), cast((10, 15, 7), (11.5, 18, 9), 'YokeRight'),
            trim((6.6, 15, 6.6), (9.4, 15.25, 9.4), *NUT, 'PackingNut'),
            cast((10, 15, 6.6), (11.5, 18, 7), 'Scale', uv={'north': [12, 0, 13.5, 3]})]
    # Rivets round the lower dish: two on each flat side and one on each cut corner.
    rivets = [rivet((8 + o, 20, 8 + s * 6), (2, s), f'DishRivetZ{i}') for i, (o, s) in enumerate((o, s) for o in (-2, 2) for s in (-1, 1))]
    rivets += [rivet((8 + s * 6, 20, 8 + o), (0, s), f'DishRivetX{i}') for i, (o, s) in enumerate((o, s) for o in (-2, 2) for s in (-1, 1))]
    rivets += [trim((8 + a * 5 - .5, 19.5, 8 + b * 5 - .5), (8 + a * 5 + .5, 20.5, 8 + b * 5 + .5), *RIVET, f'DishRivetC{i}')
               for i, (a, b) in enumerate((a, b) for a in (-1, 1) for b in (-1, 1))]
    actuator = (dish(6, 2, 19, 21, (14, 16), 'LowerDish') + [trim(p['from'], p['to'], [8, 4, 16, 5], [8, 4, 16, 8], 'Groove' + p['name'][-1])
                                                            for p in dish(5.5, 1.8, 21, 22, (14, 15), 'g')]
                + dish(6, 2, 22, 23.5, (12, 13.5), 'UpperDish') + dish(4.5, 1.5, 23.5, 24.5, (13, 14), 'Dome') + dish(2.5, 1, 24.5, 25, (13, 13.5), 'DomeCap') + rivets)
    positioner = [cast((11.5, 15, 5), (15.5, 19, 8), 'Positioner', uv={'north': [12, 4, 16, 8]}),
                  trim((14.5, 19, 6), (15.5, 20.5, 7), [12, 0, 14, 3], [12, 0, 14, 1], 'AirLineUp'),
                  trim((14, 19.5, 6), (14.5, 20.5, 7), [12, 0, 14, 2], [12, 0, 14, 1], 'AirLineIn')]
    return textures, [tube, rim_left, rim_right] + body + flanges + bonnet + yoke + actuator + positioner


def shape_elements():
    """Selection and collision boxes in the same frame: every model element but the nuts, rivets, fittings and scale."""
    return [box(part['from'], part['to'], '#parts', None, ALL) for part in valve_elements()[1] if math.prod(b - a for a, b in zip(part['from'], part['to'])) >= 4]


VALVE_LAYOUTS = {
    'x': lambda x, y, z: (x, y, z),
    'y': lambda x, y, z: (-z, x, -y),
    'z': lambda x, y, z: (z, y, -x),
}


def generate_valve():
    textures, elements = valve_elements()
    shape_path = ASSETS / 'heating_shapes.json'
    shapes = json.loads(shape_path.read_text())
    variants = {}
    for axis, rotate in VALVE_LAYOUTS.items():
        write(MODELS / f'smart_control_pipe_{axis}.json', model(textures | {'particle': textures['body']}, turn(elements, rotate)))
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in turn(shape_elements(), rotate)]
        variants[f'axis={axis}'] = {'model': NS + f'block/instrument/smart_control_pipe_{axis}'}
    write(MODELS / 'valve_stem.json', model({'particle': TRIM, 'trim': TRIM}, stem_elements()))
    write(shape_path, shapes)
    write(ASSETS / 'blockstates/smart_control_pipe.json', {'variants': variants})
    write(ASSETS / 'models/item/smart_control_pipe.json', {'parent': NS + 'block/instrument/smart_control_pipe_x'})


# ---------------------------------------------------------------- instrument panel

VARIANTS = {'': (False, False), '_left': (True, False), '_right': (False, True), '_both': (True, True)}  # (left, right) joined


def surface(z0, u0, v0, u1, v1, low, high, colour, name=None):
    """A cuboid on the front face (plane z = z0): face pixels u0..u1 from the viewer's left, v0..v1 from the bottom, standing low..high px off it."""
    return swatch((16 - u1, v0, z0 - high), (16 - u0, v1, z0 - low), colour, name=name)


def controls(z0):
    """Static parts of the controls: the meter bezel, dial hub, the toggle plate with its slot and the lamp bezel."""
    return [surface(z0, 4, 14, 12, 15, 0, .75, 'brass_lt', 'MeterBezelTop'), surface(z0, 4, 5, 12, 6, 0, .75, 'brass_lt', 'MeterBezelBottom'),
            surface(z0, 3, 6, 4, 14, 0, .75, 'brass_lt', 'MeterBezelLeft'), surface(z0, 12, 6, 13, 14, 0, .75, 'brass_lt', 'MeterBezelRight'),
            surface(z0, 7, 9, 9, 11, 0, 1, 'brass_hi', 'DialHub'),
            surface(z0, 6, 1, 10, 5, 0, .25, 'brass', 'TogglePlate'), surface(z0, 7, 1.5, 9, 4.5, .25, .35, 'steel_dk', 'ToggleSlot'),
            surface(z0, 11, 12, 15, 16, 0, .75, 'brass', 'LampBezel')]


def rails(z0, left_joined, right_joined):
    """Top and bottom rails run the whole board; a side rail shows only on a side with no neighbour."""
    def strip(start, end, window, faces, name):
        return box(start, end, '#face', {face: window for face in faces}, faces, name)

    def face(u0, v0, u1, v1):
        return [u0, 16 - v1, u1, 16 - v0]

    out = [strip((0, 15, z0 - .5), (16, 16, z0), face(0, 15, 16, 16), ('north', 'up'), 'RailTop'),
           strip((0, 0, z0 - .5), (16, 1, z0), face(0, 0, 16, 1), ('north', 'down'), 'RailBottom')]
    if not left_joined:
        out.append(strip((15, 1, z0 - .5), (16, 15, z0), face(0, 1, 1, 15), ('north', 'east'), 'RailLeft'))
    if not right_joined:
        out.append(strip((0, 1, z0 - .5), (1, 15, z0), face(15, 1, 16, 15), ('north', 'west'), 'RailRight'))
    return out


def panel(floor, left_joined, right_joined):
    """A brass-casing box whose front plane is z0: 4 px deep against the wall, or the 12 px deep floor cabinet; no south face on the wall."""
    z0 = 16 - (CABINET if floor else PLATE)
    sides = {'east': not left_joined, 'west': not right_joined, 'south': floor}
    body = box((0, 0, z0), (16, 16, 16), {f: '#casing' for f in ALL} | {'north': '#face'}, {'north': [0, 0, 16, 16]}, [f for f in ALL if sides.get(f, True)], 'Body')
    return [body] + rails(z0, left_joined, right_joined) + controls(z0)


def panel_models():
    textures = {'casing': CASING, 'particle': CASING}
    variants = {}
    for kind in ('floor', 'wall'):
        for suffix, (left, right) in VARIANTS.items():
            write(MODELS / f'instrument_panel_{kind}{suffix}.json', model(textures | {'face': NS + 'block/instrument/panel_face' + suffix}, panel(kind == 'floor', left, right)))
    for attach in ('floor', 'wall'):
        for facing, turns in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
            for left in (False, True):
                for right in (False, True):
                    suffix = {(False, False): '', (True, False): '_left', (False, True): '_right', (True, True): '_both'}[(left, right)]
                    entry = {'model': NS + f'block/instrument/instrument_panel_{attach}{suffix}'}
                    if turns:
                        entry['y'] = turns
                    variants[f'attach={attach},facing={facing},left={str(left).lower()},right={str(right).lower()}'] = entry
    write(ASSETS / 'blockstates/instrument_panel.json', {'variants': variants})
    write(ASSETS / 'models/item/instrument_panel.json', {'parent': NS + 'block/instrument/instrument_panel_floor'})


def moving_parts():
    """Partials on the wall frame: pivot (8, 8, 8), face plane z = 8, standing out toward -z."""
    def bar(width, start, end, low, high, colour, name):
        return swatch((8 - width / 2, 8 + start, 8 - high), (8 + width / 2, 8 + end, 8 - low), colour, name=name)

    lever = [swatch((7.6, 7.6, 6.2), (8.4, 8.4, 8), 'brass_lt', name='LeverShaft'), swatch((7.2, 7.2, 5.4), (8.8, 8.8, 6.2), 'brass_hi', name='LeverBall')]
    lens = [swatch((6.5, 6.5, 7.1), (9.5, 9.5, 8), 'lens', name='Lens')]
    return {'needle_black': [bar(1, 0, 1, .5, .9, 'black', 'NeedleBlack')], 'needle_red': [bar(1, 0, 1, .2, .5, 'red', 'NeedleRed')],
            'toggle_lever': lever, 'lamp_lens': lens}


def generate_panel():
    panel_models()
    for name, elements in moving_parts().items():
        write(MODELS / f'{name}.json', model({'particle': PARTS}, elements))


def generate_textures():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    images = {'valve_body': valve_body(), 'valve_diaphragm': valve_diaphragm(), 'valve_yoke': valve_yoke(), 'valve_trim': valve_trim(), 'parts': parts_sheet()}
    for suffix, (left, right) in VARIANTS.items():
        images['panel_face' + suffix] = panel_face(not left, not right)
    for name, image in images.items():
        image.save(TEXTURES / f'{name}.png')


if __name__ == '__main__':
    generate_textures()
    generate_valve()
    generate_panel()
