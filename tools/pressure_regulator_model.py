"""Generate the reducer's fixed casting, adjusting screw, valve stem and inventory model."""
import json
import random
from PIL import Image
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
TEX = 'create_kombinat:block/pressure/regulator'
SIDES = ('west', 'east', 'north', 'south', 'up', 'down')


# Each strip represents a separate surface, at the same resolution as the dish.
STRIPS = {0: (0, 10), 1: (10, 3), 2: (13, 3), 4: (16, 3), 7: (19, 4),
          9: (23, 3), 10: (26, 2), 3: (28, 1), 5: (29, 3)}


def texture():
    rng = random.Random(62)
    dish = Image.open(ROOT/'textures/block/instrument/valve_dish.png').convert('RGB')
    brass = sorted(rgb for _, rgb in dish.getcolors(1024))
    assert len(brass) == 8
    steel = [(78,77,73), (96,97,92), (121,122,115), (158,159,150),
             (185,185,173), (207,207,194), (225,224,207), (244,241,221)]
    atlas = Image.new('RGB', (32, 32))
    # Raised lip, reflection down the curved face, occlusion at the collar.
    profiles = {0: [6,4,2,1,2,3,3,3,2,0], 1: [6,4,1], 2: [4,2,0],
                4: [6,4,1], 7: [4,6,5,2], 9: [3,2,0], 10: [1,0], 3: [0], 5: [5,6,4]}
    for part, (start, height) in STRIPS.items():
        palette = steel if part in (7, 9, 3) else brass
        for y in range(height):
            for x in range(32):
                reflection = (-1, 0, 2, 1, 0, 0, -1, -1)[x % 8]
                value = profiles[part][y] + reflection + rng.choice((-1, 0, 0, 1))
                atlas.putpixel((x, start+y), palette[max(0, min(7, value))])
    atlas.save(ROOT/'textures/block/pressure/regulator.png')


def save(name, elements, textures=None):
    model = {'parent': 'minecraft:block/block', 'textures': {'particle': TEX, 'metal': TEX}, 'elements': elements}
    if textures:
        model['textures'].update(textures)
    (ROOT/f'models/{name}.json').write_text(json.dumps(model, separators=(',', ':'))+'\n')


def box(parts, a, b, colour, angle=0, axis='y', origin=(8, 8, 8)):
    faces = {}
    for side in SIDES:
        strip = colour
        if colour not in (3, 7, 9):
            if side == 'up':
                strip = 5
            elif side == 'down':
                strip = 10
        row, height = STRIPS[strip]
        u = (SIDES.index(side) % 4) * 8
        width = 8
        if side in ('north', 'south', 'east', 'west'):
            axis_index = 2 if side in ('east', 'west') else 0
            span = b[axis_index] - a[axis_index]
            width = max(1, round(span * 2))
            u += (8 - width) // 2
            if angle:
                u += 8
            u = min(32 - width, max(0, u))
        faces[side] = {'texture': '#metal', 'uv': [u/2, row/2, (u+width)/2, (row+height)/2]}
    e = {'from': a, 'to': b, 'faces': faces}
    if angle:
        e['rotation'] = {'origin': origin, 'axis': axis, 'angle': angle}
    parts.append(e)
    return e


def round_part(parts, y, top, r, colour, x=8, z=8):
    for i, (rx, rz, angle) in enumerate(((r, .415*r, 0), (.415*r, r, 0), (r, .415*r, 45), (.415*r, r, 45))):
        box(parts, [x-rx, y+i*.005, z-rz], [x+rx, top-i*.005, z+rz], colour, angle, 'y', (x, y, z))


def generate():
    texture()
    body, screw, stem = [], [], []
    smart = json.loads((ROOT/'models/block/instrument/smart_control_pipe_parts_z.json').read_text())
    names = ('Pipe', 'RimLeft', 'RimRight', 'Body', 'BodyBottom', 'FlangeLeft', 'FlangeRight')
    body.extend(e for e in smart['elements'] if e.get('name') in names)
    assert len(body) == len(names)
    textures = {f['texture'][1:]: smart['textures'][f['texture'][1:]] for e in body for f in e['faces'].values()}
    box(body, [5,12.5,5], [11,13.55,11], 2)
    box(stem, [5.35,13,5.35], [10.65,14.55,10.65], 9)
    round_part(body, 14, 17.7, 3.3, 0)
    round_part(body, 15, 16.5, 3.36, 7)
    round_part(body, 17.7, 18.45, 2.72, 1)
    round_part(body, 18.45, 19, 1.85, 9)
    round_part(body, 19, 19.65, 1.52, 4)
    box(screw, [7.35,19,7.35], [8.65,21.2,8.65], 10)
    for y in (19.8, 20.2, 20.6):
        box(screw, [7.2,y,7.2], [8.8,y+.16,8.8], 4)
    box(screw, [6.45,21,6.45], [9.55,22,9.55], 4)
    box(screw, [6.6,22,7.8], [9.4,22.04,8.2], 3)
    save('block/pressure/pressure_reducing_valve', body, textures)
    save('block/pressure/regulator_screw', screw)
    save('block/pressure/regulator_stem', stem)
    save('item/pressure_reducing_valve', body + screw + stem, textures)


if __name__ == '__main__':
    generate()
