#!/usr/bin/env python3
"""Draw the smart control pipe and the instrument panel: block models, moving-part partials and 16x16 textures, in Create's brass palette.

Valve models are authored with the actuator on +Y and the pipe along X, then turned for the other axes. Panel models face north;
the front face is 16x16 pixels (x from the viewer's left, y up) and follows InstrumentPanelBlock: an upright plane 4 px deep on the
wall (PLATE) or 12 px deep as a floor cabinet (CABINET), always on the side away from the viewer. Partials are authored on the wall
frame with their pivot at (8, 8, 8) and the face plane at z = 8, so the renderers only translate, turn and scale them.
"""
import json
import math
import random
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
FINE = 2  # texels a pixel for the linkage, clamp and positioner internals (32x)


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




# Valve palettes laid out like Create's smart chute brass (chute_smart / chute_smart_top), the same on every edge so no side looks different:
# (corner, border, highlight, highlight2, inner ring, fill, thin). Brass takes only the chute's lighter colours (its dark browns read too heavy at this size);
# stainless and sage-grey follow the same layout.
BRASS_RAMP = ((191, 142, 85), (206, 160, 90), (255, 235, 140), (251, 220, 125), (228, 183, 99), (238, 193, 104), (247, 203, 108))
CAST = ((96, 102, 111), (124, 131, 141), (222, 228, 235), (212, 219, 226), (160, 168, 178), (186, 194, 203), (196, 203, 211))
SAGE = ((84, 90, 80), (108, 116, 103), (200, 208, 190), (190, 198, 180), (140, 149, 133), (166, 175, 157), (176, 185, 167))
# Create's andesite alloy / axis greys in the same (corner, border, highlight, highlight2, inner ring, fill, thin) layout.
ANDESITE = ((76, 79, 76), (90, 93, 90), (150, 156, 152), (140, 146, 142), (105, 110, 105), (121, 126, 123), (130, 135, 132))
PALETTES = {'andesite': ANDESITE, 'cast': CAST, 'sage': SAGE, 'brass': BRASS_RAMP}
# chute_smart's brass from light to dark.
CHUTE = ((255, 235, 140), (251, 220, 125), (247, 203, 108), (238, 193, 104), (228, 183, 99), (215, 170, 94), (206, 160, 90), (191, 142, 85), (175, 121, 79),
         (158, 105, 71), (114, 71, 49))
ATLAS_SIZE = 256  # texels; uv units are sixteenths of it, so a face of w px takes w texels (16x, like every block texture), or w x density for fine parts


def ring_colour(tones, depth, u, v):
    """The colour `depth` px in from a face's outline: the dark border, the bright highlight ring, the darker inner ring, then the fill."""
    corner, border, high, high2, inner, fill, thin = tones
    return border if depth == 0 else (high, high2)[(u + v) % 2] if depth == 1 else inner if depth == 2 else fill


def bevel(tones, face, w, h):
    """A face framed like Create's brass: a dark border with darker corners, a bright ring inside it, a darker ring, then the fill; symmetric, so the part
    looks the same from every side. Faces 1 or 2 px across step between tones along their length, with dark ends."""
    corner, *_, thin = tones
    if min(w, h) <= 2:
        # Along a thin part the tone steps between the fill and the highlights like the chute's edge rows, with dark ends where it turns a corner.
        border, high2 = tones[1], tones[3]
        along = lambda i, n: border if n >= 3 and i in (0, n - 1) else (thin, high2, thin, tones[5])[i % 4]
        return [[along(u, w) if w >= h else along(v, h) for u in range(w)] for v in range(h)]
    grid = []
    for v in range(h):
        row = []
        for u in range(w):
            depth = min(u, v, w - 1 - u, h - 1 - v)
            row.append(corner if depth == 0 and (u in (0, w - 1)) and (v in (0, h - 1)) else ring_colour(tones, depth, u, v))
        grid.append(row)
    return grid


def grain(colour, noise):
    """Vanilla-style speckle: most texels as painted, some a shade lighter or darker."""
    factor = noise.choice((.92, .96, 1, 1, 1, 1.04, 1.07))
    return tuple(min(255, round(c * factor)) for c in colour)


