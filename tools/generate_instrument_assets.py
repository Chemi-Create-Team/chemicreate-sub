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
from electrolysis_hardware import create_texture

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


def turn(elements, rotate, compose=False):
    """Turn a model about the block centre by an axis permutation, rotating each face's texture with it; `compose` adds to a face's own rotation instead of replacing it."""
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
            if compose:
                value['rotation'] = (value.get('rotation', 0) + turns * 90) % 360
                if not value['rotation']:
                    del value['rotation']
            elif turns:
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




def stainless_recolour(image):
    """Create's copper smart-pipe pixels (green/red < .59) in stainless by brightness; the brass keeps Create's own shading."""
    image = image.copy()
    for y in range(16):
        for x in range(16):
            r, g, b, a = image.getpixel((x, y))
            if a and g / max(r, 1) < .59:
                t = max(0, min(1, ((r * 299 + g * 587 + b * 114) / 1000 - 45) / 115))
                image.putpixel((x, y), tuple(round(lo + (hi - lo) * t) for lo, hi in zip((78, 84, 92), (232, 237, 242))) + (255,))
    return image


def valve_housing():
    """Create's smart_pipe_1 body side (u along the pipe): its brass bands, with the copper middle (u 6..9) replaced by the stainless pipe's 8 px tube strip widened to the body's 10 px."""
    image = stainless_recolour(create_texture('smart_pipe_1', 'RGBA'))
    tube = Image.open(ASSETS / 'textures/block/transport/stainless_steel_pipes.png').convert('RGBA')
    for v, across in enumerate((0, 1, 2, 2, 3, 4, 5, 5, 6, 7)):
        for u in range(6, 10):
            image.putpixel((u, 3 + v), tube.getpixel((across, u)))
    return image


def valve_housing_end():
    """Create's smart_pipe_3 body end ring in dark stainless."""
    return stainless_recolour(create_texture('smart_pipe_3', 'RGBA'))


def valve_diaphragm():
    """The brass diaphragm case: its 12x12 top (u, v 0..11) lit from the north-west and darkening to the rim, then side strips: v 12 the upper shell,
    v 13 the bolted flange, v 14..15 the lower shell."""
    image, d = canvas()
    tones = (BRASS_HI, BRASS_LT, BRASS_MID, BRASS, BRASS_EDGE, BRASS_LO)
    for v in range(12):
        for u in range(12):
            r = math.hypot(u + .5 - 6, v + .5 - 6) / 6
            light = (u + v - 11) / 22
            d.point((u, v), fill=tones[max(0, min(5, round(r * 3.2 + light * 2.4 - .4)))])
    d.rectangle((12, 0, 15, 11), fill=BRASS_LT)
    d.line((0, 12, 15, 12), fill=BRASS_LT)
    d.line((0, 13, 15, 13), fill=BRASS_MID)
    for u in range(2, 16, 4):
        d.point((u, 13), fill=BRASS_EDGE)
    d.line((0, 14, 15, 14), fill=BRASS)
    d.line((0, 15, 15, 15), fill=BRASS_EDGE)
    d.rectangle((12, 4, 15, 7), fill=BRASS_LO)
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


def shaded(start, end, up, side, down, name):
    """A flat-coloured cuboid lit by face from the parts sheet."""
    return box(start, end, '#parts', {face: flat(up if face == 'up' else down if face == 'down' else side) for face in ALL}, name=name)


def stem_elements():
    """Authored at opening 0 in the pipe-along-X frame; the renderer lifts it by STEM_TRAVEL (2 px) inside the yoke window, its brass collar showing the travel."""
    return [shaded((7.5, 14, 7.5), (8.5, 19, 8.5), 'ss_hi', 'ss', 'ss_lo', 'Stem'), shaded((7, 15, 7), (9, 16, 9), 'brass_hi', 'brass_lt', 'brass_edge', 'Collar')]


