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
# Flat colours of the partial sheet: name -> swatch index; each swatch is 4x4 pixels of one colour.
SWATCHES = {'black': BLACK, 'red': RED, 'brass': BRASS, 'brass_hi': BRASS_HI, 'brass_lt': BRASS_LT, 'brass_mid': BRASS_MID, 'brass_edge': BRASS_EDGE, 'brass_lo': BRASS_LO,
            'brass_dk': BRASS_DK, 'steel': STEEL, 'steel_dk': STEEL_DK, 'lens': LENS, 'cream': CREAM, 'ink': INK}

# Minecraft's default texture axes (u, v) of each cuboid face.
AXES = {'up': ((1, 0, 0), (0, 0, 1)), 'down': ((1, 0, 0), (0, 0, -1)), 'north': ((-1, 0, 0), (0, -1, 0)),
        'south': ((1, 0, 0), (0, -1, 0)), 'west': ((0, 0, 1), (0, -1, 0)), 'east': ((0, 0, -1), (0, -1, 0))}
ALL = tuple(DIRECTIONS)


def flat(name):
    index = list(SWATCHES).index(name)
    x, y = index % 4 * 4 + 1, index // 4 * 4 + 1
    return [x, y, x + 2, y + 2]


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


def valve_pipe():
    """The brass tube, window columns 2..13: rows 0..7 the lit top, rows 8..15 the side, bright upper row to dark lower one; a seam ring at each end."""
    image, d = canvas()
    top = (BRASS_EDGE, BRASS, BRASS_MID, BRASS_LT, BRASS_LT, BRASS_MID, BRASS, BRASS_EDGE)
    side = (BRASS_LT, BRASS_HI, BRASS_LT, BRASS_MID, BRASS, BRASS_EDGE, BRASS_LO, BRASS_LO)
    for row, colour in enumerate(top + side):
        d.line((0, row, 15, row), fill=colour)
        for x in (2, 13):
            d.point((x, row), fill=BRASS_EDGE if row < 8 else BRASS_LO)
    return image


def valve_flange():
    """The 10x10 flange: the end face in tile (3..12, 3..12) with a bolt in each corner, a pipe mouth and a dark well; the 2 px rim strip in columns 0..1."""
    image, d = canvas()
    d.rectangle((3, 3, 12, 12), fill=BRASS)
    d.line((3, 3, 12, 3), fill=BRASS_HI)
    d.line((3, 3, 3, 12), fill=BRASS_LT)
    d.line((12, 3, 12, 12), fill=BRASS_EDGE)
    d.line((3, 12, 12, 12), fill=BRASS_LO)
    d.rectangle((4, 4, 11, 11), outline=BRASS_EDGE)
    d.rectangle((5, 5, 10, 10), fill=WELL)
    d.line((5, 10, 10, 10), fill=WELL_DK)
    d.line((5, 5, 10, 5), fill=BRASS_DK)
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        d.point((x, y), fill=BRASS_HI)
    d.line((0, 3, 0, 12), fill=BRASS_LT)
    d.line((1, 3, 1, 12), fill=BRASS_EDGE)
    for y in (3, 12):
        d.point((0, y), fill=BRASS_HI)
    return image


def valve_gauge():
    """The opening gauge as seen on its north face: a 6x6 brass bezel round a 4x4 cream dial in tile (5..10, 5..10); the hub is its centre corner (8, 8)."""
    image, d = canvas()
    d.rectangle((5, 5, 10, 10), fill=CREAM)
    d.line((5, 5, 10, 5), fill=BRASS_HI)
    d.line((5, 5, 5, 10), fill=BRASS_LT)
    d.line((10, 5, 10, 10), fill=BRASS_EDGE)
    d.line((5, 10, 10, 10), fill=BRASS_LO)
    d.line((6, 9, 9, 9), fill=CREAM_SH)
    for x, y in ((6, 8), (7, 6), (8, 6), (9, 8)):
        d.point((x, y), fill=INK)
    return image