class Atlas:
    """Collects the valve's faces, packs each into its own texel rectangle at one texel a model pixel, paints it and gives back its uv."""
    def __init__(self):
        self.faces = []

    def face(self, painter, w, h, density=1):
        """A face w x h px painted at `density` texels a pixel (2 = 32x, 4 = 64x) for fine parts."""
        entry = {'texture': '#atlas'}
        self.faces.append((entry, painter, w * density, h * density))
        return entry

    def bake(self):
        image = Image.new('RGBA', (ATLAS_SIZE, ATLAS_SIZE))
        noise = random.Random(7)  # fixed seed: the same speckle every run
        x = y = row = 0
        for entry, painter, w, h in sorted(self.faces, key=lambda item: -math.ceil(item[3] - 1e-6)):
            tw, th = max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))
            if x + tw > ATLAS_SIZE:
                x, y, row = 0, y + row + 1, 0
            assert y + th <= ATLAS_SIZE, 'valve atlas full'
            for v, line in enumerate(painter(tw, th)):
                for u, colour in enumerate(line):
                    image.putpixel((x + u, y + v), grain(colour, noise) + (255,))
            entry['uv'] = [round(c * 16 / ATLAS_SIZE, 5) for c in (x, y, x + max(w, .01), y + max(h, .01))]
            x, row = x + tw + 1, max(row, th)
        return image


FACE_SIZE = {'north': (0, 1), 'south': (0, 1), 'west': (2, 1), 'east': (2, 1), 'up': (0, 2), 'down': (0, 2)}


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
ATLAS = NS + 'block/instrument/valve_atlas'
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


def part(atlas, start, end, material, name, paint=None, density=1):
    """A cuboid whose every face gets its own atlas rectangle; `material` is a palette name, `paint` maps a face to a painter (w, h) -> rows for special faces."""
    size = [b - a for a, b in zip(start, end)]
    faces = {}
    for face, (i, j) in FACE_SIZE.items():
        painter = (paint or {}).get(face) or (lambda w, h, face=face: bevel(PALETTES[material], face, w, h))
        faces[face] = atlas.face(painter, size[i], size[j], density)
    return {'from': list(start), 'to': list(end), 'name': name, 'faces': faces}


# Create's copper pipe (textures/block/pipes.png, its bright middle columns) and brass casing (brass_casing.png), pixel for pixel.
COPPER = ((0xd6, 0x7b, 0x5b), (0xe3, 0x82, 0x6c), (0xd6, 0x7b, 0x5b), (0xc8, 0x74, 0x56), (0xe3, 0x82, 0x6c), (0xc2, 0x6b, 0x4c))
BRASS_CASING = [[tuple(bytes.fromhex(c)) for c in row.split()] for row in (
    '724731 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 9e6947 592424',
    '9e6947 cea05a f7cb6c ffeb8c ffeb8c ffeb8c ffeb8c ffeb8c ffeb8c ffeb8c ffeb8c f7cb6c ffeb8c f7cb6c cea05a 724731',
    '9e6947 f7cb6c 301e0e 301e0e 3a2411 301e0e 3a2411 3a2411 3a2411 3a2411 301e0e 3a2411 301e0e 301e0e ffeb8c 724731',
    '9e6947 ffeb8c 301e0e 4f3218 53381a 53381a 5a3e1e 5a3e1e 4f3118 53381a 53381a 4f3118 4f3118 301e0e f7cb6c 724731',
    '9e6947 ffeb8c 3a2411 4f3218 492f17 4f3218 492f17 492f17 442b15 442b15 442b15 492f17 492f17 3a2411 f7cb6c 724731',
    '9e6947 ffeb8c 301e0e 301e0e 3a2411 301e0e 3a2411 3a2411 3a2411 3a2411 301e0e 3a2411 301e0e 301e0e e4b763 724731',
    '9e6947 ffeb8c 3a2411 53381a 53381a 5a3e1e 53381a 53381a 53381a 53381a 5a3e1e 5a3e1e 4f3218 3a2411 f7cb6c 724731',
    '9e6947 ffeb8c 3a2411 492f17 492f17 492f17 442b15 442b15 492f17 442b15 442b15 492f17 492f17 3a2411 e4b763 724731',
    '9e6947 ffeb8c 3a2411 492f17 442b15 492f17 492f17 492f17 492f17 492f17 492f17 442b15 442b15 3a2411 e4b763 724731',
    '9e6947 ffeb8c 3a2411 4f3218 4f3218 4f3218 442b15 4f3218 4f3218 4f3218 492f17 4f3218 4f3218 3a2411 cea05a 724731',
    '9e6947 ffeb8c 291a0c 301e0e 3a2411 301e0e 3a2411 3a2411 3a2411 3a2411 301e0e 3a2411 301e0e 301e0e e4b763 724731',
    '9e6947 f7cb6c 3a2411 4f3218 53381a 5a3e1e 5a3e1e 53381a 5a3e1e 5a3e1e 53381a 5a3e1e 492f17 3a2411 cea05a 724731',
    '9e6947 ffeb8c 301e0e 442b15 492f17 492f17 492f17 492e16 442b15 442b15 492f17 492e16 4f3218 301e0e cea05a 724731',
    '9e6947 f7cb6c 301e0e 301e0e 3a2411 301e0e 3a2411 3a2411 3a2411 3a2411 301e0e 3a2411 301e0e 301e0e cea05a 724731',
    '9e6947 cea05a f7cb6c f7cb6c e4b763 f7cb6c e4b763 e4b763 cea05a e4b763 cea05a cea05a cea05a cea05a 9e6947 724731',
    '592424 724731 724731 724731 724731 724731 724731 724731 724731 724731 724731 724731 724731 724731 724731 592424')]


