#!/usr/bin/env python3
"""Draw the smart control pipe and the instrument panel: block models, moving-part partials and 16x16 textures.

Valve models are authored with the actuator on +Y and the pipe along X, then turned for the other axes. Panel models face north;
the front face is 16x16 pixels (x from the viewer's left, y up) and follows InstrumentPanelBlock: a wall plate 4 px deep, or a
slanted desk console whose one face plane is tilted 22.5 degrees up toward the back on a stepped cabinet. Partials are authored on the
wall frame with their pivot at (8, 8, 8) and the face plane at z = 8, so the renderers only translate, turn and scale them.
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
STEEL = NS + 'block/steel_block'
PARTS = NS + 'block/instrument/parts'
PLATE, DESK, TILT, SLAB = 4, 9, 22.5, 2
WALL_Z = 16 - PLATE

STEEL_HI, STEEL_MID, STEEL_LO, STEEL_DK, STEEL_BK = (125, 130, 135), (84, 87, 91), (72, 75, 79), (48, 51, 55), (25, 27, 30)
PANEL, PANEL_BLOB = (58, 61, 66), (51, 54, 59)
BRASS_HI, BRASS, BRASS_LO, BRASS_DK = (200, 166, 92), (160, 124, 62), (112, 82, 40), (66, 48, 27)
CREAM, CREAM_SH, INK = (196, 190, 166), (166, 160, 138), (38, 36, 34)
RED, BLACK, LENS = (172, 52, 44), (20, 20, 22), (214, 218, 214)
CASING_HI, CASING_MID, CASING_LO, CASING_DK = (118, 144, 160), (72, 98, 116), (58, 80, 98), (40, 56, 70)
# Flat colours of the partial sheet: name -> swatch index; each swatch is 4x4 pixels of one colour.
SWATCHES = {'black': BLACK, 'red': RED, 'brass': BRASS, 'brass_hi': BRASS_HI, 'brass_lo': BRASS_LO, 'steel_hi': STEEL_HI,
            'steel': STEEL_MID, 'steel_lo': STEEL_LO, 'steel_dk': STEEL_DK, 'lens': LENS, 'cream': CREAM, 'ink': INK}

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


def steel_tile():
    """Brushed steel: broad 2 px mottling, a lit top edge and a dark lower edge."""
    image, d = canvas()
    for y in range(16):
        for x in range(16):
            tone = STEEL_LO if (x // 2 * 3 + y // 2 * 5) % 7 in (0, 4) else STEEL_MID
            d.point((x, y), fill=tone if y else STEEL_HI)
    d.line((0, 15, 15, 15), fill=STEEL_DK)
    return image


def valve_body():
    """Flange rim and barrel steel: bolts sit on the flange end faces, a lit seam crosses the barrel."""
    image = steel_tile()
    d = ImageDraw.Draw(image)
    d.line((0, 8, 15, 8), fill=STEEL_DK)
    d.line((0, 7, 15, 7), fill=STEEL_HI)
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):
        d.point((x, y), fill=BRASS_HI)
        d.point((x + 1, y), fill=BRASS_LO)
        d.point((x, y + 1), fill=BRASS_LO)
    return image


def valve_casing():
    """The diaphragm casing: row 0 the bolted seam ring, row 2 the cap's lit edge, rows 3..5 the upper casing, rows 7..9 the lower casing."""
    image, d = canvas()
    for y in range(16):
        d.line((0, y, 15, y), fill=CASING_HI if y in (0, 2, 6) else CASING_LO if y == 1 else CASING_MID if y < 10 else CASING_DK)
    for x in range(1, 16, 3):
        d.point((x, 0), fill=BRASS_HI)
    return image


def valve_indicator():
    """The opening plate: a cream dial in tile columns 5..10, rows 6..8, drawn as seen on the north face; the hub is at its bottom centre."""
    image = steel_tile()
    d = ImageDraw.Draw(image)
    d.rectangle((5, 6, 10, 8), fill=CREAM)
    d.line((5, 8, 10, 8), fill=CREAM_SH)
    d.rectangle((4, 5, 11, 9), outline=BRASS_LO)
    d.line((4, 5, 11, 5), fill=BRASS_HI)
    for x, y in ((5, 8), (10, 8), (6, 7), (9, 7), (7, 6), (8, 6)):
        d.point((x, y), fill=INK)
    return image


