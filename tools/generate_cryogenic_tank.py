#!/usr/bin/env python3
"""The cryogenic tank drawn as a cold evaporator (a vacuum-insulated liquid nitrogen / CO2 tank): a white sixteen-sided shell on four
plate legs, with dished heads, a stainless bottom and side nozzle and a two-gauge meter box. The tank is Create's fluid tank (1 to 3
wide, any height); its blocks draw nothing and the controller's renderer stacks these parts: base (legs, bottom head and nozzles, the
bottom block layer, left open underneath), shell (one layer), top (shell, top head and safety valve), lid (the head alone, for a
one-block tank) and meter (drawn at the second layer). Parts are centred on x = z = 8 and the renderer shifts them to the tank's middle;
the meter is authored 16 px further south and shifted back. Writes the parts, the block state, the item model and the textures.
Run from the repository root."""
import json
import math
from pathlib import Path
from PIL import Image
import random

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
NS = 'create_refinery_n_reactors:'
OUT = A / 'models/block/cryogenic_tank/ce'
TEX = A / 'textures/block/cryogenic_tank/ce'
T16 = math.tan(math.pi / 16)
BASES = (('east', (1, 0)), ('south', (0, 1)), ('west', (-1, 0)), ('north', (0, -1)))
TEXTURES = {k: NS + f'block/cryogenic_tank/ce/{k}' for k in ('shell', 'cap', 'steel', 'meter', 'leg')}


def r3(v): return [round(c, 3) for c in v]


def cube(lo, hi, faces, rotation=None):
    """An element; faces maps a side to a texture key, every face showing a patch as big as the face (at most a whole sheet)."""
    size = [h - l for l, h in zip(lo, hi)]
    out = {}
    for side, tex in faces.items():
        du, dv = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}[side]
        u, v = min(16, size[du]), min(16, size[dv])
        out[side] = {'texture': '#' + tex, 'uv': r3([(16 - u) / 2, (16 - v) / 2, (16 + u) / 2, (16 + v) / 2])}
    e = {'from': r3(lo), 'to': r3(hi), 'faces': out}
    if rotation: e['rotation'] = rotation
    return e


def prism(apothem, y0, y1, side='shell', top=None, bottom=None, cz=8):
    """A regular sixteen-sided prism round (8, cz): sixteen boxes, each as wide as a side and reaching from the middle to its side,
    turned by -22.5, 0, 22.5 or 45 degrees from one of the four block sides. Their union is the prism; each draws only its outer
    side (and the end faces asked for, which are plain so the overlapping ends cannot flicker)."""
    s = 2 * apothem * T16
    out = []
    for name, (dx, dz) in BASES:
        if dx:
            lo, hi = (8, y0, cz - s / 2) if dx > 0 else (8 - apothem, y0, cz - s / 2), (8 + apothem, y1, cz + s / 2) if dx > 0 else (8, y1, cz + s / 2)
        else:
            lo, hi = (8 - s / 2, y0, cz) if dz > 0 else (8 - s / 2, y0, cz - apothem), (8 + s / 2, y1, cz + apothem) if dz > 0 else (8 + s / 2, y1, cz)
        for turn in (-22.5, 0, 22.5, 45):
            faces = {name: side}
            if top: faces['up'] = top
            if bottom: faces['down'] = bottom
            out.append(cube(lo, hi, faces, {'angle': turn, 'axis': 'y', 'origin': [8, y0, cz]} if turn else None))
    return out


def head(apothem, base, down):
    """A dished head as three stepped rings, 6 px deep, going down from y = base (bottom head) or up from it (top head)."""
    out = []
    for f0, f1, scale in ((0, 2.5, .92), (2.5, 4.5, .74), (4.5, 6, .48)):
        y0, y1 = (base - f1, base - f0) if down else (base + f0, base + f1)
        out += prism(apothem * scale, y0, y1, 'cap', None if down else 'cap', 'cap' if down else None)
    return out


ALL = ('north', 'south', 'east', 'west', 'up', 'down')


def legs(apothem, height=16.0):
    """Four white plate legs at the diagonals, 4 px wide and 3 thick, each on a 6 x 5 x 2 base plate."""
    out = []
    for dx in (1, -1):
        x0, x1 = (8 + apothem - 3.5, 8 + apothem - .5) if dx > 0 else (8 - apothem + .5, 8 - apothem + 3.5)
        p0, p1 = (8 + apothem - 5, 8 + apothem) if dx > 0 else (8 - apothem, 8 - apothem + 5)
        for turn in (45, -45):
            rot = {'angle': turn, 'axis': 'y', 'origin': [8, 0, 8]}
            out.append(cube((x0, 0, 6), (x1, height, 10), {f: 'leg' for f in ALL}, rot))
            out.append(cube((p0, 0, 5), (p1, 2, 11), {f: 'steel' for f in ALL}, rot))
    return out


