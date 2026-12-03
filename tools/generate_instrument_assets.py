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


def valve_gauge():
    """The opening dial as seen from its front: a 5x5 cream face in tile (5..9, 5..9) with tick marks for closed, half and open (red); the hub is its centre."""
    image, d = canvas()
    d.rectangle((5, 5, 9, 9), fill=CREAM)
    d.line((5, 9, 9, 9), fill=CREAM_SH)
    for x, y, colour in ((5, 6, INK), (7, 5, INK), (9, 6, RED)):
        d.point((x, y), fill=colour)
    return image


STAINLESS_HI, STAINLESS, STAINLESS_MID, STAINLESS_LO, STAINLESS_DK = (215, 222, 230), (186, 194, 203), (165, 173, 183), (146, 153, 163), (112, 119, 128)


def valve_housing():
    """The 10x10 body faces along the pipe (uv 3..13): a stainless barrel between two brass bands, like Create's smart fluid pipe body."""
    image, d = canvas()
    shade = [STAINLESS_DK, STAINLESS_HI, STAINLESS_HI, STAINLESS, STAINLESS, STAINLESS_MID, STAINLESS_MID, STAINLESS_LO, STAINLESS_LO, STAINLESS_DK]
    bands = {3: BRASS_LT, 4: BRASS_HI, 11: BRASS_HI, 12: BRASS_LT}
    for v in range(3, 13):
        for u in range(3, 13):
            colour = bands.get(u, shade[v - 3])
            if u in bands and v in (3, 12):
                colour = BRASS_MID
            d.point((u, v), fill=colour)
    return image


def valve_housing_end():
    """The body's end faces round the pipe (uv 3..13): a stainless frame with a brass edge."""
    image, d = canvas()
    d.rectangle((3, 3, 12, 12), fill=BRASS_LT)
    d.rectangle((4, 4, 11, 11), fill=STAINLESS)
    d.line((4, 4, 11, 4), fill=STAINLESS_HI)
    d.rectangle((5, 5, 10, 10), fill=STAINLESS_DK)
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


def tinted(start, end, up, side, down=None, front=None, name=None, faces=ALL):
    """A flat-coloured cuboid lit by face: `up` on top, `side` round it, `down` below, `front` (default `side`) on the north face."""
    colours = {face: side for face in ALL} | {'up': up, 'down': down or side, 'north': front or side}
    return box(start, end, '#parts', {face: flat(colours[face]) for face in faces}, faces, name)


def octagon(centre, half, chamfer, lo, hi, front, side, back, axis, name):
    """A round-looking disc of three boxes about `centre` (a, b): plan half-width `half` with corners cut by `chamfer`, standing lo..hi along `axis` (y: front is up, z: front is north)."""
    (a, b), inner = centre, half - chamfer
    parts = []
    for index, (a0, a1, b0, b1) in enumerate(((-half, half, -inner, inner), (-inner, inner, inner, half), (-inner, inner, -half, -inner))):
        if axis == 'y':
            parts.append(tinted((a + a0, lo, b + b0), (a + a1, hi, b + b1), front, side, back, name=f'{name}{index}'))
        else:
            parts.append(tinted((a + a0, b + b0, lo), (a + a1, b + b1, hi), side, side, side, front, f'{name}{index}'))
            parts[-1]['faces']['south'] = {'texture': '#parts', 'uv': flat(back)}
    return parts