def parts_sheet():
    image, d = canvas()
    for index, colour in enumerate(SWATCHES.values()):
        x, y = index % 4 * 4, index // 4 * 4
        d.rectangle((x, y, x + 3, y + 3), fill=colour)
    return image


def panel_face(left_open, right_open):
    """The 16x16 front. A side that joins a neighbour has no frame, so a row of panels reads as one board."""
    image, d = canvas()
    for y in range(16):
        for x in range(16):
            d.point((x, y), fill=PANEL_BLOB if (x // 2 + y // 2 * 3) % 5 == 0 else PANEL)
    d.line((0, 0, 15, 0), fill=STEEL_MID)
    d.line((0, 1, 15, 1), fill=STEEL_HI)
    d.line((0, 14, 15, 14), fill=STEEL_LO)
    d.line((0, 15, 15, 15), fill=STEEL_BK)
    if left_open:
        d.line((0, 0, 0, 14), fill=STEEL_MID)
        d.line((1, 1, 1, 13), fill=STEEL_HI)
    if right_open:
        d.line((15, 0, 15, 14), fill=STEEL_BK)
        d.line((14, 2, 14, 13), fill=STEEL_LO)
    # Meter at (8, 10) from the bottom: a 10 px disc whose centre is the corner between pixels (8, 6).
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + .5 - 8, y + .5 - 6)
            if r <= 5:
                d.point((x, y), fill=STEEL_HI if r > 4 and x + y < 14 else STEEL_MID if r > 4 else CREAM_SH if x + y > 14 and r > 3.2 else CREAM)
    for step in range(21):
        major = step % 5 == 0
        if major or step % 2 == 0:
            angle = math.radians(-120 + 12 * step)
            for r in (2.6, 3.2) if major else (3.2,):
                d.point((math.floor(8 + r * math.sin(angle)), math.floor(6 - r * math.cos(angle))), fill=INK)
    # Mode knob (3, 3): the four corner pixels of the cap carry the marks, LEVEL, RATIO, TEMP, PRESS clockwise from the top left.
    for x, y in ((1, 11), (4, 11), (4, 14), (1, 14)):
        d.point((x, y), fill=BRASS)
    # AUTO toggle (8, 3): the lit top row is AUTO, the dark bottom row MANUAL.
    d.rectangle((6, 11, 9, 14), fill=STEEL_DK)
    d.line((6, 11, 9, 11), fill=BRASS)
    d.line((6, 14, 9, 14), fill=STEEL_BK)
    # ACTION switch (13, 3): AUTO at the left end, REVERSE at the right end, DIRECT at the centre.
    d.rectangle((11, 11, 14, 14), fill=STEEL_DK)
    d.point((11, 11), fill=BRASS)
    d.point((14, 11), fill=BRASS)
    d.line((12, 11, 13, 11), fill=STEEL_LO)
    d.line((11, 14, 14, 14), fill=STEEL_BK)
    # Lamp (13, 14): a dark bezel under the lens.
    d.rectangle((11, 0, 14, 3), fill=STEEL_BK)
    d.rectangle((12, 1, 13, 2), fill=STEEL_DK)
    return image


def cabinet_tile():
    """The desk's front and the back board's top: a steel panel with a seam and two brass screws."""
    image = steel_tile()
    d = ImageDraw.Draw(image)
    d.line((0, 0, 15, 0), fill=STEEL_HI)
    d.line((0, 15, 15, 15), fill=STEEL_BK)
    d.line((0, 8, 15, 8), fill=STEEL_DK)
    d.line((0, 9, 15, 9), fill=STEEL_LO)
    for x in (2, 13):
        d.point((x, 4), fill=BRASS)
        d.point((x, 12), fill=BRASS_LO)
    return image


# ---------------------------------------------------------------- smart control pipe

def valve_elements():
    """Pipe along X with the actuator on +Y: Create-sized 8 px tube ends between flanges, a lower 10 px valve body, bonnet, two yoke posts,
    the opening plate on a bracket and a 12 px two-part diaphragm casing with a bolted seam ring."""
    textures = {'body': NS + 'block/instrument/valve_body', 'casing': NS + 'block/instrument/valve_casing',
                'plate': NS + 'block/instrument/valve_indicator'}

    def casing(start, end, rows, name):
        window = [0, rows[0], 16, rows[1]]
        return box(start, end, '#casing', {face: window for face in ('north', 'south', 'east', 'west')} | {'up': [3, 3, 13, 5]},
                   ('north', 'south', 'east', 'west', 'up'), name)

    pipe = [box((0, 3, 3), (2, 13, 13), '#body', name='FlangeLeft'), box((14, 3, 3), (16, 13, 13), '#body', name='FlangeRight'),
            box((2, 4, 4), (4, 12, 12), '#body', name='PipeLeft'), box((12, 4, 4), (14, 12, 12), '#body', name='PipeRight'),
            box((4, 4, 4), (12, 10.5, 12), '#body', name='Body'),
            swatch((2, 3.75, 3.75), (3, 12.25, 12.25), 'brass', ('up', 'down', 'north', 'south'), 'CollarLeft'),
            swatch((13, 3.75, 3.75), (14, 12.25, 12.25), 'brass', ('up', 'down', 'north', 'south'), 'CollarRight'),
            swatch((5, 10.5, 5), (11, 11.3, 11), 'steel_hi', name='Bonnet')]
    yoke = [swatch((6.5, 11.3, z), (9.5, 13, z + 1.2), 'steel_hi', name='Yoke') for z in (5.2, 9.6)]
    bracket = [swatch((7.25, 11.3, 1.4), (8.75, 12, 5.2), 'steel_lo', name='PlateArm')]
    plate = [box((5, 10.5, .8), (11, 13.5, 1.4), '#plate', uv={'north': [5, 6, 11, 9]}, name='IndicatorPlate')]
    dome = [casing((2, 13, 2), (14, 14.2, 14), (7, 8.2), 'DiaphragmLower'), casing((1.5, 14.2, 1.5), (14.5, 14.8, 14.5), (0, .6), 'SeamRing'),
            casing((3, 14.8, 3), (13, 15.6, 13), (3, 3.8), 'DiaphragmUpper'), casing((5, 15.6, 5), (11, 16, 11), (2, 2.4), 'DiaphragmCap')]
    return textures, pipe + yoke + bracket + plate + dome


def stem_elements():
    """Authored at opening 0 in the pipe-along-X frame; the renderer lifts it 0..3 px, so the rod stays hidden below the bonnet and in the casing."""
    return [swatch((7.5, 8, 7.5), (8.5, 12.8, 8.5), 'steel', name='StemRod'), swatch((7, 11.4, 7), (9, 12, 9), 'brass', name='StemCollar')]


def needle_elements():
    """The indicator needle, hub at (8, 10.9) on the plate, pointing up: the renderer turns it about Z."""
    return [swatch((7.75, 10.9, .4), (8.25, 13.1, .8), 'red', name='Needle'), swatch((7.4, 10.5, .3), (8.6, 11.3, .8), 'brass_hi', name='Hub')]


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
        write(MODELS / f'smart_control_pipe_{axis}.json', model(textures | {'particle': textures['body']}, parts))
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in parts]
        variants[f'axis={axis}'] = {'model': NS + f'block/instrument/smart_control_pipe_{axis}'}
    write(MODELS / 'valve_stem.json', model({'particle': PARTS}, stem_elements()))
    write(MODELS / 'valve_needle.json', model({'particle': PARTS}, needle_elements()))
    write(shape_path, shapes)
    write(ASSETS / 'blockstates/smart_control_pipe.json', {'variants': variants})
    write(ASSETS / 'models/item/smart_control_pipe.json', {'parent': NS + 'block/instrument/smart_control_pipe_x'})