def parts_sheet():
    image, d = canvas()
    for index, colour in enumerate(SWATCHES.values()):
        x, y = index % 4 * 4, index // 4 * 4
        d.rectangle((x, y, x + 3, y + 3), fill=colour)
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
    # Mode knob (3, 3): the four corner pixels of the cap carry the marks, LEVEL, RATIO, TEMP, PRESS clockwise from the top left.
    for x, y in ((1, 11), (4, 11), (4, 14), (1, 14)):
        d.point((x, y), fill=BRASS_LT)
    # AUTO toggle (8, 3) and ACTION switch (13, 3) sit on brass plates; the lamp (13, 14) in a brass bezel.
    d.rectangle((6, 11, 9, 14), fill=STEEL_DK)
    d.rectangle((11, 11, 14, 14), fill=STEEL_DK)
    d.rectangle((11, 0, 14, 3), fill=STEEL_DK)
    return image


# ---------------------------------------------------------------- smart control pipe

def valve_elements():
    """Pipe along X with the actuator on +Y: an 8 px brass tube like Create's fluid pipe (4..12) between 10 px flanges, a bonnet with a short
    yoke, a stepped 6 px diaphragm dome of Create's brass block, and a 6 px opening gauge in a brass bezel on the -Z side."""
    textures = {'pipe': NS + 'block/instrument/valve_pipe', 'flange': NS + 'block/instrument/valve_flange', 'gauge': NS + 'block/instrument/valve_gauge',
                'gold': GOLD}

    def gold(start, end, name):
        (x0, y0, z0), (x1, y1, z1) = start, end
        across_x, across_z = [x0, 4, x1, 4 + y1 - y0], [z0, 4, z1, 4 + y1 - y0]
        return box(start, end, '#gold', {'up': [x0, z0, x1, z1], 'down': [x0, z0, x1, z1], 'north': across_x, 'south': across_x, 'west': across_z, 'east': across_z},
                   name=name)

    def flange(x0, x1, name):
        rim = {face: [0, 3, 2, 13] for face in ('north', 'south', 'up', 'down')}
        return box((x0, 3, 3), (x1, 13, 13), '#flange', rim | {'east': [3, 3, 13, 13], 'west': [3, 3, 13, 13]}, name=name)

    window = [2, 8, 14, 16]
    tube = box((2, 4, 4), (14, 12, 12), '#pipe', {'north': window, 'south': window, 'up': [2, 0, 14, 8], 'down': [2, 16, 14, 8]},
               ('north', 'south', 'up', 'down'), 'Pipe')
    face = {name: flat('brass_mid') for name in ALL} | {'north': [5, 5, 11, 11]}
    gauge = box((5, 10, 3.2), (11, 16, 4.6), {name: '#parts' for name in ALL} | {'north': '#gauge'}, face, name='GaugeBezel')
    parts = [flange(0, 2, 'FlangeLeft'), flange(14, 16, 'FlangeRight'), tube,
             swatch((5, 12, 5), (11, 13, 11), 'brass_lo', name='Bonnet'),
             swatch((5, 13, 7.2), (6.2, 14.5, 8.8), 'brass', name='YokeLeft'), swatch((9.8, 13, 7.2), (11, 14.5, 8.8), 'brass', name='YokeRight'),
             gold((5, 14.5, 5), (11, 15.1, 11), 'DiaphragmLower'), gold((5.5, 15.1, 5.5), (10.5, 15.6, 10.5), 'DiaphragmUpper'),
             gold((6.5, 15.6, 6.5), (9.5, 16, 9.5), 'DiaphragmCap'),
             swatch((7.2, 12.5, 4.5), (8.8, 13.5, 5.2), 'brass_lo', name='GaugeArm'), gauge]
    return textures, parts


def stem_elements():
    """Authored at opening 0 in the pipe-along-X frame; the renderer lifts it 0..1 px, so the rod ends inside the dome and the collar nears the diaphragm."""
    return [swatch((7.5, 12.8, 7.5), (8.5, 14.6, 8.5), 'brass_lt', name='StemRod'), swatch((7, 13, 7), (9, 13.6, 9), 'brass', name='StemCollar')]


