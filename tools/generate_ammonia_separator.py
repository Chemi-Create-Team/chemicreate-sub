#!/usr/bin/env python3
"""One-wide knockout drum, 24 px across: octagonal shell, a dished top head, real port seats and a sight glass.

The two original ammonia_separator plates remain the uranium asset generator's inputs.
The stirred tank's shared cap sheet is owned by tools/data, independently of this drum.
"""
from tower_decks import composite, deck, dished_head
import math
from statistics import median
from pathlib import Path
from PIL import Image
from generate_plant_tank_assets import A, NS, write

ID = 'ammonia_separator'
ROOT = Path(__file__).resolve().parents[1]
TEXTURES = {'shell': NS + f'block/{ID}/shell', 'cap': NS + f'block/{ID}/cap',
            'frame': NS + f'block/{ID}/frame', 'glass': NS + f'block/{ID}/glass',
            'recess': NS + f'block/{ID}/recess', 'particle': NS + f'block/{ID}/shell'}


def textures():
    source = Image.open(A / f'textures/block/tank/{ID}.png').convert('RGB')
    samples = list(source.crop((3, 3, 13, 13)).getdata())
    base = tuple(int(median(pixel[channel] for pixel in samples)) for channel in range(3))
    palette = lambda d: tuple(max(0, min(255, c + d)) for c in base) + (255,)
    folder = A / f'textures/block/{ID}'
    folder.mkdir(parents=True, exist_ok=True)
    for kind in ('shell', 'cap', 'frame', 'glass', 'recess'):
        image = Image.new('RGBA', (16, 16))
        for y in range(16):
            for x in range(16):
                grain = (x * 3 + y * 7) % 3 - 1
                value = palette(grain)
                if kind == 'shell':
                    if x == 0: value = palette(32)
                    elif x == 15: value = palette(-35)
                    elif x in (1, 14): value = palette(-14)
                    elif x in (2, 13) and y in (2, 13): value = palette(53)
                elif kind == 'cap':
                    if min(x, y, 15-x, 15-y) == 0: value = palette(32 if x == 0 or y == 0 else -35)
                elif kind == 'frame':
                    value = palette(22 if y == 0 or x == 0 else -26 if y == 15 or x == 15 else -8)
                elif kind == 'recess': value = palette(-58)
                elif kind == 'glass':
                    value = (0, 0, 0, 0)
                    if (x, y) in ((7, 3), (7, 8), (7, 13), (8, 5), (8, 10)): value = (201, 227, 231, 255)
                image.putpixel((x, y), value)
        image.save(folder / f'{kind}.png')
    shared = ROOT / 'tools/data/stirred_tank_cap_connected.png'
    target = A / 'textures/block/stirred_tank/cap_connected.png'
    target.write_bytes(shared.read_bytes())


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
    thin = radius * math.tan(math.pi / 8)
    result = []
    for angle in (0, 90, 45, -45):
        if angle == 90:
            lo, hi, sides, rotation = [8-thin, low, 8-radius], [8+thin, high, 8+radius], ('north', 'south'), 0
        else:
            lo, hi, sides, rotation = [8-radius, low, 8-thin], [8+radius, high, 8+thin], ('east', 'west'), angle
        result.append(box(lo, hi, texture, sides, rotation))
    if caps:
        result += [deck(radius, thin, high, 'up', texture), deck(radius, thin, low, 'down', texture)]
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
    if bottom:
        elements += octagon(SHELL * 5.5 / 7, 2.5, 4, 'cap') + octagon(SHELL * 4 / 7, 1, 2.5, 'cap')
        elements += flange(False)
    if top:
        elements = [e for e in elements if 'deck' not in e or e['deck'][2:4] != (high, 'up')]
        elements.append(dished_head(SHELL + 1, high, 14.99, 'frame'))
        elements += flange(True)
    o = 8 - SHELL - .5  # the sight glass sits on the north flat, standing only half a pixel proud of the shell
    elements += [box([6, low, o], [7, high, o + 1], 'frame'), box([9, low, o], [10, high, o + 1], 'frame'),
                 box([7, low, o], [9, low + 1, o + 1], 'frame'), box([7, high - 1, o], [9, high, o + 1], 'frame'),
                 box([7, low + 1, o + .94], [9, high - 1, o + 1], 'recess'), box([7, low + 1, o], [9, high - 1, o + .94], 'glass')]
    # The gauge ends are inside the flange.
    for e in elements[-6:]:
        if e["to"][1] in (low+1, high): e['faces'].pop('up', None)
        if e["from"][1] in (low, high-1): e['faces'].pop('down', None)
    return {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout_mipped', 'textures': TEXTURES, 'elements': elements}


def generate():
    folder = A / f'models/block/{ID}'
    for path in folder.glob('*.json'): path.unlink()
    variants = {}
    for bottom, top, name in ((True, True, 'single'), (True, False, 'bottom'), (False, False, 'middle'), (False, True, 'top')):
        path = folder / f'{name}.json'
        write(path, composite(path, model(bottom, top)))
        for direction, angle in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
            variants[f'bottom={str(bottom).lower()},top={str(top).lower()},facing={direction}'] = {'model': NS + f'block/{ID}/{name}', 'y': angle}
    write(A / f'blockstates/gas_liquid_separator.json', {'variants': variants})
    write(A / f'models/item/gas_liquid_separator.json', {'parent': NS + f'block/{ID}/single'})
    for suffix in ('_inner', '_window', '_window_single', '_connected', '_top_connected', '_inner_connected'):
        (A / f'textures/block/tank/{ID}{suffix}.png').unlink(missing_ok=True)
    textures()
    print('Generated 1x1 separator drum: four end models, four fronts and sight glass')


if __name__ == '__main__': generate()