def valve_elements():
    """Pipe along X, actuator on +Y. The stainless tube and rims are Create's pipe cross-section (8 px tube, 10 px rim of 2 px) in the stainless sprite, so a stainless
    pipe joins it without a seam; the body is Create's smart fluid pipe body as it is (pipe along Z there). On top stands a diaphragm actuator like a process control valve:
    a bonnet, an open two-post yoke round the stem (a moving partial) and a bolted brass diaphragm case. Returns the plain parts and those whose faces carry Create's own rotations."""
    textures = {'pipe': PIPE_TEXTURE, 'housing': NS + 'block/instrument/valve_housing', 'housing_end': NS + 'block/instrument/valve_housing_end',
                'diaphragm': NS + 'block/instrument/valve_diaphragm'}

    def faces(texture, **uv):
        return {name: {'texture': texture, 'uv': window} | ({'rotation': rotation} if rotation else {}) for name, (window, rotation) in uv.items()}

    body = {'from': [3, 3, 3], 'to': [13, 13, 13], 'name': 'Housing',
            'faces': faces('#housing', east=([13, 3, 3, 13], 0), west=([3, 3, 13, 13], 0), up=([13, 3, 3, 13], 270), down=([3, 3, 13, 13], 270))
            | faces('#housing_end', north=([3, 3, 13, 13], 0), south=([3, 3, 13, 13], 0))}
    housing = turn([body], lambda x, y, z: (-z, y, x), True)
    actuator = [shaded((5, 13, 5), (11, 14, 11), 'ss_hi', 'ss_mid', 'ss_lo', 'Bonnet'),
                shaded((5, 14, 7), (6.5, 19, 9), 'ss_mid', 'ss_lo', 'ss_dk', 'YokeLeft'), shaded((9.5, 14, 7), (11, 19, 9), 'ss_mid', 'ss_lo', 'ss_dk', 'YokeRight'),
                shaded((5, 19, 6.5), (11, 20, 9.5), 'ss', 'ss_lo', 'ss_dk', 'YokeTop'),
                box((2, 20, 2), (14, 22, 14), '#diaphragm', {'down': [12, 4, 16, 8]} | {face: [2, 14, 14, 16] for face in SIDES}, name='LowerCase'),
                box((1, 22, 1), (15, 23, 15), '#diaphragm', {'up': [12, 0, 16, 4], 'down': [12, 4, 16, 8]} | {face: [1, 13, 15, 14] for face in SIDES}, name='Flange'),
                box((2, 23, 2), (14, 24, 14), '#diaphragm', {'up': [0, 0, 12, 12]} | {face: [2, 12, 14, 13] for face in SIDES}, name='UpperCase'),
                box((4, 24, 4), (12, 25, 12), '#diaphragm', {'up': [2, 2, 10, 10]} | {face: [4, 12, 12, 13] for face in SIDES}, ('up',) + SIDES, 'Dome')]
    tube = {'from': [0, 4, 4], 'to': [16, 12, 12], 'name': 'Pipe', 'faces': pipe_faces(TUBE_UV)}
    rim_left = {'from': [0, 3, 3], 'to': [2, 13, 13], 'name': 'RimLeft', 'faces': pipe_faces(RIM_UV['west'])}
    rim_right = {'from': [14, 3, 3], 'to': [16, 13, 13], 'name': 'RimRight', 'faces': pipe_faces(RIM_UV['east'])}
    return textures, [tube, rim_left, rim_right] + actuator, housing


def shape_elements():
    """Selection and collision boxes in the same frame: every model element."""
    _, plain, housing = valve_elements()
    return [box(part['from'], part['to'], '#parts', None, ALL) for part in plain + housing]


VALVE_LAYOUTS = {
    'x': lambda x, y, z: (x, y, z),
    'y': lambda x, y, z: (-z, x, -y),
    'z': lambda x, y, z: (z, y, -x),
}


def generate_valve():
    textures, plain, housing = valve_elements()
    shape_path = ASSETS / 'heating_shapes.json'
    shapes = json.loads(shape_path.read_text())
    variants = {}
    for axis, rotate in VALVE_LAYOUTS.items():
        write(MODELS / f'smart_control_pipe_{axis}.json', model(textures | {'particle': textures['housing']}, turn(plain, rotate) + turn(housing, rotate, True)))
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in turn(shape_elements(), rotate)]
        variants[f'axis={axis}'] = {'model': NS + f'block/instrument/smart_control_pipe_{axis}'}
    write(MODELS / 'valve_stem.json', model({'particle': PARTS}, stem_elements()))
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
    images = {'valve_housing': valve_housing(), 'valve_housing_end': valve_housing_end(), 'valve_diaphragm': valve_diaphragm(), 'parts': parts_sheet()}
    for suffix, (left, right) in VARIANTS.items():
        images['panel_face' + suffix] = panel_face(not left, not right)
    for name, image in images.items():
        image.save(TEXTURES / f'{name}.png')


if __name__ == '__main__':
    generate_textures()
    generate_valve()
    generate_panel()