# ---------------------------------------------------------------- instrument panel

VARIANTS = {'': (False, False), '_left': (True, False), '_right': (False, True), '_both': (True, True)}  # (left, right) joined


CABINET_BACK = round(SLAB * math.sin(math.radians(TILT)) + 16 * math.cos(math.radians(TILT)), 3)


def cabinet_steps():
    """The cabinet is stepped under the face slab; each step's top meets the slab's underside at the step's back, hidden inside the slab."""
    tilt = math.radians(TILT)
    ends = (4, 8, 12, CABINET_BACK)
    return [(z0, z1, round(DESK - SLAB * math.cos(tilt) + (z1 - SLAB * math.sin(tilt)) * math.tan(tilt), 3)) for z0, z1 in zip((0,) + ends, ends)]


def tilted(element):
    """Elements of the floor console are authored flat on the face plane and leaned back about the face's front edge."""
    element['rotation'] = {'origin': [8, DESK, 0], 'axis': 'x', 'angle': -TILT}
    return element


def surface(floor, u0, v0, u1, v1, low, high, colour, name=None, faces=ALL):
    """A cuboid on the front face: face pixels u0..u1 from the viewer's left, v0..v1 from the bottom, standing low..high px off it."""
    x0, x1 = 16 - u1, 16 - u0
    if not floor:
        return swatch((x0, v0, WALL_Z - high), (x1, v1, WALL_Z - low), colour, faces, name)
    return tilted(swatch((x0, DESK + low, v0), (x1, DESK + high, v1), colour, faces, name))