def copper(w, h):
    return [[COPPER[(u + v) % len(COPPER)] for u in range(w)] for v in range(h)]


def casing(w, h):
    """Create's brass casing nine-sliced onto a face: its 2 px frame round the edge, its dark middle tiled inside; a 1 or 2 px face shows the bright rim."""
    def index(n, size):
        return (1, 14)[n] if size <= 2 else 0 if n == 0 else 15 if n == size - 1 else 1 if n == 1 else 14 if n == size - 2 else 2 + (n - 2) % 12
    return [[BRASS_CASING[index(v, h)][index(u, w)] for u in range(w)] for v in range(h)]


def solid(colour):
    return lambda w, h: [[colour] * w for _ in range(h)]


def line(atlas, points, name):
    """A 1 px copper impulse line through `points` (each run along one axis), a copper elbow at every bend and a brass union nut at both ends."""
    parts = []
    for index, (a, b) in enumerate(zip(points, points[1:])):
        start = [min(p, q) - (0 if p != q else .5) for p, q in zip(a, b)]
        end = [max(p, q) + (0 if p != q else .5) for p, q in zip(a, b)]
        parts.append(part(atlas, start, end, 'cast', f'{name}Run{index}', {face: copper for face in ALL}))
    parts += [part(atlas, [c - .5 for c in p], [c + .5 for c in p], 'cast', f'{name}Elbow{index}', {face: copper for face in ALL}) for index, p in enumerate(points[1:-1])]
    return parts + [part(atlas, [c - .65 for c in p], [c + .65 for c in p], 'brass', f'{name}Nut{index}') for index, p in enumerate((points[0], points[-1]))]


def pattern(rows, colours):
    """A painter for a fixed pixel pattern, cropped or padded with its last row and column to the face."""
    return lambda w, h: [[colours[rows[min(v, len(rows) - 1)][min(u, len(rows[0]) - 1)]] for u in range(w)] for v in range(h)]


# chute_smart's dark lower band (its rows 11-14, inner columns), below the red strip: the grey of the yoke, stem and impulse line.
CHUTE_DARK = [row.split() for row in (
    '595858 4f4f4f 4f4f4f 595858 595858 4f4f4f 4f4f4f 595858 595858 4f4f4f 595858 4f4f4f 4f4f4f 595858',
    '3f3e42 3f3e42 3f3e42 444444 444444 444444 444444 444444 444444 444444 444444 3f3e42 3f3e42 3f3e42',
    '676161 757171 676161 757171 676161 757171 757171 676161 757171 676161 757171 676161 757171 676161',
    '4f4f4f 4f4f4f 4f4f4f 595858 4f4f4f 595858 595858 4f4f4f 595858 595858 595858 4f4f4f 4f4f4f 4f4f4f')]


def chute_dark(w, h):
    """chute_smart's dark grey band tiled over a face, pixel for pixel."""
    return [[tuple(bytes.fromhex(CHUTE_DARK[v % 4][u % 14])) for u in range(w)] for v in range(h)]


