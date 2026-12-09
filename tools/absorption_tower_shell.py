#!/usr/bin/env python3
"""The absorption tower storey's 2 m shell: a chamfered octagon on its centre block that reaches half a block into the ring, riveted panels,
a riveted flange band at each storey joint, a stepped cap on the top storey, a base flange on the bottom one and the half pipes of its ports.
Writes the models, textures and block state. Run from the repository root."""
import json
import math
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
NS = 'create_refinery_n_reactors'
A = ROOT / 'src/main/resources/assets' / NS
TEX = f'{NS}:block/absorption_tower/'
MODELS = A / 'models/block/absorption_tower'
# Half width and chamfer of the shell in pixels, centre-relative; the diagonal faces are CHAMFER·√2 long, the straight ones 2·(HALF-CHAMFER).
HALF, CHAMFER = 16, 6


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=1, ensure_ascii=False) + '\n')


def r(v): return round(v, 4)


def octagon(half, chamfer, y0, y1, side, top=None, bottom=None):
    """Elements of a chamfered octagon centred on the block. side(kind, width) gives the face of a straight ('flat') or diagonal ('diag') side."""
    w = half - chamfer
    def deck(x0, z0, x1, z1): return [r((x0 + 16) / 2), r((z0 + 16) / 2), r((x1 + 16) / 2), r((z1 + 16) / 2)]
    def caps(x0, z0, x1, z1):
        faces = {}
        if top: faces['up'] = {'texture': top, 'uv': deck(x0, z0, x1, z1)}
        if bottom: faces['down'] = {'texture': bottom, 'uv': deck(x0, z0, x1, z1)}
        return faces
    out = [
        {'from': [r(8 - w), y0, r(8 - half)], 'to': [r(8 + w), y1, r(8 + half)], 'faces': {'north': side('flat', 2 * w), 'south': side('flat', 2 * w), **caps(-w, -half, w, half)}},
        {'from': [r(8 - half), y0, r(8 - w)], 'to': [r(8 + half), y1, r(8 + w)], 'faces': {'east': side('flat', 2 * w), 'west': side('flat', 2 * w), **caps(-half, -w, half, w)}},
    ]
    s = chamfer * math.sqrt(2)
    # A square turned 45° about (±w, ±w) puts one face on each chamfer.
    for cx in (-w, w):
        for cz in (-w, w):
            out.append({'from': [r(8 + cx - s / 2), y0 + .001, r(8 + cz - s / 2)], 'to': [r(8 + cx + s / 2), y1 - .001, r(8 + cz + s / 2)],
                        'rotation': {'angle': 45, 'axis': 'y', 'origin': [r(8 + cx), y0, r(8 + cz)]},
                        'faces': {**{d: side('diag', s) for d in ('north', 'south', 'east', 'west')}, **caps(cx - s / 2, cz - s / 2, cx + s / 2, cz + s / 2)}})
    return out


# shell.png, 32 × 32, one texel per model pixel: the straight panel at (0,0) 20 × 16, the diagonal panel at (20,0) 9 × 16,
# the band at (0,16) 22 × 2 straight and (22,16) 10 × 2 diagonal, a plain plate for the cap at (0,20) 32 × 4.
def panel(kind, width):
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, 0, r(width / 2), 8]}
    return {'texture': '#shell', 'uv': [10, 0, r(10 + width / 2), 8]}


def band(kind, width):
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, 8, r(width / 2), 9]}
    return {'texture': '#shell', 'uv': [11, 8, r(11 + width / 2), 9]}


def body():
    elements = octagon(HALF, CHAMFER, 0, 16, panel, '#deck', '#deck')
    # The flange halves at the storey's top and bottom, one pixel proud; two storeys meet in one riveted band.
    for y0, y1 in ((0, 2), (14, 16)):
        elements += octagon(HALF + 1, CHAMFER + 1 - math.sqrt(2) + 1, y0, y1, band, '#deck', '#deck')
    return elements


def cap():
    """Three narrowing octagonal steps and a small hatch on the top storey."""
    elements = []
    for i, (half, y0, y1) in enumerate(((15, 16, 18), (12, 18, 20), (9, 20, 22))):
        elements += octagon(half, half * CHAMFER / HALF, y0, y1, lambda kind, width: {'texture': '#shell', 'uv': [0, 10, r(width / 2), 11]}, '#deck')
    elements += octagon(4, 1.5, 22, 23, lambda kind, width: {'texture': '#shell', 'uv': [0, 10, r(width / 2), 10.5]}, '#deck')
    return elements


def base():
    """A wider foot flange under the bottom storey."""
    return octagon(HALF + 2, CHAMFER + 2 * (2 - math.sqrt(2)), 0, 2, band, '#deck', '#deck')


def stub():
    """The half pipe on the north side, from the shell out to the ring cell's outer face, with Create's pipe rim at its end."""
    def faces(u0, v0, u1, v1, along):
        f = {d: {'texture': '#pipe', 'uv': [u0, v0, u1, v1]} for d in ('east', 'west', 'up', 'down')}
        f.update({d: {'texture': '#pipe', 'uv': [4, 4, 12, 12]} for d in ('north', 'south')})
        return f
    return [
        {'from': [4.5, 4.5, -16], 'to': [11.5, 11.5, -7.5], 'faces': {**{d: {'texture': '#pipe', 'uv': [0, 4.5, 8, 11.5]} for d in ('east', 'west')},
            **{d: {'texture': '#pipe', 'uv': [4.5, 0, 11.5, 8]} for d in ('up', 'down')}, 'north': {'texture': '#pipe_end', 'uv': [4.5, 4.5, 11.5, 11.5]}}},
        {'from': [3.5, 3.5, -16], 'to': [12.5, 12.5, -14], 'faces': {**{d: {'texture': '#flange', 'uv': [0, 3.5, 2, 12.5]} for d in ('east', 'west')},
            **{d: {'texture': '#flange', 'uv': [3.5, 0, 12.5, 2]} for d in ('up', 'down')}, 'north': {'texture': '#pipe_end', 'uv': [3.5, 3.5, 12.5, 12.5]}, 'south': {'texture': '#flange', 'uv': [3.5, 3.5, 12.5, 12.5]}}},
        {'from': [3.5, 3.5, -10], 'to': [12.5, 12.5, -8.5], 'faces': {**{d: {'texture': '#flange', 'uv': [0, 3.5, 1.5, 12.5]} for d in ('east', 'west')},
            **{d: {'texture': '#flange', 'uv': [3.5, 0, 12.5, 1.5]} for d in ('up', 'down')}, 'north': {'texture': '#flange', 'uv': [3.5, 3.5, 12.5, 12.5]}}},
    ]


