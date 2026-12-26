#!/usr/bin/env python3
"""The absorption tower storey's 2 m shell: a chamfered octagon on its centre block that reaches half a block into the ring, riveted panels,
a riveted flange band at each storey joint, a flat cap on the top storey, a base flange on the bottom one and the half pipes of its ports.
Writes the models, textures and block state. Run from the repository root."""
from tower_decks import composite, deck, flat_lid
import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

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
    out = [
        {'from': [r(8 - w), y0, r(8 - half)], 'to': [r(8 + w), y1, r(8 + half)], 'faces': {'north': side('flat', 2 * w), 'south': side('flat', 2 * w)}},
        {'from': [r(8 - half), y0, r(8 - w)], 'to': [r(8 + half), y1, r(8 + w)], 'faces': {'east': side('flat', 2 * w), 'west': side('flat', 2 * w)}},
    ]
    s = chamfer * math.sqrt(2)
    # A square turned 45° about (±w, ±w) puts one face on each chamfer.
    for cx in (-w, w):
        for cz in (-w, w):
            out.append({'from': [r(8 + cx - s / 2), y0, r(8 + cz - s / 2)], 'to': [r(8 + cx + s / 2), y1, r(8 + cz + s / 2)],
                        'rotation': {'angle': 45, 'axis': 'y', 'origin': [r(8 + cx), y0, r(8 + cz)]},
                        'faces': {d: side('diag', s) for d in ('north', 'south', 'east', 'west')}})
    if top: out.append(deck(half, w, y1, 'up', top))
    if bottom: out.append(deck(half, w, y0, 'down', bottom))
    return out


# shell.png, 32 × 32, one texel per model pixel: the straight panel at (0,0) 16 × 16, the diagonal panel at (16,0) 12 × 16,
# the band rows at (0,16) straight and (18,16) diagonal, a plain plate for the cap at (0,20) 32 × 4.
def panel(kind, width):
    if kind == 'flat': return {'texture': '#shell', 'uv': [0, 0, r(width / 2), 8]}
    return {'texture': '#shell', 'uv': [8, 0, r(8 + width / 2), 8]}


def band(kind, width, row=8):
    # Row 8 is the upper half of a joint (lit edge), row 9 the lower half (rivets over a shadow line).
    start = 0 if kind == 'flat' else 9
    return {'texture': '#shell', 'uv': [start, row, start + round(width) / 2, row + 1]}


def body(foot=False):
    elements = octagon(HALF, CHAMFER, 0, 16, panel)
    # The flange halves at the storey's top and bottom, one pixel proud; two storeys meet in one riveted band.
    for y0, y1, row in ((0, 2, 8), (14, 16, 9)):
        if foot and y0 == 0:
            elements += base()
            continue
        elements += octagon(HALF + 1, CHAMFER + 1 - math.sqrt(2) + 1, y0, y1, lambda kind, width: band(kind, width, row), '#deck', '#deck')
    return elements


def cap():
    collar = octagon(16, 16 * (2 - math.sqrt(2)), 16, 17, lambda kind, width: band(kind, width))
    return collar + flat_lid(16, 17)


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
    # Recess the pipe into a bolted mounting plate. Keep the pipe mouth on the ring boundary.
    seat = {'from': [2, 2, -10], 'to': [14, 14, -8], 'faces': {
        'north': {'uv': [10, 10, 16, 16], 'texture': '#shell'},
        'up': {'uv': [0, 10, 6, 11], 'texture': '#shell'},
        'down': {'uv': [0, 11, 6, 12], 'texture': '#shell'},
        **{side: {'uv': [0, 11, 6, 12], 'rotation': 90, 'texture': '#shell'} for side in ('east', 'west')}}}
    return [seat, tube(-14, -10), rim]