# Where the link rod's stem-end pin sits at opening 0, in the X-axis frame (pixels); SmartControlPipeRenderer uses the same numbers.
CLAMP_PIN = (8, 16.85, 6.1)


def stem_elements(atlas):
    """Authored at opening 0 (fully down, the spring-closed position) in the pipe-along-X frame; the renderer lifts it by STEM_TRAVEL (2 px) as the diaphragm rises.
    The stem in the chute's dark grey; an andesite clamp gripping it from both sides with two bolts through, a lug forward (-Z) carrying the link rod's
    pin, and a brass arrow pointer reaching the travel scale."""
    x, y, z = CLAMP_PIN
    bolt = lambda bx: [part(atlas, (bx - .25, 16.6, 7.05), (bx + .25, 17.1, 7.2), 'cast', 'ClampBolt', {face: solid((0xc8, 0xcc, 0xc8)) for face in ALL}, FINE)]
    arrow = part(atlas, (10.05, y - .2, 6.95), (10.45, y + .2, 7.2), 'brass', 'PointerTip', None, FINE) | {'rotation': {'origin': [10.25, y, 7], 'axis': 'z', 'angle': 45}}
    return ([part(atlas, (7.6, 12, 7.6), (8.4, 23, 8.4), 'cast', 'Stem', {face: chute_dark for face in ALL}),
             part(atlas, (6.7, 16.35, 7.2), (7.6, 17.35, 8.8), 'andesite', 'ClampJawLeft', None, FINE),
             part(atlas, (8.4, 16.35, 7.2), (9.3, 17.35, 8.8), 'andesite', 'ClampJawRight', None, FINE),
             part(atlas, (7.4, 16.45, 6.4), (8.6, 17.25, 7.2), 'andesite', 'ClampLug', None, FINE),
             part(atlas, (9.3, y - .1, 7.0), (10.1, y + .1, 7.2), 'brass', 'PointerArm', None, FINE), arrow]
            + bolt(7.15) + bolt(8.85))


# The positioner's moving parts, each authored about its own pivot at the origin (pixels) for SmartControlPipeRenderer, which places them in the X-axis frame.
POSITIONER_GEARS = {'positioner_gear_1': (.45, 16.8, .9), 'positioner_gear_2': (2.05, 16.75, .65)}  # centre x, y and tip radius on the window's back plate


def gear_elements(atlas, radius):
    """A small Create-style cog facing +Z: an andesite hub (two squares, one turned 45 degrees) and eight wooden teeth (four bars through the middle)."""
    wood, hub = solid((0x70, 0x52, 0x2e)), solid((0x7a, 0x7e, 0x7b))
    out = []
    for angle in (0, 45):
        tilt = {'rotation': {'origin': [0, 0, 0], 'axis': 'z', 'angle': angle}} if angle else {}
        out.append(part(atlas, (-radius, -.18, -.2), (radius, .18, .2), 'cast', 'Teeth', {face: wood for face in ALL}, FINE) | tilt)
        out.append(part(atlas, (-.18, -radius, -.2), (.18, radius, .2), 'cast', 'Teeth', {face: wood for face in ALL}, FINE) | tilt)
        core = radius * .5
        out.append(part(atlas, (-core, -core, -.25), (core, core, .25), 'cast', 'Hub', {face: hub for face in ALL}, FINE) | tilt)
    return out


# The crank on the positioner's bearing and the link rod from its pin to the clamp's pin (pixels); the renderer solves their angles.
CRANK_SHAFT, CRANK_LENGTH, ROD_LENGTH = (4.8, 15.6, 6.35), 1.2, 3.372  # chosen so the crank turns one way through the whole travel (98 to 52 degrees)


def pin(atlas, x, y, z0, z1):
    """A round-ish joint pin along Z: two squares, one turned 45 degrees, in bright andesite."""
    silver = {face: solid((0xc8, 0xcc, 0xc8)) for face in ALL}
    return [part(atlas, (x - .14, y - .14, z0), (x + .14, y + .14, z1), 'cast', 'Pin', silver, 4) | ({'rotation': {'origin': [x, y, z0], 'axis': 'z', 'angle': a}} if a else {}) for a in (0, 45)]


