#!/usr/bin/env python3
"""Generate the lead-acid battery block, state and item models and electrode textures."""
import json
import random
from copy import deepcopy
from pathlib import Path

from PIL import Image, ImageDraw

A = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
NS = 'create_kombinat:'
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
FRAME = NS + 'block/accumulator'
METAL = NS + 'block/stainless_steel_block'
ELECTRODES = {material: NS + 'block/lead_acid_battery_' + material + '_plate'
              for material in ('positive', 'negative')}
PLATE_WIDTH = 0.625
PLATE_COUNT = 12


def electrode_atlas(positive):
    rng = random.Random(41 if positive else 83)
    shadow, lead, shine = (62, 65, 75), (111, 119, 132), (176, 187, 199)
    grain = ((63, 40, 34), (90, 56, 43), (111, 72, 53), (139, 96, 70), (160, 117, 86)) if positive else (
        (77, 83, 95), (103, 111, 124), (133, 143, 153), (158, 168, 178), (183, 192, 199))
    image = Image.new('RGB', (32, 32), shadow)
    draw = ImageDraw.Draw(image)

    # Separate broad faces keep the lattice square on both plate proportions.
    for left, width in ((0, 16), (16, 8)):
        right = left + width - 1
        draw.rectangle((left, 0, right, 15), fill=lead)
        draw.rectangle((left + 1, 1, right - 1, 14), fill=grain[1])
        for y in range(1, 15, 2):
            for x in range(left + 1, right, 2):
                color = rng.choice(grain[1:4])
                draw.rectangle((x, y, min(x + 1, right - 1), min(y + 1, 14)), fill=color)
                draw.point((x + rng.randrange(2) if x < right - 1 else x, y), fill=rng.choice(grain))
        for x in range(left + 4, right, 4):
            draw.line((x, 1, x, 14), fill=shadow)
            for y in range(2, 14, 4):
                draw.point((x, y), fill=lead)
        for y in range(4, 15, 4):
            draw.line((left + 1, y, right - 1, y), fill=lead)
            for x in range(left + 4, right, 4):
                draw.point((x, y), fill=shine)
        draw.line((left, 0, right, 0), fill=shine)
        draw.line((left, 1, left, 14), fill=shine)
        draw.line((right, 1, right, 15), fill=shadow)
        draw.line((left, 15, right, 15), fill=shadow)

    # Two actual edge texels across the thin plate, with broken lead highlights
    # and exposed active material on the shaded side of each edge.
    for left in (24, 27):
        draw.rectangle((left, 0, left, 15), fill=lead)
        draw.rectangle((left + 1, 0, left + 1, 15), fill=grain[1])
        y = 1
        while y < 15:
            end = min(y + rng.choice((1, 2, 3)), 14)
            draw.line((left, y, left, end), fill=rng.choice((shine, lead, grain[3])))
            draw.line((left + 1, y, left + 1, end), fill=rng.choice(grain[:4]))
            y = end + 1
        draw.line((left, 0, left + 1, 0), fill=shine)
        draw.line((left, 15, left + 1, 15), fill=shadow)
        for y in ((4, 10) if left == 24 else (6, 12)):
            draw.point((left, y), fill=grain[2])
            draw.point((left + 1, y), fill=shadow)

    # Lead-only top/bottom rim strips and the small cast connection tab.
    for left, highlight in ((0, shine), (3, lead)):
        draw.rectangle((left, 16, left + 1, 31), fill=lead)
        draw.line((left, 16, left, 31), fill=highlight)
        draw.line((left + 1, 16, left + 1, 31), fill=shadow)
        for y in (20, 25, 29):
            draw.point((left, y), fill=lead if left == 0 else shadow)
    draw.rectangle((6, 16, 9, 19), fill=lead)
    draw.line((6, 16, 9, 16), fill=shine)
    draw.line((6, 17, 6, 18), fill=shine)
    draw.line((9, 17, 9, 19), fill=shadow)
    draw.line((6, 19, 9, 19), fill=shadow)
    return image


def plate_positions():
    # Model grid: 1/16 unit. Each center is one unit from the next.
    for index in range(PLATE_COUNT):
        x = 8 - (PLATE_COUNT - 1) / 2 + index - PLATE_WIDTH / 2
        yield index, x, x + PLATE_WIDTH


def plate_box(start, end, material, terminal=False):
    broad = [8, 0, 12, 8] if terminal else [0, 0, 8, 8]
    uvs = {'west': broad, 'east': broad, 'north': [12, 0, 13, 8],
           'south': [13.5, 0, 14.5, 8], 'up': [0, 8, 1, 16],
           'down': [1.5, 8, 2.5, 16]}
    faces = ('north', 'south', 'west', 'east') if terminal else FACES
    element = box(start, end, material, faces)
    for face, data in element['faces'].items():
        data['uv'] = uvs[face]
    return element


def box(start, end, material, faces=FACES):
    return {'from': list(start), 'to': list(end),
            'faces': {face: {'texture': '#' + material} for face in faces}}