def textures():
    folder = A / 'textures/block'
    from generate_column_textures import SILVER as palette, finish_panel
    from tower_decks import lid_texture
    dark, edge, shadow, steel, light, glint = (palette[i] for i in (2, 4, 6, 7, 9, 10))
    shell = Image.new('RGB', (32, 32), steel)
    draw = ImageDraw.Draw(shell)

    # A broad reflection on the flats, with a darker return on the chamfers.
    for start, ramp in ((0, '4678899998887764'), (16, '467778889874')):
        for y in range(16):
            for x, value in enumerate(ramp):
                tone = int(value)
                if y in (2, 13):
                    tone -= 1
                elif (4 <= x <= 6 and 3 <= y <= 8 and not start) or (x == 8 and 7 <= y <= 11 and start):
                    tone += 1
                elif 9 <= x <= 11 and 9 <= y <= 12 and not start:
                    tone += 1
                draw.point((start+x, y), palette[tone])
        for x, y, length, delta in ((3,4,3,8),(7,6,3,-7),(2,9,4,7),(6,11,2,8),(4,12,3,-6)):
            for u in range(x, x+length):
                pos = (start+u, y if not start else 15-y)
                draw.point(pos, tuple(c+delta for c in shell.getpixel(pos)))

    # Separate the 17 px flats and 12 px chamfers. The wider foot uses one extra texel.
    for start, width, bolts in ((0, 17, (3, 13)), (18, 12, (2, 9))):
        for x in range(width + 1):
            d = min(x, width - 1 - x)
            face = 4 if d <= 0 else 7 if d >= width // 3 else 6
            for y, tone in enumerate((face + 2, face, face - 1, 3), 16):
                draw.point((start + x, y), palette[tone])
        for x in bolts:
            draw.point((start + x, 17), glint)
            draw.point((start + x, 18), palette[2])

    for y, color in enumerate((light, shadow, steel, edge), 20):
        draw.line((0, y, 19, y), color)
    draw.line((3, 20, 5, 20), glint)
    draw.rectangle((20, 20, 31, 31), fill=steel, outline=dark)
    draw.line(((20, 30), (20, 20), (30, 20)), light)
    for x in (21, 30):
        for y in (21, 29):
            draw.point((x, y), dark)
            draw.point((x, y + 1), glint)
    finish_panel(shell, 0, 16, 1)
    finish_panel(shell, 16, 12, 2)
    shell.save(folder / 'absorption_tower/shell.png')

    # Planar UVs wrap each octagonal lip. Leave the centre clear for the stepped inlet.
    deck = Image.new('RGB', (32, 32), steel)
    draw = ImageDraw.Draw(deck)
    for y in range(32):
        for x in range(32):
            dx, dz = abs(x - 15.5), abs(y - 15.5)
            inset = min(16 - max(dx, dz), (24 - dx - dz) / math.sqrt(2))
            if inset < 1:
                draw.point((x, y), palette[7] if x + y < 15 else palette[6])
            elif inset < 2:
                draw.point((x, y), shadow)
            elif 5 <= x <= 7 or 22 <= x <= 23:
                draw.point((x, y), light)
            elif 8 <= x <= 11:
                draw.point((x, y), palette[6])
            elif x >= 25 or y >= 28:
                draw.point((x, y), palette[3])
            elif y == 27:
                draw.point((x, y), shadow)
            elif x == 15 and 3 <= y <= 5:
                draw.point((x, y), dark)
            elif x == 16 and 3 <= y <= 5:
                draw.point((x, y), light)
            elif x == 15 and 26 <= y <= 27:
                draw.point((x, y), edge)
    deck.save(folder / 'absorption_tower/deck.png')
    lid_texture(folder / 'absorption_tower')


def models():
    tex = {'particle': TEX + 'shell', 'shell': TEX + 'shell', 'deck': TEX + 'deck', 'pipe': f'{NS}:block/transport/stainless_steel_pipes'}
    for name, elements in (('body', body()), ('cap', cap()), ('base', body(True)), ('stub', stub())):
        model = {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': tex, 'elements': elements}
        # The pipe textures have see-through pixels, as on Create's own pipes.
        if name == 'stub': model['render_type'] = 'minecraft:cutout'
        path = MODELS / (name + '.json')
        write(path, composite(path, model))
    # The item shows a whole top storey.
    path = MODELS / 'large_absorption_tower.json'
    write(path, composite(path, {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': tex, 'elements': body() + cap()}))
    model = lambda n: f'{NS}:block/absorption_tower/{n}'
    parts = [{'when': {'part': 'inlet|middle|top'}, 'apply': {'model': model('body')}},
             {'when': {'part': 'top'}, 'apply': {'model': model('cap')}},
             {'when': {'part': 'bottom'}, 'apply': {'model': model('base')}}]
    for facing, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        parts.append({'when': {'part': 'bottom|inlet|top', 'facing': facing}, 'apply': {'model': model('stub'), 'y': y}})
        parts.append({'when': {'facing': facing}, 'apply': {'model': model('ladder'), 'y': (y + 180) % 360}})
    write(A / 'blockstates/large_absorption_tower.json', {'multipart': parts})


if __name__ == '__main__':
    textures(); models()
    print('Wrote the absorption tower shell')
