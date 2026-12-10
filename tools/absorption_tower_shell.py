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
HALF = 16
# A regular octagon: the diagonal faces (CHAMFER·√2) as long as the straight ones (2·(HALF-CHAMFER)), 13.25 px each.
CHAMFER = 2 * HALF / (2 + math.sqrt(2))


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


# shell.png, 32 × 32, one texel per model pixel: the straight panel at (0,0) 14 × 16, the diagonal panel at (16,0) 14 × 16,
# the band rows at (0,16) straight and (16,16) diagonal, a plain plate for the cap at (0,20) 32 × 4.
def panel(kind, width):
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, 0, r(width / 2), 8]}
    return {'texture': '#shell', 'uv': [8, 0, r(8 + width / 2), 8]}


def band(kind, width, row=8):
    # Row 8 is the upper half of a joint (lit edge), row 9 the lower half (rivets over a shadow line).
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, row, r(width / 2), row + 1]}
    return {'texture': '#shell', 'uv': [8, row, r(8 + width / 2), row + 1]}


def body():
    elements = octagon(HALF, CHAMFER, 0, 16, panel, '#deck', '#deck')
    # The flange halves at the storey's top and bottom, one pixel proud; two storeys meet in one riveted band.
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


# After the reference: smooth, bright steel plate with glossy diagonal streaks, softly bevelled edges, one seam down the middle of each
# straight side, rivets in a row just inside each band, and bands with a lit top edge and evenly spaced rivets.
PLATE = (204, 207, 210)
OUTLINE, SEAM, LIT, SHADOW = (92, 96, 100), (136, 140, 144), (236, 238, 240), (150, 154, 158)


def shade(c, d): return tuple(max(0, min(255, v + d)) for v in c[:3]) + (255,)


def streak(x, y):
    """Glossy diagonal glare: two bands slanting up to the right, the second one thinner."""
    t = (x + y * .55) % 22
    return 22 if 4 <= t < 6.5 else 10 if t < 7.5 and t >= 3 else 16 if 13 <= t < 14.5 else 0


def textures():
    img = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    def put(x, y, c): img.putpixel((x, y), c if len(c) == 4 else c + (255,))
    # Panels: straight 14 × 16 at (0,0), diagonal 14 × 16 at (16,0). The bands cover rows 0-1 and 14-15.
    for x0, wd, tone, straight in ((0, 14, 0, True), (16, 14, -10, False)):
        for y in range(16):
            for x in range(wd):
                c = shade(PLATE, tone + streak(x0 + x, y) - (y > 9) * 4)
                # Facet edges read as a soft bevel; only the plate seam is a dark line.
                if x == 0: c = shade(c, 12)
                elif x == wd - 1: c = shade(c, -22)
                if straight and x == 7: c = SEAM + (255,)
                if straight and x == 8: c = shade(PLATE, 16)
                put(x0 + x, y, c)
            if straight and y in (2, 13):
                for sx in (3, 10):
                    put(x0 + sx, y, LIT); put(x0 + sx, y + 1, SEAM)
    # Joint band, 4 rows: lit top edge and plain face (upper storey), riveted face and shadow line (lower storey).
    for x in range(32):
        put(x, 16, LIT + (255,))
        put(x, 17, shade(PLATE, 8))
        put(x, 18, LIT + (255,) if x % 4 == 2 else shade(PLATE, 2))
        put(x, 19, OUTLINE + (255,) if x % 4 != 2 else shade(PLATE, -40))
    # Cap sides: plain plate with an outline at the bottom.
    for y in range(20, 24):
        for x in range(32): put(x, y, shade(PLATE, 8) if y < 23 else OUTLINE + (255,))
    img.save(A / 'textures/block/absorption_tower/shell.png')

    deck = Image.new('RGBA', (32, 32))
    for y in range(32):
        for x in range(32):
            dx, dz = x + .5 - 16, y + .5 - 16
            c = shade(PLATE, 14 + streak(x, y) // 2)
            h = math.hypot(dx, dz)
            if 3.5 < h < 4.6: c = OUTLINE + (255,)
            elif h <= 3.5: c = shade(PLATE, -4 if dx + dz > 0 else 18)
            deck.putpixel((x, y), c)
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
