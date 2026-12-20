#!/usr/bin/env python3
"""One-wide knockout drum, 24 px across: octagonal shell, stepped heads, real port seats and a sight glass.

The two original ammonia_separator plates remain the uranium asset generator's inputs.
The stirred tank's shared cap sheet is owned by tools/data, independently of this drum.
"""
import math
from pathlib import Path
from PIL import Image
from column_material_atlas import material, shade
from generate_plant_tank_assets import A, NS, write

ID = 'ammonia_separator'
ROOT = Path(__file__).resolve().parents[1]
TEXTURES = {'shell': NS + f'block/{ID}/shell', 'cap': NS + f'block/{ID}/cap',
            'frame': NS + f'block/{ID}/frame', 'glass': NS + f'block/{ID}/glass',
            'recess': NS + f'block/{ID}/recess', 'particle': NS + f'block/{ID}/shell'}


def textures(kinds=('shell', 'cap', 'frame', 'glass', 'recess')):
    folder = A / f'textures/block/{ID}'
    folder.mkdir(parents=True, exist_ok=True)

    for kind in kinds:
        image = Image.new('RGBA', (16, 16))
        if kind == 'glass':
            image.save(folder / f'{kind}.png')
            continue
        source = material('alloy', 16, ('shell', 'cap', 'frame', 'recess').index(kind))
        used = set()
        for y in range(16):
            for x in range(16):
                light = 0
                if kind == 'shell':
                    # All eight walls sample x=3..12; the heads crop the ends.
                    if x == 3:
                        light += 8
                    elif x == 12:
                        light -= 10
                    if y in (1, 14):
                        light -= 20
                    elif y == 2:
                        light += 10
                    elif y == 13:
                        light -= 8
                elif kind == 'cap':
                    if y in (1, 4, 12, 14):
                        light = 12
                    elif y in (2, 11, 15):
                        light = -12
                elif kind == 'frame':
                    # Middle and cropped end variants use four different rows.
                    if y in (0, 4):
                        light = 18
                    elif y in (11, 15):
                        light = -20
                elif kind == 'recess':
                    light = -145
                    if x == 0 or y == 0:
                        light = -20
                    elif x == 15 or y == 15:
                        light = -35
                image.putpixel((x, y), shade(source, x, y, 'alloy', light, used))
        image.save(folder / f'{kind}.png')


def box(lo, hi, texture, faces=('north', 'south', 'east', 'west', 'up', 'down'), angle=0):
    def span(a, b):  # auto UV past 0..16 samples neighbouring atlas sprites, so wrap it into the sprite
        if b - a >= 16: return [0, 16]
        shift = math.floor(a / 16) * 16
        a, b = a - shift, b - shift
        return [a, b] if b <= 16 else [16 - (b - a), 16]

    def uv(side):
        if side in ('up', 'down'): u, v = span(lo[0], hi[0]), span(lo[2], hi[2])
        elif side in ('north', 'south'): u, v = span(lo[0], hi[0]), span(16 - hi[1], 16 - lo[1])
        else: u, v = span(lo[2], hi[2]), span(16 - hi[1], 16 - lo[1])
        return [round(u[0], 4), round(v[0], 4), round(u[1], 4), round(v[1], 4)]
    element = {'from': lo, 'to': hi, 'faces': {side: {'uv': uv(side), 'texture': '#' + texture} for side in faces}}
    if angle: element['rotation'] = {'origin': [8, 8, 8], 'axis': 'y', 'angle': angle, 'rescale': False}
    return element


def octagon(radius, low, high, texture, caps=True):
    """Four intersecting rectangles have the eight vertices of a regular octagon.

    Only the short ends are outer walls. Subpixel cap offsets avoid coplanar overdraw.
    """
    thin = radius * math.tan(math.pi / 8)
    result = []
    for index, angle in enumerate((0, 90, 45, -45)):
        if angle == 90:
            lo, hi, sides, rotation = [8-thin, low, 8-radius], [8+thin, high, 8+radius], ('north', 'south'), 0
        else:
            lo, hi, sides, rotation = [8-radius, low, 8-thin], [8+radius, high, 8+thin], ('east', 'west'), angle
        result.append(box(lo, hi, texture, sides, rotation))
        if caps: result.append(box([lo[0], low+.0001*index, lo[2]], [hi[0], high-.0001*index, hi[2]], texture, ('up', 'down'), rotation))
    return result


def flange(top):
    low, high = (15, 16) if top else (0, 1)
    result = []
    for a, b, c, d in ((4, 12, 4, 5), (4, 12, 11, 12), (4, 5, 5, 11), (11, 12, 5, 11)):
        result.append(box([a, low, c], [b, high, d], 'frame'))
    low, high = (14, 16) if top else (0, 2)
    for a, b, c, d in ((5, 11, 5, 6), (5, 11, 10, 11), (5, 6, 6, 10), (10, 11, 6, 10)):
        result.append(box([a, low, c], [b, high, d], 'frame'))
    return result


# The drum is 24 px across (radius 12), reaching 4 px past its block on each side.
SHELL = 12


def model(bottom, top):
    low, high = (4 if bottom else 0), (12 if top else 16)
    elements = octagon(SHELL, low, high, 'shell', caps=False)
    elements += octagon(SHELL + 1, low, low+1, 'frame') + octagon(SHELL + 1, high-1, high, 'frame')
    for end, present in ((False, bottom), (True, top)):
        if not present: continue
        for radius, a, b in ((SHELL * 5.5 / 7, 12, 13.5), (SHELL * 4 / 7, 13.5, 15)):
            elements += octagon(radius, a if end else 16-b, b if end else 16-a, 'cap')
        elements += flange(end)
    o = 8 - SHELL - .5  # the sight glass sits on the north flat, standing only half a pixel proud of the shell
    elements += [box([6, low, o], [7, high, o + 1], 'frame'), box([9, low, o], [10, high, o + 1], 'frame'),
                 box([7, low, o], [9, low + 1, o + 1], 'frame'), box([7, high - 1, o], [9, high, o + 1], 'frame'),
                 box([7, low + 1, o + .94], [9, high - 1, o + 1], 'recess'), box([7, low + 1, o], [9, high - 1, o + .94], 'glass')]
    return {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout_mipped', 'textures': TEXTURES, 'elements': elements}


def generate():
    folder = A / f'models/block/{ID}'
    for path in folder.glob('*.json'): path.unlink()
    variants = {}
    for bottom, top, name in ((True, True, 'single'), (True, False, 'bottom'), (False, False, 'middle'), (False, True, 'top')):
        write(folder / f'{name}.json', model(bottom, top))
        for direction, angle in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
            variants[f'bottom={str(bottom).lower()},top={str(top).lower()},facing={direction}'] = {'model': NS + f'block/{ID}/{name}', 'y': angle}
    write(A / f'blockstates/{ID}.json', {'variants': variants})
    write(A / f'models/item/{ID}.json', {'parent': NS + f'block/{ID}/single'})
    for suffix in ('_inner', '_window', '_window_single', '_connected', '_top_connected', '_inner_connected'):
        (A / f'textures/block/tank/{ID}{suffix}.png').unlink(missing_ok=True)
    textures()
    shared = ROOT / 'tools/data/stirred_tank_cap_connected.png'
    target = A / 'textures/block/stirred_tank/cap_connected.png'
    target.write_bytes(shared.read_bytes())
    print('Generated 1x1 separator drum: four end models, four fronts and sight glass')


if __name__ == '__main__': generate()