def slotted(length, slot_from):
    """A brass plate's broad face, 3 texels high: lit top edge, a dark slot along the middle from `slot_from` (share of the length) to near the end, shaded bottom."""
    def paint(w, h):
        rows = []
        for v in range(h):
            row = []
            for u in range(w):
                if v == 0: row.append(BRASS_RAMP[2])
                elif v == h - 1: row.append(BRASS_RAMP[1])
                elif slot_from * w <= u < w - 2: row.append((0x3a, 0x24, 0x11))
                else: row.append(BRASS_RAMP[5])
            rows.append(row)
        return rows
    return paint


def positioner_partials(atlas):
    plate = lambda length, slot: {face: slotted(length, slot) for face in ('north', 'south')}
    # Link rod: a flat plate from the crank pin (origin) along +X to the clamp pin, slotted toward the stem end, a step-down neck, pins at both ends.
    rod = [part(atlas, (-.3, -.3, -.12), (ROD_LENGTH * .55, .3, .12), 'brass', 'RodPlate', plate(1, 2), 4),
           part(atlas, (ROD_LENGTH * .55, -.22, -.1), (ROD_LENGTH + .3, .22, .1), 'brass', 'RodSlotted', plate(1, .15), 4)]
    rod += pin(atlas, 0, 0, -.25, .2) + pin(atlas, ROD_LENGTH, 0, -.25, .35)
    # Crank: a teardrop - a broad boss on the shaft tapering to a small eye at the pin, offset CRANK_LENGTH along +X.
    crank = [part(atlas, (-.4, -.4, -.12), (.4, .4, .12), 'brass', 'CrankBoss', None, 4) | {'rotation': {'origin': [0, 0, 0], 'axis': 'z', 'angle': 45}},
             part(atlas, (0, -.25, -.1), (CRANK_LENGTH, .25, .1), 'brass', 'CrankArm', None, 4),
             part(atlas, (CRANK_LENGTH - .2, -.2, -.12), (CRANK_LENGTH + .2, .2, .12), 'brass', 'CrankEye', None, 4)]
    crank += pin(atlas, 0, 0, -.25, .25)
    needle = [part(atlas, (-.08, -.15, -.05), (.08, .85, .05), 'brass', 'Needle', None, 4), part(atlas, (-.2, -.2, -.07), (.2, .2, .07), 'brass', 'NeedleHub', None, 4)]
    return ({'feedback_lever': rod, 'positioner_crank': crank, 'indicator_needle': needle}
            | {name: gear_elements(atlas, r) for name, (_, _, r) in POSITIONER_GEARS.items()})


