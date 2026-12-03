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


# ---------------------------------------------------------------- smart control valve: an OBJ mesh of lathed parts

VALVE_TEXTURE = 32  # 32x materials: a smooth metal ramp across each face
# Create's brass from its reddish shadow to its cream highlight (chute_smart's ramp, lit end extended), and the cast-iron and sage-grey ramps beside it.
BRASS_RAMP = ((114, 71, 49), (158, 105, 71), (191, 142, 85), (228, 183, 99), (247, 203, 108), (255, 235, 140), (255, 247, 196))
CAST_RAMP = ((86, 92, 101), (124, 131, 141), (160, 168, 178), (196, 203, 211), (222, 228, 235))
SAGE_RAMP = ((84, 90, 80), (108, 116, 103), (140, 149, 133), (176, 185, 167), (200, 208, 190))
VALVE_MATERIALS = ('brass', 'cast', 'steel', 'sage', 'dial', 'plate', 'scale')


def ramp(tones, t):
    t = min(max(t, 0), 1) * (len(tones) - 1)
    a, b = tones[int(t)], tones[min(int(t) + 1, len(tones) - 1)]
    return tuple(round(x + (y - x) * (t - int(t))) for x, y in zip(a, b))


def sheen(tones):
    """Two soft highlights round the width (a lathed part's u runs once round it), easing toward the shadow at the top and bottom rows."""
    image = Image.new('RGB', (VALVE_TEXTURE, VALVE_TEXTURE))
    for u in range(VALVE_TEXTURE):
        light = .5 + .5 * math.cos(2 * math.tau * (u + .5) / VALVE_TEXTURE)
        for v in range(VALVE_TEXTURE):
            edge = abs((v + .5) / VALVE_TEXTURE * 2 - 1) ** 3
            image.putpixel((u, v), ramp(tones, .28 + .7 * light - .15 * edge))
    return image


