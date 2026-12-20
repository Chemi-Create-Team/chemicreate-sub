#!/usr/bin/env python3
"""The absorption tower storey's 2 m shell: a chamfered octagon on its centre block that reaches half a block into the ring, steel panels,
a flange band at each storey joint, a stepped cap on the top storey, a base flange on the bottom one and the half pipes of its ports.
Writes the models, textures and block state. Run from the repository root."""
import json
import math
from pathlib import Path
from PIL import Image
from column_material_atlas import material, shade

ROOT = Path(__file__).resolve().parents[1]
NS = 'create_kombinat'
A = ROOT / 'src/main/resources/assets' / NS
TEX = f'{NS}:block/absorption_tower/'
MODELS = A / 'models/block/absorption_tower'
# Half width and chamfer of the shell in pixels, centre-relative; the diagonal faces are CHAMFER·√2 long, the straight ones 2·(HALF-CHAMFER).
HALF, CHAMFER = 16, 8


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


# shell.png, 32 × 32, one texel per model pixel: the straight panel at (0,0) 16 × 16, the diagonal panel at (16,0) 12 × 16,
# the band rows at (0,16) straight and (16,16) diagonal, a plain plate for the cap at (0,20) 32 × 4.
def panel(kind, width):
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, 0, r(width / 2), 8]}
    return {'texture': '#shell', 'uv': [8, 0, r(8 + width / 2), 8]}


def band(kind, width, row=8):
    # Row 8 is the upper half of a joint (lit edge), row 9 the lower half (shadow line).
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, row, r(width / 2), row + 1]}
    return {'texture': '#shell', 'uv': [8, row, r(8 + width / 2), row + 1]}


def body():
    elements = octagon(HALF, CHAMFER, 0, 16, panel, '#deck', '#deck')
    # The flange halves at the storey's top and bottom, one pixel proud; two storeys meet in one continuous band.
    for y0, y1, row in ((0, 2, 8), (14, 16, 9)):
        elements += octagon(HALF + 1, CHAMFER + 1 - math.sqrt(2) + 1, y0, y1, lambda kind, width: band(kind, width, row), '#deck', '#deck')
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
    """The half pipe on the north side, from the shell out to the ring cell's outer face: Create's pipe pieces in the stainless steel pipe's
    textures: a tube out of the shell ending in the rim of an unconnected Create pipe, where the next pipe joins."""
    def tube(z0, z1):
        return {'from': [4, 4, z0], 'to': [12, 12, z1], 'faces': {
            'east': {'uv': [0, 0, 4, 2], 'rotation': 90, 'texture': '#pipe'}, 'west': {'uv': [0, 2, 4, 0], 'rotation': 90, 'texture': '#pipe'},
            'up': {'uv': [0, 2, 4, 0], 'rotation': 180, 'texture': '#pipe'}, 'down': {'uv': [0, 0, 4, 2], 'rotation': 180, 'texture': '#pipe'}}}
    rim = {'from': [3, 3, -16], 'to': [13, 13, -14], 'faces': {
        'north': {'uv': [11, 11, 16, 16], 'texture': '#pipe', 'cullface': 'north'}, 'east': {'uv': [10.5, 11, 9.5, 16], 'texture': '#pipe'},
        'west': {'uv': [9.5, 16, 10.5, 11], 'texture': '#pipe'}, 'up': {'uv': [10.5, 11, 9.5, 16], 'rotation': 270, 'texture': '#pipe'},
        'down': {'uv': [9.5, 16, 10.5, 11], 'rotation': 270, 'texture': '#pipe'}}}
    return [tube(-14, -8), rim]


def textures():
    source = material('enamel', 32)
    img = Image.new('RGBA', (32, 32))
    used = set()
    for y in range(32):
        for x in range(32):
            light = 0
            if y < 16:
                # The straight and diagonal walls occupy separate UV regions.
                edge = x in (0, 16)
                if edge:
                    light += 7
                elif x in (15, 27):
                    light -= 9
                if y == 2:
                    light -= 18
                elif y == 3:
                    light += 9
                elif y == 13:
                    light -= 12
            elif y in (16, 18, 20):
                light = 9
            elif y in (17, 21):
                light = -20
            elif y == 19:
                light = -8
            img.putpixel((x, y), shade(source, x, y, 'enamel', light, used))
    img.save(A / 'textures/block/absorption_tower/shell.png')

    source = material('enamel', 32, 1)
    deck = Image.new('RGBA', (32, 32))
    used = set()
    # Original hatch opening, including its one-pixel asymmetry.
    opening = {13: (14, 18), 14: (13, 19), 15: (13, 19),
               16: (13, 19), 17: (13, 18), 18: (14, 18)}
    for y in range(32):
        for x in range(32):
            if y in opening and opening[y][0] <= x < opening[y][1]:
                continue
            dx, dz = x + .5 - 16, y + .5 - 16
            h = math.hypot(dx, dz)
            light = 0
            if x == 0 or y == 0:
                light = 9
            elif x == 31 or y == 31:
                light = -15
            if 3.1 <= h < 5:
                light = 12 if dx + dz < 0 else -20
            deck.putpixel((x, y), shade(source, x, y, 'enamel', light, used))
    deck.save(A / 'textures/block/absorption_tower/deck.png')


def models():
    tex = {'particle': TEX + 'shell', 'shell': TEX + 'shell', 'deck': TEX + 'deck', 'pipe': f'{NS}:block/transport/stainless_steel_pipes'}
    for name, elements in (('body', body()), ('cap', cap()), ('base', base()), ('stub', stub())):
        model = {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': tex, 'elements': elements}
        # The pipe textures have see-through pixels, as on Create's own pipes.
        if name == 'stub': model['render_type'] = 'minecraft:cutout'
        write(MODELS / (name + '.json'), model)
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