# Light galvanised steel, after the reference: bright plate, darker seams, raised rivets with a lit top-left.
PLATE = (196, 201, 205)
SEAM, RIVET_LIT, RIVET_DARK, EDGE = (128, 134, 139), (238, 241, 243), (112, 117, 122), (150, 156, 161)


def shade(c, d): return tuple(max(0, min(255, v + d)) for v in c[:3]) + (255,)


def textures():
    img = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    def put(x, y, c): img.putpixel((x, y), c if len(c) == 4 else c + (255,))
    def rivet(x, y): put(x, y, RIVET_LIT); put(x + 1, y, shade(PLATE, -10)) if x + 1 < 32 else None
    # Straight panel 20 × 16: two panels split by a seam in the middle, seams at the edges, a soft diagonal sheen.
    for x0, wd in ((0, 20), (20, 9)):
        for y in range(16):
            for x in range(wd):
                sheen = 14 if 3 <= (x + y * .6) % 11 <= 5 else 7 if (x + y * .6) % 11 in (2, 6) else 0
                c = shade(PLATE, sheen - (y // 4) % 2 * 2 + ((x * 7 + y * 3) % 5 == 0) * -4)
                if x in (0, wd - 1) or (wd == 20 and x == 10): c = shade(SEAM, 8 if x == 0 else 0)
                elif wd == 20 and x in (1, 9, 11): c = shade(c, -12)
                put(x0 + x, y, c)
            # Rivets run down both sides of each seam.
            if wd == 20 and y % 4 == 1:
                for sx in (2, 8, 12, 17): rivet(x0 + sx, y)
    # Band: rivets every 4 px on a slightly darker strip, lit top row.
    for y in range(16, 18):
        for x in range(32):
            c = shade(PLATE, 18 if y == 16 else -18)
            if y == 16 and x % 4 == 2: c = RIVET_LIT + (255,)
            if y == 17 and x % 4 == 2: c = RIVET_DARK + (255,)
            put(x, y, c)
    # Cap plate.
    for y in range(20, 24):
        for x in range(32): put(x, y, shade(PLATE, 10 - 6 * (y - 20) + ((x * 5 + y) % 7 == 0) * -4))
    img.save(A / 'textures/block/absorption_tower/shell.png')

    deck = Image.new('RGBA', (32, 32))
    for y in range(32):
        for x in range(32):
            dx, dz = x + .5 - 16, y + .5 - 16
            c = shade(PLATE, 6 + ((x * 3 + y * 5) % 7 == 0) * -5)
            h = math.hypot(dx, dz)
            if 3.5 < h < 4.6: c = shade(SEAM, 0)
            elif h <= 3.5: c = shade(PLATE, -6 if dx + dz > 0 else 10)
            deck.putpixel((x, y), c)
    deck.save(A / 'textures/block/absorption_tower/deck.png')

    pipe = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            # Shaded across the tube so it reads round.
            t = abs(y + .5 - 8) / 8
            pipe.putpixel((x, y), shade(PLATE, int(12 - 40 * t * t)))
    pipe.save(A / 'textures/block/absorption_tower/pipe.png')
    flange = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16): flange.putpixel((x, y), shade(EDGE, 10 if (x + y) % 5 == 0 else 0))
    flange.save(A / 'textures/block/absorption_tower/flange.png')
    end = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            h = math.hypot(x + .5 - 8, y + .5 - 8)
            end.putpixel((x, y), (38, 40, 42, 255) if h < 3.2 else shade(EDGE, -10) if h < 3.8 else shade(EDGE, 8))
    end.save(A / 'textures/block/absorption_tower/pipe_end.png')


def models():
    tex = {'particle': TEX + 'shell', 'shell': TEX + 'shell', 'deck': TEX + 'deck', 'pipe': TEX + 'pipe', 'flange': TEX + 'flange', 'pipe_end': TEX + 'pipe_end'}
    for name, elements in (('body', body()), ('cap', cap()), ('base', base()), ('stub', stub())):
        write(MODELS / (name + '.json'), {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': tex, 'elements': elements})
    # The item shows a whole top storey.
    write(MODELS / 'large_absorption_tower.json', {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': tex, 'elements': body() + cap()})
    model = lambda n: f'{NS}:block/absorption_tower/{n}'
    parts = [{'apply': {'model': model('body')}},
             {'when': {'part': 'top'}, 'apply': {'model': model('cap')}},
             {'when': {'part': 'bottom'}, 'apply': {'model': model('base')}}]
    for facing, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        parts.append({'when': {'part': 'bottom|inlet|top', 'facing': facing}, 'apply': {'model': model('stub'), 'y': y}})
    write(A / 'blockstates/large_absorption_tower.json', {'multipart': parts})


if __name__ == '__main__':
    textures(); models()
    print('Wrote the absorption tower shell')
