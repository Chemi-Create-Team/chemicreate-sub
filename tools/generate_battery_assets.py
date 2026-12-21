#!/usr/bin/env python3
"""Generate the lead-acid battery block, state and item models."""
import json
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


def terminal_model():
    cell = casing_model(lidded=True)
    cell['textures']['lid'] = FRAME
    # CEE block_single: retain the top, upper two-pixel side strip and both posts.
    # Extend the lid depth from 8 to 16, keeping the original centered post positions.
    lid = box((0, 14, 0), (16, 16, 16), 'lid')
    for face, uv in (('north', [0, 6, 8, 7]), ('south', [0, 6, 8, 7]),
                     ('east', [9, 6, 13, 7]), ('west', [9, 6, 13, 7]),
                     ('up', [0, 1.5, 8, 5.5]), ('down', [0, 12, 8, 16])):
        lid['faces'][face]['uv'] = uv
        if face in ('up', 'down'):
            lid['faces'][face]['rotation'] = 180
    cell['elements'].append(lid)
    for x in (4, 12):
        post = box((x - 2, 16, 6), (x + 2, 18, 10), 'lid')
        for face in FACES:
            if face in ('up', 'down'):
                post['faces'][face].update(uv=[8.5, 2, 10.5, 4], rotation=180)
            elif face in ('north', 'south'):
                post['faces'][face]['uv'] = [10.5, 2, 8.5, 1]
            else:
                post['faces'][face]['uv'] = [8.5, 2, 10.5, 1]
        cell['elements'].append(post)
    return cell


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