def dark_stainless(w, h):
    """The stainless pipe's own tube strip darkened to 80 %, pixel for pixel: its 8 px profile spread across the width, its rows along the height."""
    sprite = Image.open(ASSETS / 'textures/block/transport/stainless_steel_pipes.png').convert('RGB')
    return [[tuple(round(c * .8) for c in sprite.getpixel((u * 8 // w, v % 16))) for u in range(w)] for v in range(h)]


def valve_textures():
    images = {'brass': sheen(BRASS_RAMP), 'cast': sheen(CAST_RAMP), 'sage': sheen(SAGE_RAMP), 'steel': Image.new('RGB', (VALVE_TEXTURE, VALVE_TEXTURE))}
    for v, row in enumerate(dark_stainless(VALVE_TEXTURE, VALVE_TEXTURE)):
        for u, colour in enumerate(row):
            images['steel'].putpixel((u, v), colour)
    dial = images['brass'].copy()
    d = ImageDraw.Draw(dial)
    d.ellipse((3, 3, 28, 28), fill=CREAM)
    for k in range(7):  # ticks over a 270 degree sweep, then the needle at about two thirds
        a = math.radians(225 - 45 * k)
        d.line((16 + 9 * math.cos(a), 16 - 9 * math.sin(a), 16 + 12 * math.cos(a), 16 - 12 * math.sin(a)), fill=INK)
    d.line((16, 16, 16 + 10 * math.cos(math.radians(20)), 16 - 10 * math.sin(math.radians(20))), fill=RED, width=2)
    d.ellipse((14, 14, 17, 17), fill=INK)
    plate = images['sage'].copy()
    d = ImageDraw.Draw(plate)
    d.rectangle((5, 6, 26, 18), fill=(222, 226, 230), outline=CAST_RAMP[1])
    for y in (9, 12, 15):
        d.line((8, y, 8 + (23 - y), y), fill=INK)
    scale = images['brass'].copy()
    d = ImageDraw.Draw(scale)
    for y in range(2, 32, 6):
        d.line((0, y, 20 if y % 12 == 2 else 12, y), fill=INK, width=2)
    images |= {'dial': dial, 'plate': plate, 'scale': scale}
    for name, image in images.items():
        image.save(TEXTURES / f'valve_{name}.png')


def unit(axis):
    return tuple(float(i == axis) for i in range(3))


class Mesh:
    """Quads in model pixels, written in blocks; each quad's winding is set from the outward direction it is given, so every face shows from outside."""
    def __init__(self, rotate=lambda x, y, z: (x, y, z)):
        self.rows, self.count, self.material, self.rotate = ['mtllib valve.mtl'], 0, None, rotate

    def quad(self, material, points, uvs, outward):
        normal = [sum((p[(i + 1) % 3] - q[(i + 1) % 3]) * (p[(i + 2) % 3] + q[(i + 2) % 3]) for p, q in zip(points, points[1:] + points[:1])) for i in range(3)]
        if sum(a * b for a, b in zip(normal, outward)) < 0:
            points, uvs = points[::-1], uvs[::-1]
        if material != self.material:
            self.material = material
            self.rows.append('usemtl ' + material)
        for point, (u, v) in zip(points, uvs):
            turned = [c + 8 for c in self.rotate(*(c - 8 for c in point))]
            self.rows += ['v ' + ' '.join(f'{c / 16:.5f}' for c in turned), f'vt {u:.5f} {1 - v:.5f}']
        self.rows.append('f ' + ' '.join(f'{self.count + i}/{self.count + i}' for i in range(1, 5)))
        self.count += 4

    def lathe(self, axis, centre, profile, material, sides=16, caps=None):
        """Turns profile [(radius, height along axis)] round the line through centre (a point, its axis coordinate ignored), outside on the profile's right
        as it runs from the low end to the high end. u runs once round, v along the profile; segments named in caps take a flat, centred uv in their material."""
        e1, e2, a = unit((axis + 1) % 3), unit((axis + 2) % 3), unit(axis)
        lengths = [0]
        for (r0, h0), (r1, h1) in zip(profile, profile[1:]):
            lengths.append(lengths[-1] + math.hypot(r1 - r0, h1 - h0))
        reach = max(r for r, _ in profile)

        def point(r, h, t):
            return tuple(centre[i] * (1 - a[i]) + h * a[i] + r * (math.cos(t) * e1[i] + math.sin(t) * e2[i]) for i in range(3))

        for j, ((r0, h0), (r1, h1)) in enumerate(zip(profile, profile[1:])):
            for i in range(sides):
                t0, t1 = math.tau * (i + .5) / sides, math.tau * (i + 1.5) / sides
                tm = (t0 + t1) / 2
                outward = tuple((h1 - h0) * (math.cos(tm) * e1[k] + math.sin(tm) * e2[k]) - (r1 - r0) * a[k] for k in range(3))
                corners = [(r0, h0, t0), (r0, h0, t1), (r1, h1, t1), (r1, h1, t0)]
                if caps and j in caps:
                    uvs = [(.5 + .5 * r / reach * math.cos(t), .5 - .5 * r / reach * math.sin(t)) for r, _, t in corners]
                    self.quad(caps[j], [point(*c) for c in corners], uvs, outward)
                else:
                    vs = (lengths[j] / lengths[-1], lengths[j + 1] / lengths[-1])
                    self.quad(material, [point(*c) for c in corners], [(i / sides, vs[0]), ((i + 1) / sides, vs[0]), ((i + 1) / sides, vs[1]), (i / sides, vs[1])], outward)

    def cylinder(self, axis, centre, low, high, radius, material, sides=16, caps=None):
        self.lathe(axis, centre, [(0, low), (radius, low), (radius, high), (0, high)], material, sides, caps)

    def box(self, low, high, material, faces=None):
        for axis in range(3):
            for side in (0, 1):
                b, c = (axis + 1) % 3, (axis + 2) % 3
                corners = []
                for u, v in ((0, 0), (1, 0), (1, 1), (0, 1)):
                    p = [0, 0, 0]
                    p[axis], p[b], p[c] = (low, high)[side][axis], (low[b], high[b])[u], (low[c], high[c])[v]
                    corners.append(tuple(p))
                name = ('west', 'east', 'down', 'up', 'north', 'south')[axis * 2 + side]
                self.quad((faces or {}).get(name, material), corners, [(0, 1), (1, 1), (1, 0), (0, 0)], tuple((side * 2 - 1) * x for x in unit(axis)))

    def sweep(self, path, radius, material, sides=8):
        """A round pipe along path (points in one plane normal to z), capped at both ends."""
        rings = []
        for k, p in enumerate(path):
            a, b = path[max(k - 1, 0)], path[min(k + 1, len(path) - 1)]
            d = [y - x for x, y in zip(a, b)]
            n = math.hypot(*d)
            d = [x / n for x in d]
            side = (d[1], -d[0], 0)  # in the path's plane, normal to the run
            rings.append([tuple(p[i] + radius * (math.cos(math.tau * (s + .5) / sides) * side[i] + math.sin(math.tau * (s + .5) / sides) * (i == 2)) for i in range(3))
                          for s in range(sides)])
        for k in range(len(path) - 1):
            for s in range(sides):
                corners = [rings[k][s], rings[k][(s + 1) % sides], rings[k + 1][(s + 1) % sides], rings[k + 1][s]]
                mid = [(x + y) / 2 for x, y in zip(path[k], path[k + 1])]
                outward = [sum(c[i] for c in corners) / 4 - mid[i] for i in range(3)]
                self.quad(material, corners, [(s / sides, k / len(path)), ((s + 1) / sides, k / len(path)), ((s + 1) / sides, (k + 1) / len(path)), (s / sides, (k + 1) / len(path))], outward)
        for ring, end, other in ((rings[0], path[0], path[1]), (rings[-1], path[-1], path[-2])):
            for s in range(0, sides, 2):
                self.quad(material, [end, ring[s], ring[(s + 1) % sides], ring[(s + 2) % sides]], [(.5, .5), (0, 0), (1, 0), (1, 1)], [x - y for x, y in zip(end, other)])

    def save(self, name):
        (MODELS / f'{name}.obj').write_text('\n'.join(self.rows) + '\n')
        return {'parent': 'block/block', 'loader': 'neoforge:obj', 'model': NS + f'models/block/instrument/{name}.obj', 'flip_v': True, 'automatic_culling': False,
                'ambientocclusion': False, 'textures': {m: NS + f'block/instrument/valve_{m}' for m in VALVE_MATERIALS} | {'particle': NS + 'block/instrument/valve_cast'}}


X, Y = 0, 1
CENTRE = (8, 8, 8)


def stem_mesh(mesh):
    """The moving stem: a round rod in the darkened stainless, its hex coupling and the brass travel pointer."""
    mesh.cylinder(Y, CENTRE, 12, 23, 1, 'steel', 12)
    mesh.cylinder(Y, CENTRE, 16.5, 17.25, 1.7, 'brass', 6)
    mesh.box((9.4, 16.7, 6.3), (10.6, 17.05, 6.7), 'brass')


def valve_mesh(mesh):
    """Pipe along X, actuator on +Y. A round cast globe body between round bolted flanges, a stepped bonnet, a stainless yoke of two round posts between
    two round plates, then the brass diaphragm case: a lathed lower and upper dome round a bolted flange, 24-sided. A positioner with a name plate and two
    round gauges hangs on the -X side and feeds the lower dome through a brass impulse line with a rounded bend."""
    mesh.lathe(X, CENTRE, [(0, 4.5), (4.2, 4.5), (5, 5.4), (5.3, 6.6), (5.4, 8), (5.3, 9.4), (5, 10.6), (4.2, 11.5), (0, 11.5)], 'cast')
    for low, high, out in ((3, 4.5, 2.6), (11.5, 13, 13.4)):
        mesh.cylinder(X, CENTRE, low, high, 5.5, 'cast')
        for k in range(4):
            t = math.tau * (k + .5) / 4
            mesh.cylinder(X, (0, 8 + 4.4 * math.cos(t), 8 + 4.4 * math.sin(t)), min(out, low), max(out, high), .5, 'brass', 6)
    mesh.lathe(Y, CENTRE, [(0, 12), (3.2, 12), (3.2, 13.4), (2.2, 13.6), (2.2, 14), (0, 14)], 'cast')
    for low, high in ((14, 15), (21, 22)):
        mesh.cylinder(Y, CENTRE, low, high, 3.9, 'steel')
    for x in (5.2, 10.8):
        mesh.cylinder(Y, (x, 0, 8), 15, 21, .9, 'steel', 12)
    mesh.cylinder(Y, CENTRE, 15, 15.4, 1.6, 'cast', 6)
    mesh.box((10, 16, 6.6), (11.6, 20, 6.9), 'brass', {'north': 'scale'})
    mesh.lathe(Y, CENTRE, [(0, 22), (3.6, 22), (5.6, 22.5), (6.9, 23.3), (7.4, 24), (8, 24), (8, 25), (7.4, 25), (6.9, 25.7), (5.6, 26.5), (3.6, 27.1),
                           (2, 27.4), (0, 27.5)], 'brass', 24)
    for k in range(12):
        t = math.tau * k / 12
        mesh.cylinder(Y, (8 + 7.6 * math.cos(t), 0, 8 + 7.6 * math.sin(t)), 25, 25.5, .4, 'brass', 6)
    mesh.box((1, 15, 5.5), (4.5, 21, 9.5), 'sage', {'north': 'plate', 'south': 'plate'})
    for y in (16.5, 19.5):
        mesh.cylinder(X, (0, y, 7.5), .2, 1, 1.35, 'brass', 12, {0: 'dial'})
    bend = [(3 - .8 * math.cos(t), 21.6 + .8 * math.sin(t), 7.5) for t in (math.pi / 2 * k / 4 for k in range(5))]
    mesh.sweep([(2.2, 21, 7.5)] + bend + [(3.9, 22.4, 7.5)], .45, 'brass')


# Selection and collision boxes in the same frame.
VALVE_SHAPE = [((0, 3, 3), (2, 13, 13)), ((14, 3, 3), (16, 13, 13)), ((0, 4, 4), (16, 12, 12)), ((3, 2.5, 2.5), (13, 13.5, 13.5)), ((4.8, 13.5, 4.8), (11.2, 14, 11.2)),
               ((4.2, 14, 6.5), (11.8, 22, 9.5)), ((0, 22, 0), (16, 27.5, 16)), ((0, 15, 5.5), (4.5, 21, 9.5))]

VALVE_LAYOUTS = {
    'x': lambda x, y, z: (x, y, z),
    'y': lambda x, y, z: (-z, x, -y),
    'z': lambda x, y, z: (z, y, -x),
}


def generate_valve():
    valve_textures()
    (MODELS / 'valve.mtl').write_text(''.join(f'newmtl {m}\nmap_Kd #{m}\n' for m in VALVE_MATERIALS))
    tube = {'from': [0, 4, 4], 'to': [16, 12, 12], 'name': 'Pipe', 'faces': pipe_faces(TUBE_UV)}
    rim_left = {'from': [0, 3, 3], 'to': [2, 13, 13], 'name': 'RimLeft', 'faces': pipe_faces(RIM_UV['west'])}
    rim_right = {'from': [14, 3, 3], 'to': [16, 13, 13], 'name': 'RimRight', 'faces': pipe_faces(RIM_UV['east'])}
    shape_path = ASSETS / 'heating_shapes.json'
    shapes = json.loads(shape_path.read_text())
    variants = {}
    for axis, rotate in VALVE_LAYOUTS.items():
        # The stainless tube and rims stay Create's pipe cross-section in the stainless sprite, so a stainless pipe joins without a seam.
        write(MODELS / f'smart_control_pipe_pipe_{axis}.json', model({'pipe': PIPE_TEXTURE, 'particle': PIPE_TEXTURE}, turn([tube, rim_left, rim_right], rotate)))
        mesh = Mesh(rotate)
        valve_mesh(mesh)
        write(MODELS / f'smart_control_pipe_valve_{axis}.json', mesh.save(f'smart_control_pipe_valve_{axis}'))
        write(MODELS / f'smart_control_pipe_{axis}.json', {'parent': 'block/block', 'loader': 'neoforge:composite', 'ambientocclusion': False,
            'textures': {'particle': NS + 'block/instrument/valve_cast'},
            'children': {part: {'parent': NS + f'block/instrument/smart_control_pipe_{part}_{axis}'} for part in ('pipe', 'valve')}})
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in turn([{'from': list(a), 'to': list(b), 'faces': {}} for a, b in VALVE_SHAPE], rotate)]
        variants[f'axis={axis}'] = {'model': NS + f'block/instrument/smart_control_pipe_{axis}'}
    mesh = Mesh()
    stem_mesh(mesh)
    write(MODELS / 'valve_stem.json', mesh.save('valve_stem'))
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