def controls(floor):
    """Static parts of the controls: dial hub, knob cap, switch plates and the lamp bezel."""
    return [surface(floor, 7, 9, 9, 11, 0, 1, 'brass', 'DialHub'),
            surface(floor, 1, 2, 5, 4, 0, .75, 'steel_hi', 'KnobCapAcross'), surface(floor, 2, 1, 4, 5, 0, .75, 'steel_hi', 'KnobCapUp'),
            surface(floor, 6, 1, 10, 5, 0, .25, 'steel_lo', 'TogglePlate'), surface(floor, 11, 1, 15, 5, 0, .25, 'steel_lo', 'SwitchPlate'),
            surface(floor, 11, 12, 15, 16, 0, .5, 'steel_dk', 'LampBezel')]


def rails(floor, left_joined, right_joined):
    """Top and bottom rails run the whole board; a side rail shows only on a side with no neighbour."""
    def strip(start, end, window, faces, name, up=None):
        uv = {face: window for face in faces} | ({'up': up} if up else {})
        return box(start, end, '#face', uv, faces, name)

    def face(u0, v0, u1, v1):
        return [u0, 16 - v1, u1, 16 - v0]

    if not floor:
        out = [strip((0, 15, WALL_Z - .25), (16, 16, WALL_Z), face(0, 15, 16, 16), ('north', 'up'), 'RailTop'),
               strip((0, 0, WALL_Z - .25), (16, 1, WALL_Z), face(0, 0, 16, 1), ('north', 'down'), 'RailBottom')]
        if not left_joined:
            out.append(strip((15, 0, WALL_Z - .25), (16, 16, WALL_Z), face(0, 0, 1, 16), ('north', 'east'), 'RailLeft'))
        if not right_joined:
            out.append(strip((0, 0, WALL_Z - .25), (1, 16, WALL_Z), face(15, 0, 16, 16), ('north', 'west'), 'RailRight'))
        return out
    out = [strip((0, DESK, 15), (16, DESK + .5, 16), face(0, 15, 16, 16), ('north', 'up'), 'RailTop'),
           strip((0, DESK, 0), (16, DESK + .25, 1), face(0, 0, 16, 1), ('up', 'north'), 'RailBottom', [16, 16, 0, 15])]
    if not left_joined:
        out.append(strip((15, DESK, 0), (16, DESK + .25, 16), face(0, 0, 1, 16), ('up', 'east'), 'RailLeft', [1, 16, 0, 0]))
    if not right_joined:
        out.append(strip((0, DESK, 0), (1, DESK + .25, 16), face(15, 0, 16, 16), ('up', 'west'), 'RailRight', [16, 16, 15, 0]))
    return [tilted(rail) for rail in out]


