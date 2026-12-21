#!/usr/bin/env python3
"""Generate the lead-acid battery block, state and item models."""
import json
from copy import deepcopy
from pathlib import Path

A = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
NS = 'create_kombinat:'
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
FRAME = NS + 'block/accumulator'
METAL = NS + 'block/stainless_steel_block'


def box(start, end, material, faces=FACES):
    return {'from': list(start), 'to': list(end),
            'faces': {face: {'texture': '#' + material} for face in faces}}


def frame_box(start, end):
    element = box(start, end, 'frame')
    width, height, depth = (b - a for a, b in zip(start, end))
    for face, data in element['faces'].items():
        if face in ('up', 'down'):
            data['uv'] = [0, 12, width / 2, 12 + min(depth / 2, 4)]
        else:
            span = width if face in ('north', 'south') else depth
            data['uv'] = [0, 6, span / 2, 6 + min(height / 2, 5.5)]
    return element


def model(textures, elements, cutout=False):
    result = {'parent': 'minecraft:block/block', 'textures': textures, 'elements': elements}
    if cutout:
        result['render_type'] = 'minecraft:cutout'
        result['ambientocclusion'] = False
    return result


def casing_model(lidded=False):
    textures = {'particle': FRAME, 'frame': FRAME, 'glass': 'minecraft:block/glass',
                'positive': 'minecraft:block/brown_terracotta',
                'negative': 'minecraft:block/light_gray_concrete', 'bus': METAL}
    elements = []
    # Two-pixel perimeter rims and four corner uprights.
    for y in ((0,) if lidded else (0, 14)):
        for z in (0, 14):
            elements.append(frame_box((0, y, z), (16, y + 2, z + 2)))
        for x in (0, 14):
            elements.append(frame_box((x, y, 2), (x + 2, y + 2, 14)))
    for x in (0, 14):
        for z in (0, 14):
            elements.append(frame_box((x, 2, z), (x + 2, 14, z + 2)))

    # One exterior glass face per opening, so the clear pixels expose the electrodes.
    for z, face in ((0, 'north'), (15, 'south')):
        elements.append(box((2, 2, z), (14, 14, z + 1), 'glass', (face,)))
    for x, face in ((0, 'west'), (15, 'east')):
        elements.append(box((x, 2, 2), (x + 1, 14, 14), 'glass', (face,)))
    elements.append(box((2, 0, 2), (14, 1, 14), 'glass', ('down',)))
    if not lidded:
        elements.append(box((2, 15, 2), (14, 16, 14), 'glass', ('up',)))

    # Insulating seats hold six alternating plates. Each set has its own tab and bus.
    for z in (4, 11):
        elements.append(frame_box((2, 1, z), (14, 2, z + 1)))
    for index, x in enumerate(range(3, 14, 2)):
        material = 'positive' if index % 2 == 0 else 'negative'
        z = 3 if index % 2 == 0 else 12
        elements.append(box((x, 2, 3), (x + 1, 12, 13), material))
        elements.append(box((x, 12, z), (x + 1, 13, z + 1), material))
    for z in (3, 12):
        elements.append(box((2, 13, z), (14, 14, z + 1), 'bus'))
    for element in elements:
        for face in element['faces'].values():
            if face['texture'] == '#glass':
                face['uv'] = [0, 0, 16, 16]
    return model(textures, elements, cutout=True)


def slice_body(body, start, end):
    element = deepcopy(body)
    element.update({'from': list(start), 'to': list(end)})
    left, _, front = body['from']
    right, top, back = body['to']
    x0, y0, z0 = start
    x1, y1, z1 = end
    # UV offsets follow Minecraft's face orientation and the source's 180-degree top/bottom rotations.
    offsets = {
        'north': (right - x1, top - y1, right - x0, top - y0),
        'south': (x0 - left, top - y1, x1 - left, top - y0),
        'east': (back - z1, top - y1, back - z0, top - y0),
        'west': (z0 - front, top - y1, z1 - front, top - y0),
        'up': (right - x1, back - z1, right - x0, back - z0),
        'down': (right - x1, z0 - front, right - x0, z1 - front),
    }
    for face, data in element['faces'].items():
        u, v, _, _ = body['faces'][face]['uv']
        u0, v0, u1, v1 = offsets[face]
        cropped_uv = [u + u0 / 2, v + v0 / 2, u + u1 / 2, v + v1 / 2]
        if cropped_uv != data['uv']:
            data['uv'] = cropped_uv
    return element


def terminal_model():
    source = json.loads((Path(__file__).resolve().parent / 'data/cee_accumulator_single.json').read_text(encoding='utf8'))
    body, *posts = source['elements']
    textures = {'particle': FRAME, '0': FRAME, 'glass': 'minecraft:block/glass',
                'positive': 'minecraft:block/brown_terracotta',
                'negative': 'minecraft:block/light_gray_concrete'}

    # The original body is sliced on its one-pixel grid, keeping the atlas continuous.
    elements = [slice_body(body, (0, 9, 4), (16, 11, 12)),
                slice_body(body, (0, 0, 4), (16, 1, 12))]
    elements[1]['faces']['up'] = deepcopy(body['faces']['down'])
    for x in (0, 15):
        for z in (4, 11):
            elements.append(slice_body(body, (x, 1, z), (x + 1, 9, z + 1)))

    # Inset, single-sided cutout panes expose the six plates between the rims.
    for z, face in ((5, 'north'), (10, 'south')):
        elements.append(box((1, 1, z), (15, 9, z + 1), 'glass', (face,)))
    for x, face in ((1, 'west'), (14, 'east')):
        elements.append(box((x, 1, 5), (x + 1, 9, 11), 'glass', (face,)))
    for pane in elements[-4:]:
        for face in pane['faces'].values():
            face['uv'] = [0, 0, 16, 16]
    for index, x in enumerate(range(3, 14, 2)):
        material = 'positive' if index % 2 == 0 else 'negative'
        elements.append(box((x, 1, 6), (x + 1, 9, 10), material))

    elements.extend(posts)
    return model(textures, elements, cutout=True)


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + '\n', encoding='utf8')


def generate():
    for part, block_model in (('casing', casing_model()), ('terminal', terminal_model())):
        name = 'lead_acid_battery_' + part
        reference = NS + 'block/' + name
        if part == 'terminal':
            variants = {f'facing={facing}': {'model': reference, **({'y': y} if y else {})}
                        for facing, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}
        else:
            variants = {'': {'model': reference}}
        write(A / 'models/block' / f'{name}.json', block_model)
        write(A / 'models/item' / f'{name}.json', {'parent': reference})
        write(A / 'blockstates' / f'{name}.json', {'variants': variants})


if __name__ == '__main__':
    generate()