def parts(width):
    a = 8 * width - 1  # a pixel inside the tank's blocks
    edge = 8 - 8 * width  # the tank's north side
    base = legs(a) + head(a, 16, True)
    base += [cube((6, 3, 6), (10, 10.5, 10), {f: 'steel' for f in ALL}),  # bottom nozzle and its flange
             cube((5, 2, 5), (11, 3, 11), {f: 'steel' for f in ALL}),
             cube((6, 6, edge + 1), (10, 10, 8 - a * .6), {f: 'steel' for f in ALL}),  # side nozzle to a flange on the tank's side
             cube((4, 4, edge), (12, 12, edge + 1), {f: 'steel' for f in ALL})]
    shell = prism(a, 0, 16)
    top = prism(a, 0, 10) + head(a, 10, False)
    sx = 8 + a * .35
    top += [cube((sx - 1, 16, 7), (sx + 1, 19, 9), {f: 'steel' for f in ALL}),  # safety valve
            cube((sx - 1.5, 19, 6.5), (sx + 1.5, 20, 9.5), {f: 'steel' for f in ALL})]
    lid = head(a, 0, False)
    z = 8 - a + 16  # the shell's north side, in the meter's frame
    box = {f: 'steel' for f in ALL}
    box['north'] = 'meter'
    meter = [cube((2, 8, z - 4), (14, 14, z + .5), box)]
    meter[0]['faces']['north']['uv'] = [0, 0, 16, 8]
    for x in (4.5, 10):  # the impulse tubes down to the bottom head
        meter += [cube((x, -6, z - 2.5), (x + 1.5, 8, z - 1), {f: 'steel' for f in ALL}),
                  cube((x, -6, z - 1), (x + 1.5, -4.5, z + 3), {f: 'steel' for f in ALL})]
    return {'base': base, 'shell': shell, 'top': top, 'lid': lid, 'meter': meter}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=1) + '\n')


def model(elements):
    return {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'render_type': 'minecraft:cutout',
            'textures': {**TEXTURES, 'particle': TEXTURES['shell']}, 'elements': elements}


def textures():
    random.seed(4)
    def sheet(name, base, alt, p=.06):
        im = Image.new('RGBA', (16, 16))
        for y in range(16):
            for x in range(16): im.putpixel((x, y), (alt if random.random() < p else base) + (255,))
        return im
    TEX.mkdir(parents=True, exist_ok=True)
    sheet('shell', (234, 236, 238), (226, 228, 231)).save(TEX / 'shell.png')  # white painted steel, no lines
    sheet('cap', (238, 240, 242), (238, 240, 242)).save(TEX / 'cap.png')
    sheet('leg', (226, 228, 231), (218, 220, 224)).save(TEX / 'leg.png')
    sheet('steel', (168, 175, 182), (158, 165, 172), .1).save(TEX / 'steel.png')  # bare stainless, cool grey
    m = sheet('meter', (196, 201, 206), (188, 193, 198), .05)
    for cx in (3.5, 11.5):  # two round white dials: pressure and level
        for y in range(8):
            for x in range(16):
                d = (x - cx) ** 2 + (y - 3.5) ** 2
                if d <= 10.5: m.putpixel((x, y), (60, 64, 70, 255) if d > 7 else (246, 246, 242, 255))
        m.putpixel((int(cx), 3), (30, 30, 30, 255)); m.putpixel((int(cx) + 1, 2), (30, 30, 30, 255))
    m.putpixel((5, 2), (200, 40, 40, 255))
    m.save(TEX / 'meter.png')


if __name__ == '__main__':
    for old in OUT.glob('*.json'): old.unlink()
    for w in (1, 2, 3):
        for name, els in parts(w).items(): write(OUT / f'w{w}_{name}.json', model(els))
    write(OUT / 'empty.json', {'textures': {'particle': TEXTURES['shell']}})
    write(A / 'blockstates/cryogenic_tank.json', {'variants': {'': {'model': NS + 'block/cryogenic_tank/ce/empty'}}})
    # The item: a one-block evaporator, legs, shell and head squeezed into the block's height.
    a = 7
    item = legs(a, 4) + prism(a, 4, 12) + head(a, 12, False)
    write(OUT / 'item.json', model(item) | {'display': {'gui': {'rotation': [30, 225, 0], 'scale': [.625] * 3}}})
    write(A / 'models/item/cryogenic_tank.json', {'parent': NS + 'block/cryogenic_tank/ce/item'})
    textures()
    print('Generated the cold evaporator parts')