def panel(floor, left_joined, right_joined):
    steel = {f: '#steel' for f in ALL}
    sides = {'east': not left_joined, 'west': not right_joined}
    if not floor:
        body = box((0, 0, WALL_Z), (16, 16, 16), steel | {'north': '#face'}, {'north': [0, 0, 16, 16]}, [f for f in ALL if sides.get(f, True)], 'Plate')
        elements = [body]
    else:
        keep = [f for f in ALL if sides.get(f, True)]
        slab = box((0, DESK - SLAB, 0), (16, DESK, 16), steel | {'up': '#face'}, {'up': [16, 16, 0, 0]}, keep, 'Face')
        elements = [tilted(slab)] + [box((0, 0, z0), (16, top, z1), steel | {'north': '#cabinet'}, {'north': [0, 0, 16, 8]} if z0 == 0 else None,
                                         [f for f in keep if f != 'south' and (z0 == 0 or f != 'north')], f'Cabinet{index}')
                                     for index, (z0, z1, top) in enumerate(cabinet_steps())]
        elements.append(box((0, 0, CABINET_BACK), (16, 16, 16), steel, None, [f for f in keep if f != 'north'], 'Back'))
    return elements + rails(floor, left_joined, right_joined) + controls(floor)


def panel_models():
    textures = {'steel': STEEL, 'cabinet': NS + 'block/instrument/cabinet', 'particle': STEEL}
    variants = {}
    for kind in ('floor', 'wall'):
        for suffix, (left, right) in VARIANTS.items():
            elements = panel(kind == 'floor', left, right)
            write(MODELS / f'instrument_panel_{kind}{suffix}.json', model(textures | {'face': NS + 'block/instrument/panel_face' + suffix}, elements))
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
    write(ASSETS / 'models/item/instrument_panel.json', {'parent': NS + 'block/instrument/instrument_panel_wall'})


def moving_parts():
    """Partials on the wall frame: pivot (8, 8, 8), face plane z = 8, standing out toward -z."""
    def bar(width, start, end, low, high, colour, name):
        return swatch((8 - width / 2, 8 + start, 8 - high), (8 + width / 2, 8 + end, 8 - low), colour, name=name)

    lever = [swatch((7.6, 7.6, 6.2), (8.4, 8.4, 8), 'steel_hi', name='LeverShaft'), swatch((7.2, 7.2, 5.4), (8.8, 8.8, 6.2), 'brass_hi', name='LeverBall')]
    lens = [swatch((6.5, 6.5, 7.4), (9.5, 9.5, 8), 'lens', name='Lens')]
    return {'needle_black': [bar(1, 0, 1, .5, .9, 'black', 'NeedleBlack')], 'needle_red': [bar(1, 0, 1, .2, .5, 'red', 'NeedleRed')],
            'knob_pointer': [bar(.8, 0, 1.6, .75, 1.3, 'brass_hi', 'KnobPointer')], 'toggle_lever': lever, 'switch_lever': lever, 'lamp_lens': lens}


def generate_panel():
    panel_models()
    for name, elements in moving_parts().items():
        write(MODELS / f'{name}.json', model({'particle': PARTS}, elements))


def generate_textures():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    images = {'valve_body': valve_body(), 'valve_casing': valve_casing(), 'valve_indicator': valve_indicator(), 'parts': parts_sheet(),
              'cabinet': cabinet_tile()}
    for suffix, (left, right) in VARIANTS.items():
        images['panel_face' + suffix] = panel_face(not left, not right)
    for name, image in images.items():
        image.save(TEXTURES / f'{name}.png')


if __name__ == '__main__':
    generate_textures()
    generate_valve()
    generate_panel()