def valve_elements(atlas):
    """Pipe along X, actuator on +Y; the stainless tube and rims are Create's pipe cross-section in the stainless sprite, so a stainless pipe joins it without a seam.
    A plain cast globe body between two flange plates; on its bonnet a tall open U yoke round the moving stem with a brass travel scale, then a disc-shaped
    actuator whose bolted flange stands out furthest. A brass-cased positioner with a window onto its cogs and indicator hangs on the -X side of the yoke,
    linked to the stem by a feedback lever, with copper impulse lines to the diaphragm case and the body. Every other face is painted into the valve atlas at one texel a pixel."""
    textures = {'pipe': PIPE_TEXTURE, 'atlas': ATLAS}
    tube = {'from': [0, 4, 4], 'to': [16, 12, 12], 'name': 'Pipe', 'faces': pipe_faces(TUBE_UV)}
    rim_left = {'from': [0, 3, 3], 'to': [2, 13, 13], 'name': 'RimLeft', 'faces': pipe_faces(RIM_UV['west'])}
    rim_right = {'from': [14, 3, 3], 'to': [16, 13, 13], 'name': 'RimRight', 'faces': pipe_faces(RIM_UV['east'])}
    body = [part(atlas, (4.5, 3.5, 3), (11.5, 12.5, 13), 'cast', 'Body'), part(atlas, (5.5, 2.5, 4), (10.5, 3.5, 12), 'cast', 'BodyBottom'),
            part(atlas, (3, 2.5, 2.5), (4.5, 13.5, 13.5), 'cast', 'FlangeLeft'), part(atlas, (11.5, 2.5, 2.5), (13, 13.5, 13.5), 'cast', 'FlangeRight'),
            part(atlas, (5, 12.5, 5), (11, 13.5, 11), 'cast', 'Bonnet'), part(atlas, (6, 13.5, 6), (10, 14, 10), 'cast', 'BonnetNeck')]
    def scale(w, h):
        """The travel scale at 64x: a dark andesite plate, white major ticks at 0, 50 and 100 % (where the pointer stands), silver minor ticks at 25 and 75 %,
        all running in from the stem side: the north face's u runs toward -X, so its last texel column is at x = 10, next to the pointer."""
        out = []
        for v in range(h):
            yy = 20 - (v + .5) / 4
            row = []
            for u in range(w):
                near = w - 1 - u  # texels from the stem-side edge
                major = any(abs(yy - (CLAMP_PIN[1] + t)) < .13 for t in (0, 1, 2))
                minor = any(abs(yy - (CLAMP_PIN[1] + t)) < .13 for t in (.5, 1.5))
                row.append((236, 236, 228) if major and near < 5 else (0xb4, 0xb8, 0xb4) if minor and near < 3 else
                           (0x59, 0x58, 0x58) if u == 0 or v in (0, h - 1) else (0x3f, 0x3e, 0x42))
            out.append(row)
        return out
    yoke = [part(atlas, (4.5, 14, 6.5), (11.5, 15, 9.5), 'sage', 'YokeBottom', {face: chute_dark for face in ALL}), part(atlas, (4.5, 21, 6.5), (11.5, 22, 9.5), 'sage', 'YokeTop', {face: chute_dark for face in ALL}),
            part(atlas, (4.5, 15, 7.5), (5.5, 21, 8.5), 'sage', 'YokeLeft', {face: chute_dark for face in ALL}), part(atlas, (10.5, 15, 7.5), (11.5, 21, 8.5), 'sage', 'YokeRight', {face: chute_dark for face in ALL}),
            part(atlas, (6.6, 15, 6.6), (9.4, 15.25, 9.4), 'cast', 'PackingNut'), part(atlas, (10, 16, 7.2), (11.5, 20, 7.5), 'andesite', 'Scale', {'north': scale}, 4)]
    # A disc: the lower and upper halves step out to the flange, which stands 1 px proud with eight bolt heads on top.
    # The positioner: a brass-casing box (5.5 x 6.5 px) 0.5 px off the yoke post on a dark bracket. Its +Z face, across the pipe, is a 1 px brass frame
    # round a window onto a dark andesite back plate, where the opening indicator's white dial sits above two meshing cogs (their moving parts are
    # partials). A brass feedback lever pivots on its pivot boss by the yoke and rides the stem's connector. On the -Z face a small round flow gauge.
    # Copper impulse lines with brass union nuts run from its top into the diaphragm case and from its bottom to the left flange.
    dial = pattern(['sskkkkss', 'skwwwwks', 'kwwwwwwk', 'kwwwwwwk', 'kwwwwwwk', 'kwwwwwwk', 'skwwwwks', 'sskkkkss'], {'s': (0x3f, 0x3e, 0x42), 'w': (236, 236, 228), 'k': INK})
    frame = {face: casing for face in ALL}
    positioner = [part(atlas, (-1.5, 14.75, 5.5), (4, 21.25, 8.5), 'brass', 'PositionerCase', frame | {'south': chute_dark}),
                  part(atlas, (-1.5, 14.75, 8.5), (-.5, 21.25, 9.5), 'brass', 'PositionerFrameLeft', frame),
                  part(atlas, (3, 14.75, 8.5), (4, 21.25, 9.5), 'brass', 'PositionerFrameRight', frame),
                  part(atlas, (-.5, 14.75, 8.5), (3, 15.75, 9.5), 'brass', 'PositionerFrameBottom', frame),
                  part(atlas, (-.5, 20.25, 8.5), (3, 21.25, 9.5), 'brass', 'PositionerFrameTop', frame),
                  part(atlas, (4, 16.5, 7.6), (4.5, 19.5, 8.4), 'cast', 'PositionerBracket', {face: chute_dark for face in ALL}),
                  part(atlas, (4, 15.1, 6.5), (5.4, 16.3, 7.6), 'andesite', 'CrankBearing', None, FINE)]
    indicator = part(atlas, (.25, 18, 8.5), (2.25, 20, 8.6), 'cast', 'IndicatorDial', {face: solid(INK) for face in ALL})
    indicator['faces']['south'] = atlas.face(dial, 8, 8)
    flow = part(atlas, (.5, 17.25, 5.35), (2, 18.75, 5.5), 'cast', 'GaugeFlow', {face: solid(INK) for face in ALL})
    flow['faces']['north'] = atlas.face(dial, 8, 8)
    positioner += [indicator, flow]
    for axle in POSITIONER_GEARS.values():
        positioner.append(part(atlas, (axle[0] - .2, axle[1] - .2, 8.5), (axle[0] + .2, axle[1] + .2, 8.6), 'cast', 'GearAxle', {face: solid((0x7a, 0x7e, 0x7b)) for face in ALL}))
    lines = line(atlas, [(-.75, 21.25, 7.5), (-.75, 22.4, 7.5), (.6, 22.4, 7.5)], 'LineCase') + line(atlas, [(2.5, 14.75, 7.5), (2.5, 14.1, 7.5), (3.75, 14.1, 7.5), (3.75, 13.5, 7.5)], 'LineBody')
    return textures, [tube, rim_left, rim_right] + body + yoke + positioner + lines


