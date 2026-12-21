#!/usr/bin/env python3
"""Generate the original lead-acid battery block, state and item models."""
import json
from pathlib import Path

A = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
NS = 'create_kombinat:'
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
FRAME = 'minecraft:block/gray_concrete'
DARK = 'minecraft:block/black_concrete'
METAL = NS + 'block/stainless_steel_block'


def box(start, end, material, faces=FACES):
    return {'from': list(start), 'to': list(end),
            'faces': {face: {'texture': '#' + material} for face in faces}}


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
            elements.append(box((0, y, z), (16, y + 2, z + 2), 'frame'))
        for x in (0, 14):
            elements.append(box((x, y, 2), (x + 2, y + 2, 14), 'frame'))
    for x in (0, 14):
        for z in (0, 14):
            elements.append(box((x, 2, z), (x + 2, 14, z + 2), 'frame'))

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
        elements.append(box((2, 1, z), (14, 2, z + 1), 'frame'))
    for index, x in enumerate(range(3, 14, 2)):
        material = 'positive' if index % 2 == 0 else 'negative'
        z = 3 if index % 2 == 0 else 12
        elements.append(box((x, 2, 3), (x + 1, 12, 13), material))
        elements.append(box((x, 12, z), (x + 1, 13, z + 1), material))
    for z in (3, 12):
        elements.append(box((2, 13, z), (14, 14, z + 1), 'bus'))
    for element in elements:
        if lidded:
            for point in ('from', 'to'):
                element[point][1] *= 12 / 14
        for face in element['faces'].values():
            if face['texture'] == '#glass':
                face['uv'] = [0, 0, 16, 16]
    return model(textures, elements, cutout=True)


def terminal_model():
    cell = casing_model(lidded=True)
    cell['textures'].update(particle=DARK, body=DARK, rim=FRAME,
                            red='minecraft:block/red_terracotta', blue='minecraft:block/blue_terracotta',
                            post='minecraft:block/copper_block', mark='minecraft:block/light_gray_concrete')
    elements = cell['elements']
    elements += [
        box((0, 12, 0), (16, 13, 16), 'rim'),
        box((1, 13, 1), (15, 14, 15), 'body'),
    ]
    # North-facing node 0 (+) and node 1 (-), at x=4/12, y=18.5, z=8.
    for x, material in ((4, 'red'), (12, 'blue')):
        elements.append(box((x - 2, 14, 6), (x + 2, 15, 10), material))
        elements.append(box((x - 1, 15, 7), (x + 1, 18.5, 9), 'post'))
        elements.append(box((x - 1.5, 14, 11), (x + 1.5, 14.25, 12), 'mark', ('up',)))
    elements.append(box((3.5, 14, 10), (4.5, 14.25, 11), 'mark', ('up',)))
    elements.append(box((3.5, 14, 12), (4.5, 14.25, 13), 'mark', ('up',)))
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