def needle_elements():
    """The gauge needle, hub at (8, 13) on the gauge face, pointing up: the renderer turns it about Z."""
    return [swatch((7.75, 13, 2.8), (8.25, 15, 3.2), 'red', name='Needle'), swatch((7.4, 12.6, 2.7), (8.6, 13.4, 3.2), 'brass_hi', name='Hub')]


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
        parts = turn(elements, rotate)
        write(MODELS / f'smart_control_pipe_{axis}.json', model(textures | {'particle': textures['gold']}, parts))
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in parts]
        variants[f'axis={axis}'] = {'model': NS + f'block/instrument/smart_control_pipe_{axis}'}
    write(MODELS / 'valve_stem.json', model({'particle': PARTS}, stem_elements()))
    write(MODELS / 'valve_needle.json', model({'particle': PARTS}, needle_elements()))
    write(shape_path, shapes)
    write(ASSETS / 'blockstates/smart_control_pipe.json', {'variants': variants})
    write(ASSETS / 'models/item/smart_control_pipe.json', {'parent': NS + 'block/instrument/smart_control_pipe_x'})


# ---------------------------------------------------------------- instrument panel

VARIANTS = {'': (False, False), '_left': (True, False), '_right': (False, True), '_both': (True, True)}  # (left, right) joined


def surface(z0, u0, v0, u1, v1, low, high, colour, name=None):
    """A cuboid on the front face (plane z = z0): face pixels u0..u1 from the viewer's left, v0..v1 from the bottom, standing low..high px off it."""
    return swatch((16 - u1, v0, z0 - high), (16 - u0, v1, z0 - low), colour, name=name)


def controls(z0):
    """Static parts of the controls: the meter bezel, dial hub, knob cap, switch plates with their slots and the lamp bezel."""
    return [surface(z0, 4, 14, 12, 15, 0, .75, 'brass_lt', 'MeterBezelTop'), surface(z0, 4, 5, 12, 6, 0, .75, 'brass_lt', 'MeterBezelBottom'),
            surface(z0, 3, 6, 4, 14, 0, .75, 'brass_lt', 'MeterBezelLeft'), surface(z0, 12, 6, 13, 14, 0, .75, 'brass_lt', 'MeterBezelRight'),
            surface(z0, 7, 9, 9, 11, 0, 1, 'brass_hi', 'DialHub'),
            surface(z0, 1, 2, 5, 4, 0, .75, 'brass_edge', 'KnobCapAcross'), surface(z0, 2, 1, 4, 5, 0, .75, 'brass_edge', 'KnobCapUp'),
            surface(z0, 6, 1, 10, 5, 0, .25, 'brass', 'TogglePlate'), surface(z0, 7, 1.5, 9, 4.5, .25, .35, 'steel_dk', 'ToggleSlot'),
            surface(z0, 11, 1, 15, 5, 0, .25, 'brass', 'SwitchPlate'), surface(z0, 11.5, 2.5, 14.5, 3.5, .25, .35, 'steel_dk', 'SwitchSlot'),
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
            'knob_pointer': [bar(.8, 0, 1.6, .75, 1.3, 'brass_hi', 'KnobPointer')], 'toggle_lever': lever, 'switch_lever': lever, 'lamp_lens': lens}


def generate_panel():
    panel_models()
    for name, elements in moving_parts().items():
        write(MODELS / f'{name}.json', model({'particle': PARTS}, elements))


def generate_textures():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    images = {'valve_pipe': valve_pipe(), 'valve_flange': valve_flange(), 'valve_gauge': valve_gauge(), 'parts': parts_sheet()}
    for suffix, (left, right) in VARIANTS.items():
        images['panel_face' + suffix] = panel_face(not left, not right)
    for name, image in images.items():
        image.save(TEXTURES / f'{name}.png')


if __name__ == '__main__':
    generate_textures()
    generate_valve()
    generate_panel()