def shape_elements():
    """Selection and collision boxes in the same frame: the main parts, without bolts, lines, gauges and the scale."""
    return [box(part['from'], part['to'], '#parts', None, ALL) for part in valve_elements(Atlas())[1]
            if math.prod(b - a for a, b in zip(part['from'], part['to'])) >= 4 and not part['name'].startswith(('Line', 'Gauge'))] + [box((0, 22, 0), (16, 26, 16), '#parts')]


# The diaphragm case alone is a lathed OBJ mesh, an octagon in plan; the rest of the valve stays boxes in the atlas.
DISH_TEXTURE = NS + 'block/instrument/valve_dish'


# chute_smart's gold top band, light to dark (no red, no brown border).
CHUTE_GOLD = ((255, 235, 140), (251, 220, 125), (247, 203, 108), (238, 193, 104), (228, 183, 99), (215, 170, 94), (206, 160, 90), (191, 142, 85))
# Gold tone of the case's five bands, bottom to top: the dark flat underside, its slope, the flange sides, the lit top slope, the brightest flat crown.
DISH_TONES = (6, 5, 3, 1, 0)


def dish_texture():
    """Row band per profile segment (v runs along the profile); each octagon side gets 4 columns, its edge columns a tone darker, speckled with neighbouring tones."""
    image = Image.new('RGB', (32, 32))
    noise = random.Random(11)  # fixed seed; a texel steps one gold tone lighter or darker now and then, like chute_smart's mixed rows
    for v in range(32):
        tone = DISH_TONES[v * len(DISH_TONES) // 32]
        for u in range(32):
            step = tone + (u % 4 in (0, 3)) + noise.choice((-1, 0, 0, 0, 1, 1))
            image.putpixel((u, v), CHUTE_GOLD[min(max(step, 0), len(CHUTE_GOLD) - 1)])
    image.save(TEXTURES / 'valve_dish.png')


def dish_obj(rotate):
    """The case: lower and upper dome round the bolted flange, lathed round the stem axis, with a hex bolt in each corner of the flange; quads wound to face outward."""
    rows, count = ['mtllib valve.mtl', 'usemtl brass'], 0

    def quad(points, uvs, outward):
        nonlocal count
        normal = [sum((p[(i + 1) % 3] - q[(i + 1) % 3]) * (p[(i + 2) % 3] + q[(i + 2) % 3]) for p, q in zip(points, points[1:] + points[:1])) for i in range(3)]
        if sum(a * b for a, b in zip(normal, outward)) < 0:
            points, uvs = points[::-1], uvs[::-1]
        while len({tuple(round(c, 5) for c in q) for q in points[:3]}) < 3:  # a fan quad has two corners at its centre: keep them last, so the normal comes from three distinct corners
            points, uvs = points[1:] + points[:1], uvs[1:] + uvs[:1]
        for point, (u, v) in zip(points, uvs):
            turned = [c + 8 for c in rotate(*(c - 8 for c in point))]
            rows.extend(['v ' + ' '.join(f'{c / 16:.5f}' for c in turned), f'vt {u:.5f} {1 - v:.5f}'])
        rows.append('f ' + ' '.join(f'{count + i}/{count + i}' for i in range(1, 5)))
        count += 4

    def lathe(cx, cz, profile, sides):
        """profile [(radius, y)] runs from the bottom centre round the outside to the top centre."""
        for j, ((r0, y0), (r1, y1)) in enumerate(zip(profile, profile[1:])):
            for i in range(sides):
                t0, t1 = math.tau * (i + .5) / sides, math.tau * (i + 1.5) / sides
                tm = (t0 + t1) / 2
                corners = [(cx + r * math.cos(t), y, cz + r * math.sin(t)) for r, y, t in ((r0, y0, t0), (r0, y0, t1), (r1, y1, t1), (r1, y1, t0))]
                v0, v1 = j / (len(profile) - 1), (j + 1) / (len(profile) - 1)
                quad(corners, [(i / sides, v0), ((i + 1) / sides, v0), ((i + 1) / sides, v1), (i / sides, v1)],
                     ((y1 - y0) * math.cos(tm), r0 - r1, (y1 - y0) * math.sin(tm)))

    lathe(8, 8, [(0, 22), (7, 22), (8, 23.5), (8, 24.5), (7, 26), (0, 26)], 8)  # flat octagon underneath, 8 sloped faces, the 8 flange sides, 8 sloped faces, flat octagon crown
    for k in range(8):  # one bolt in each corner of the flange, where its rim is widest
        t = math.tau * (k + .5) / 8
        lathe(8 + 7.6 * math.cos(t), 8 + 7.6 * math.sin(t), [(0, 24.5), (.3, 24.5), (.3, 25.4), (0, 25.4)], 6)
    return '\n'.join(rows) + '\n'


VALVE_LAYOUTS = {
    'x': lambda x, y, z: (x, y, z),
    'y': lambda x, y, z: (-z, x, -y),
    'z': lambda x, y, z: (z, y, -x),
}


def generate_valve():
    atlas = Atlas()
    textures, elements = valve_elements(atlas)
    stem = stem_elements(atlas)
    partials = positioner_partials(atlas)
    atlas.bake().save(TEXTURES / 'valve_atlas.png')
    dish_texture()
    (MODELS / 'valve.mtl').write_text('newmtl brass\nmap_Kd #brass\n')
    shape_path = ASSETS / 'heating_shapes.json'
    shapes = json.loads(shape_path.read_text())
    variants = {}
    for axis, rotate in VALVE_LAYOUTS.items():
        write(MODELS / f'smart_control_pipe_parts_{axis}.json', model(textures | {'particle': ATLAS}, turn(elements, rotate)) | {'ambientocclusion': False})
        (MODELS / f'smart_control_pipe_dish_{axis}.obj').write_text(dish_obj(rotate))
        write(MODELS / f'smart_control_pipe_dish_{axis}.json', {'parent': 'block/block', 'loader': 'neoforge:obj', 'flip_v': True, 'automatic_culling': False,
            'model': NS + f'models/block/instrument/smart_control_pipe_dish_{axis}.obj', 'ambientocclusion': False, 'textures': {'brass': DISH_TEXTURE, 'particle': DISH_TEXTURE}})
        write(MODELS / f'smart_control_pipe_{axis}.json', {'parent': 'block/block', 'loader': 'neoforge:composite', 'ambientocclusion': False, 'textures': {'particle': ATLAS},
            'children': {name: {'parent': NS + f'block/instrument/smart_control_pipe_{name}_{axis}'} for name in ('parts', 'dish')}})
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in turn(shape_elements(), rotate)]
        variants[f'axis={axis}'] = {'model': NS + f'block/instrument/smart_control_pipe_{axis}'}
    write(MODELS / 'valve_stem.json', model({'particle': ATLAS, 'atlas': ATLAS}, stem) | {'ambientocclusion': False})
    for name, elements in partials.items():
        write(MODELS / f'{name}.json', model({'particle': ATLAS, 'atlas': ATLAS}, elements) | {'ambientocclusion': False})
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
    images = {'parts': parts_sheet()}
    for suffix, (left, right) in VARIANTS.items():
        images['panel_face' + suffix] = panel_face(not left, not right)
    for name, image in images.items():
        image.save(TEXTURES / f'{name}.png')


if __name__ == '__main__':
    generate_textures()
    generate_valve()
    generate_panel()