def glass_pane(start, end, face):
    # Minecraft's unrotated face UV axes, with their world-space directions.
    (u_axis, u_reverse), (v_axis, v_reverse) = {
        'north': ((0, True), (1, True)),
        'south': ((0, False), (1, True)),
        'west': ((2, False), (1, True)),
        'east': ((2, True), (1, True)),
        'up': ((0, False), (2, False)),
        'down': ((0, False), (2, True)),
    }[face]
    width = end[u_axis] - start[u_axis]
    height = end[v_axis] - start[v_axis]
    assert 0 < width <= 16 and width % 2 == 0
    assert 0 < height <= 16 and height % 2 == 0
    half_width, half_height = width // 2, height // 2
    for row in range(2):
        for column in range(2):
            low, high = list(start), list(end)
            low[u_axis] += (1 - column if u_reverse else column) * half_width
            high[u_axis] = low[u_axis] + half_width
            low[v_axis] += (1 - row if v_reverse else row) * half_height
            high[v_axis] = low[v_axis] + half_height
            u = 16 - half_width if column else 0
            v = 16 - half_height if row else 0
            element = box(low, high, 'glass', (face,))
            element['faces'][face]['uv'] = [u, v, u + half_width, v + half_height]
            yield element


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
                **ELECTRODES, 'bus': METAL}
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
        elements.extend(glass_pane((2, 2, z), (14, 14, z + 1), face))
    for x, face in ((0, 'west'), (15, 'east')):
        elements.extend(glass_pane((x, 2, 2), (x + 1, 14, 14), face))
    elements.extend(glass_pane((2, 0, 2), (14, 1, 14), 'down'))
    if not lidded:
        elements.extend(glass_pane((2, 15, 2), (14, 16, 14), 'up'))

    # Insulating seats hold twelve alternating plates. Each set has its own tab and bus.
    for z in (4, 11):
        elements.append(frame_box((2, 1, z), (14, 2, z + 1)))
    for index, x, right in plate_positions():
        material = 'positive' if index % 2 == 0 else 'negative'
        z = 3 if index % 2 == 0 else 12
        elements.append(plate_box((x, 2, 3), (right, 12, 13), material))
        tab = box((x, 12, z), (right, 13, z + 1), material, ('north', 'south', 'west', 'east'))
        for face in tab['faces'].values():
            face['uv'] = [3, 8, 5, 10]
        elements.append(tab)
    for z in (3, 12):
        elements.append(box((2, 13, z), (14, 14, z + 1), 'bus'))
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
                **ELECTRODES}

    # The original body is sliced on its one-pixel grid, keeping the atlas continuous.
    elements = [slice_body(body, (0, 9, 4), (16, 11, 12)),
                slice_body(body, (0, 0, 4), (16, 1, 12))]
    elements[1]['faces']['up'] = deepcopy(body['faces']['down'])
    for x in (0, 15):
        for z in (4, 11):
            elements.append(slice_body(body, (x, 1, z), (x + 1, 9, z + 1)))

    # Inset, single-sided cutout panes expose the twelve plates between the rims.
    for z, face in ((5, 'north'), (10, 'south')):
        elements.extend(glass_pane((1, 1, z), (15, 9, z + 1), face))
    for x, face in ((1, 'west'), (14, 'east')):
        elements.extend(glass_pane((x, 1, 5), (x + 1, 9, 11), face))
    for index, x, right in plate_positions():
        material = 'positive' if index % 2 == 0 else 'negative'
        elements.append(plate_box((x, 1, 6), (right, 9, 10), material, terminal=True))

    elements.extend(posts)
    return model(textures, elements, cutout=True)


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + '\n', encoding='utf8')


def generate():
    for material, reference in ELECTRODES.items():
        path = A / 'textures' / (reference.split(':', 1)[1] + '.png')
        electrode_atlas(material == 'positive').save(path)
    for part, block_model in (('casing', casing_model()), ('terminal', terminal_model())):
        name = 'lead_acid_battery_' + part
        reference = NS + 'block/' + name
        if part == 'terminal':
            pair = deepcopy(block_model)
            pair['elements'] = []
            for offset in (-4, 4):
                for element in deepcopy(block_model['elements']):
                    for key in ('from', 'to'):
                        element[key][2] += offset
                    if 'rotation' in element:
                        element['rotation']['origin'][2] += offset
                    pair['elements'].append(element)
            write(A / 'models/block' / f'{name}_double.json', pair)
            write(A / 'models/item/empty_lead_acid_battery.json', {'parent': reference})
            variants = {f'double={flag},facing={facing}': {'model': reference + suffix, **({'y': y} if y else {})}
                        for flag, suffix in (('false', ''), ('true', '_double'))
                        for facing, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}
        else:
            variants = {'': {'model': reference}}
        write(A / 'models/block' / f'{name}.json', block_model)
        write(A / 'models/item' / f'{name}.json', {'parent': reference})
        write(A / 'blockstates' / f'{name}.json', {'variants': variants})


if __name__ == '__main__':
    generate()