def valve_elements():
    """Pipe along X, actuator on +Y, gauge on -Z. The stainless tube and rims are Create's pipe cross-section (8 px tube, 10 px rim of 2 px) in the stainless sprite, so a
    stainless pipe joins it without a seam. A 10 px stainless body between brass bands swells the middle like Create's smart fluid pipe, a 3 px diaphragm dish crowns the stem on top and the round dial sits on the front."""
    textures = {'pipe': PIPE_TEXTURE, 'gold': GOLD, 'gauge': NS + 'block/instrument/valve_gauge', 'housing': NS + 'block/instrument/valve_housing',
                'housing_end': NS + 'block/instrument/valve_housing_end'}

    tube = {'from': [0, 4, 4], 'to': [16, 12, 12], 'name': 'Pipe', 'faces': pipe_faces(TUBE_UV)}
    rim_left = {'from': [0, 3, 3], 'to': [2, 13, 13], 'name': 'RimLeft', 'faces': pipe_faces(RIM_UV['west'])}
    rim_right = {'from': [14, 3, 3], 'to': [16, 13, 13], 'name': 'RimRight', 'faces': pipe_faces(RIM_UV['east'])}
    dial = box((5.5, 5.5, 2.1), (10.5, 10.5, 2.2), {name: '#parts' for name in ALL} | {'north': '#gauge'}, {name: flat('brass_lo') for name in ALL} | {'north': [5, 5, 10, 10]}, name='Dial')
    bars = [tinted((5, 10.5, 1.8), (11, 11.5, 2.2), 'brass_hi', 'brass_lt', 'brass', 'brass_hi', 'BezelTop'),
            tinted((5, 4.5, 1.8), (11, 5.5, 2.2), 'brass_hi', 'brass_lt', 'brass', 'brass_hi', 'BezelBottom'),
            tinted((10.5, 5, 1.8), (11.5, 11, 2.2), 'brass_hi', 'brass_lt', 'brass', 'brass_hi', 'BezelLeft'),
            tinted((4.5, 5, 1.8), (5.5, 11, 2.2), 'brass_hi', 'brass_lt', 'brass', 'brass_hi', 'BezelRight')]
    gauge = octagon((8, 8), 3.5, 1, 2.2, 3, 'ss_mid', 'ss_lo', 'ss_mid', 'z', 'GaugeBase') + bars + [dial]
    dish = (octagon((8, 8), 5, 1.5, 14.5, 15, 'brass_lt', 'brass_mid', 'brass', 'y', 'DishRim') + octagon((8, 8), 4.5, 1.5, 15, 15.6, 'ss_hi', 'ss', 'ss_lo', 'y', 'DishShell')
            + octagon((8, 8), 3, 1, 15.6, 16, 'brass_hi', 'brass_lt', 'brass', 'y', 'DishCap'))
    parts = [tube, rim_left, rim_right,
             box((3, 3, 3), (13, 13, 13), {name: '#housing' for name in ('north', 'south', 'up', 'down')} | {'west': '#housing_end', 'east': '#housing_end'},
                 {name: [3, 3, 13, 13] for name in ALL}, name='Housing'),
             tinted((5.5, 13, 7), (6.5, 14.5, 9), 'ss', 'ss_lo', name='YokeLeft'), tinted((9.5, 13, 7), (10.5, 14.5, 9), 'ss', 'ss_lo', name='YokeRight')]
    return textures, parts + dish + gauge


def stem_elements():
    """Authored at opening 0 in the pipe-along-X frame; the renderer lifts it by STEM_TRAVEL (1.25 px), so the collar ends inside the dish."""
    return [tinted((7.4, 12.6, 7.4), (8.6, 14.4, 8.6), 'brass_hi', 'brass_lt', name='StemRod'), tinted((6.6, 13.1, 6.6), (9.4, 13.6, 9.4), 'brass_lt', 'brass', 'brass_edge', name='StemCollar')]


def needle_elements():
    """The gauge needle, hub at (8, 8) on the dial, pointing up: the renderer turns it about Z."""
    return [tinted((7.75, 8, 1.85), (8.25, 10.4, 2.0), 'red', 'red', name='Needle'), tinted((7.4, 7.4, 1.85), (8.6, 8.6, 2.05), 'brass_hi', 'brass_lt', name='Hub')]


def shape_elements():
    """Selection and collision boxes in the same frame: the tube and rims, the clamp, the stem and dish, and the dial."""
    return [box(start, end, '#parts', None, ALL) for start, end in (((0, 4, 4), (16, 12, 12)), ((0, 3, 3), (2, 13, 13)), ((14, 3, 3), (16, 13, 13)), ((3, 3, 3), (13, 13, 13)),
                                                                   ((5.5, 13, 6.5), (10.5, 14.5, 9.5)), ((3, 14.5, 3), (13, 16, 13)), ((4.5, 4.5, 1.8), (11.5, 11.5, 3)))]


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
        write(MODELS / f'smart_control_pipe_{axis}.json', model(textures | {'particle': textures['gold']}, turn(elements, rotate)))
        shapes['smart_control_pipe/' + axis] = [part['from'] + part['to'] for part in turn(shape_elements(), rotate)]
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
    images = {'valve_gauge': valve_gauge(), 'valve_housing': valve_housing(), 'valve_housing_end': valve_housing_end(), 'parts': parts_sheet()}
    for suffix, (left, right) in VARIANTS.items():
        images['panel_face' + suffix] = panel_face(not left, not right)
    for name, image in images.items():
        image.save(TEXTURES / f'{name}.png')


if __name__ == '__main__':
    generate_textures()
    generate_valve()
    generate_panel()
