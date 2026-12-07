"""Block models and textures of the direct contact cooler (水洗冷却塔): a white-painted 3x3 tank shell (drawn from the centre cell,
pixels -16..32 across, inset 2 px) stacked in sections, the stainless pressure vessel inside fully covered; only its nozzles show.
Sections (facing north, ports on the north face of the 3x3): bottom = hot water out, inlet = compressed gas in, middle = plain,
top = cooling water in + cold gas out on the roof. Instruments (thermometers by each port, pressure gauges on the gas sections)
show what the machine is doing.
"""
import json
import random
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
NAME = 'direct_contact_cooler'
LO, HI = -14, 30                       # shell faces, 2 px inside the 3x3 so the ports end flush with it
T = lambda n: MOD + 'block/' + NAME + '/' + n
TEX = {n: T(n) for n in ('shell', 'shell_edge', 'band', 'band_edge', 'base', 'base_edge', 'roof_corner', 'roof_edge', 'roof_centre', 'flange', 'dial')}
TEX.update({'thermo': T('thermometer'), 'steel': T('flange'), 'bore': 'minecraft:block/black_concrete', 'particle': T('shell')})


# Create's texture rules (learned from Create's fluid tank, casings, gauges and Diesel Generators' distillation tank): a few
# hand-picked shades per material with warm highlights and cool shadows, 2 px bevelled frames (light top-left, dark bottom-right),
# rivets as a highlight + shadow pixel pair, a soft vertical sheen instead of noise, and stainless straps at the joints.
# Light brushed stainless, not paint: cool grey with a slight blue cast, warm only in the brightest highlight.
PAINT = [(226, 229, 232), (200, 206, 213), (181, 188, 197), (162, 170, 181), (136, 144, 158), (110, 118, 133)]
STEEL = [(236, 240, 244), (206, 212, 220), (170, 178, 190), (132, 140, 156), (96, 102, 120), (62, 66, 82)]       # stainless ramp
CREAM, INK, RED = (244, 236, 214), (52, 48, 56), (204, 58, 50)


def px(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), tuple(c) + (255,))


def sheen(im, ramp, x0, x1, y0, y1):
    """Create's vertical sheen: a lighter stripe a third in, darkening to the right."""
    w = x1 - x0
    for x in range(x0, x1):
        t = (x - x0) / max(1, w - 1)
        c = ramp[1] if t < .15 else ramp[0] if t < .4 else ramp[1] if t < .7 else ramp[2]
        for y in range(y0, y1):
            px(im, x, y, c)


def strap(im, y):
    """A stainless strap three pixels tall, as on Create tanks with bands."""
    for x in range(im.width):
        px(im, x, y, STEEL[0]); px(im, x, y + 1, STEEL[3])
        if x % 6 == 3: px(im, x, y, (250, 252, 255)); px(im, x, y + 1, STEEL[4])


def frame_left(im, y0, y1):
    for y in range(y0, y1):
        px(im, 0, y, PAINT[4]); px(im, 1, y, PAINT[0]); px(im, 2, y, PAINT[2])
    for y in range(y0 + 1, y1 - 1, 7):
        px(im, 1, y, STEEL[0]); px(im, 1, y + 1, STEEL[4])


def brushed(im, edge, seed):
    """Brushed metal: irregular faint vertical grain (no repeating stripe), a broad highlight a third in from the edge tile's
    outer side, and a few faint stains; the middle tile carries no sheen so the three columns read as one plate."""
    rnd = random.Random(seed)
    grain = [rnd.choice((0, 0, 0, 1, 1, -1)) for _ in range(16)]
    for x in range(16):
        light = (2.2 - abs(x - 5) * .45) if edge else (x - 8) * -.06   # the cylinder-ish highlight near the corner
        for y in range(16):
            v = 2.6 - (max(0, light) if edge else light) * .9 - grain[x] * .5 + rnd.choice((0, 0, 0, .5, -.5))
            i = max(0.0, min(4.0, v))
            lo, hi = PAINT[int(i)], PAINT[min(5, int(i) + 1)]
            f = i - int(i)
            px(im, x, y, tuple(round(lo[k] + (hi[k] - lo[k]) * f) for k in range(3)))
    for _ in range(3):
        x, y = rnd.randrange(16), rnd.randrange(16)
        px(im, x, y, PAINT[3])


def side(edge, band):
    """band: None, 'top' (a strap a few pixels under the section top, off the block joint) or 'foot' (a strap above the foot)."""
    im = Image.new('RGBA', (16, 16))
    brushed(im, edge, 11 if edge else 5)
    if edge:
        frame_left(im, 0, 16)
    if band == 'top': strap(im, 4)
    if band == 'foot':
        strap(im, 11)
        for x in range(16):
            px(im, x, 15, PAINT[4])
    return im


def roof(kind):
    im = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            px(im, x, y, PAINT[2] if (x + y) % 13 > 3 else PAINT[1])       # the diagonal sheen of Create's tank tops
    if kind in ('edge', 'corner'):
        for x in range(16):
            px(im, x, 0, PAINT[4]); px(im, x, 1, PAINT[0]); px(im, x, 2, PAINT[2])
    if kind == 'corner':
        for y in range(16):
            px(im, 0, y, PAINT[4]); px(im, 1, y, PAINT[0]); px(im, 2, y, PAINT[2])
        px(im, 1, 1, PAINT[4])
    if kind in ('edge', 'corner'):
        for x in range(4, 16, 5):
            px(im, x, 1, STEEL[0]); px(im, x + 1, 1, STEEL[4])
    if kind == 'centre':                                                  # a bolted manway
        for x in range(4, 12):
            for y in range(4, 12):
                px(im, x, y, STEEL[1] if x < 11 and y < 11 else STEEL[3])
        for x in range(4, 12):
            px(im, x, 4, STEEL[0]); px(im, 4, x, STEEL[0]); px(im, x, 11, STEEL[4]); px(im, 11, x, STEEL[4])
        for x, y in ((5, 5), (9, 5), (5, 9), (9, 9)):
            px(im, x, y, STEEL[0]); px(im, x + 1, y + 1, STEEL[5])
    return im


def bevel(im, ramp, x0, y0, x1, y1):
    for x in range(x0, x1):
        px(im, x, y0, ramp[0]); px(im, x, y1 - 1, ramp[4])
    for y in range(y0, y1):
        px(im, x0, y, ramp[0]); px(im, x1 - 1, y, ramp[4])
    px(im, x1 - 1, y0, ramp[2]); px(im, x0, y1 - 1, ramp[2])


def textures():
    folder = ASSETS / 'textures/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob('*.png'):
        old.unlink()
    for name, band in (('shell', None), ('band', 'top'), ('base', 'foot')):
        side(False, band).save(folder / (name + '.png'))
        side(True, band).save(folder / (name + '_edge.png'))
    for kind in ('corner', 'edge', 'centre'):
        roof(kind).save(folder / ('roof_' + kind + '.png'))
    flange = Image.new('RGBA', (16, 16))
    sheen(flange, STEEL, 0, 16, 0, 16)
    bevel(flange, STEEL, 0, 0, 16, 16)
    bevel(flange, STEEL, 1, 1, 15, 15)
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        px(flange, x, y, STEEL[0]); px(flange, x + 1, y + 1, STEEL[5])
    flange.save(folder / 'flange.png')
    # Gauge in the manner of Create's boiler gauge: a bevelled stainless frame, a cream face, a blue-yellow-red arc and a dark needle.
    dial = Image.new('RGBA', (16, 16))
    sheen(dial, STEEL, 0, 16, 0, 16)
    bevel(dial, STEEL, 0, 0, 16, 16)
    for x in range(2, 14):
        for y in range(2, 14):
            px(dial, x, y, CREAM)
    bevel(dial, [(255, 250, 236), 0, (226, 214, 186), 0, (196, 182, 150)], 2, 2, 14, 14)
    for x, c in ((3, (80, 120, 200)), (4, (80, 120, 200)), (5, (120, 170, 120)), (6, (230, 200, 80)), (7, (230, 200, 80)), (8, (236, 150, 60)),
                 (9, (236, 150, 60)), (10, RED), (11, RED), (12, RED)):
        px(dial, x, 4 if 5 <= x <= 10 else 5, c)
    for x, y in ((7, 11), (7, 10), (8, 9), (8, 8), (9, 7), (9, 6)):
        px(dial, x, y, INK)
    px(dial, 6, 11, STEEL[3]); px(dial, 8, 11, STEEL[3])
    dial.save(folder / 'dial.png')
    thermo = Image.new('RGBA', (16, 16))
    sheen(thermo, STEEL, 0, 16, 0, 16)
    bevel(thermo, STEEL, 4, 0, 12, 16)
    for y in range(2, 14):
        for x in range(6, 10):
            px(thermo, x, y, CREAM)
        if y % 2 == 0: px(thermo, 6, y, INK)
    for y in range(5, 12):
        px(thermo, 8, y, RED)
    for x in range(7, 10):
        for y in range(11, 14):
            px(thermo, x, y, RED)
    px(thermo, 7, 11, (240, 140, 120))
    thermo.save(folder / 'thermometer.png')


def face(tex, uv):
    return {'uv': [round(v, 3) for v in uv], 'texture': '#' + tex}


def cube(lo, hi, faces):
    elements.append({'from': list(lo), 'to': list(hi), 'faces': faces})


def all_faces(lo, hi, tex):
    sx, sy, sz = (min(16, hi[i] - lo[i]) for i in range(3))
    cube(lo, hi, {'north': face(tex, [0, 0, sx, sy]), 'south': face(tex, [0, 0, sx, sy]), 'east': face(tex, [0, 0, sz, sy]),
                  'west': face(tex, [0, 0, sz, sy]), 'up': face(tex, [0, 0, sx, sz]), 'down': face(tex, [0, 0, sx, sz])})


def shell(top_y, roof, skin):
    """The four walls in tile-wide columns so the plate texture tiles 1:1, like a connected Create tank: the outer columns carry
    the riveted frame on the outer side, every column the stainless strap at the joint (and at the foot of the bottom section)."""
    cols = [(LO, 0), (0, 16), (16, HI)]
    h = top_y
    plain, edge = skin, skin + '_edge'

    def uv(i, low_is_left):
        w = cols[i][1] - cols[i][0]
        if i == 1: return face(plain, [0, 0, 16, h])
        left = (i == 0) == low_is_left            # this column is on the viewer's left: frame on the left of the tile
        return face(edge, [0, 0, w, h] if left else [w, 0, 0, h])

    for i, (a, b) in enumerate(cols):
        cube((a, 0, LO), (b, h, HI), {'north': uv(i, False), 'south': uv(i, True)})
        cube((LO, 0, a), (HI, h, b), {'west': uv(i, True), 'east': uv(i, False)})
    if roof:
        # Nine roof tiles: framed corners and edges turned to face out, a bolted manway in the middle.
        for i, (x0, x1) in enumerate(cols):
            for j, (z0, z1) in enumerate(cols):
                w, d = x1 - x0, z1 - z0
                if i == 1 and j == 1: f = face('roof_centre', [0, 0, 16, 16])
                elif i != 1 and j != 1:
                    f = face('roof_corner', [0, 0, 14, 14]); f['rotation'] = {(0, 0): 0, (2, 0): 90, (2, 2): 180, (0, 2): 270}[(i, j)]
                else:
                    f = face('roof_edge', [0, 0, 16, 14]); f['rotation'] = {(1, 0): 0, (2, 1): 90, (1, 2): 180, (0, 1): 270}[(i, j)]
                cube((x0, top_y - .01, z0), (x1, top_y, z1), {'up': f})


def port_north(y):
    """A Create-pipe port (6 px bore in a 10 px stainless frame) flush with the north face of the 3x3, on a stainless pad."""
    cube((1, y - 7, LO - .5), (15, y + 7, LO), {'north': face('flange', [1, 1, 15, 15]), 'east': face('flange', [0, 0, .5, 14]), 'west': face('flange', [0, 0, .5, 14]), 'up': face('flange', [0, 0, 14, .5]), 'down': face('flange', [0, 0, 14, .5])})
    for (x0, x1), (y0, y1) in (((3, 5), (-5, 5)), ((11, 13), (-5, 5)), ((5, 11), (-5, -3)), ((5, 11), (3, 5))):
        all_faces((x0, y + y0, -16), (x1, y + y1, LO - .5), 'steel')
    all_faces((5, y - 3, -15), (11, y + 3, LO - .5), 'bore')


def port_top(y):
    all_faces((3, y - 1, 3), (13, y, 13), 'steel')                                   # neck through the roof
    for (x0, x1), (z0, z1) in (((3, 5), (3, 13)), ((11, 13), (3, 13)), ((5, 11), (3, 5)), ((5, 11), (11, 13))):
        all_faces((x0, y, z0), (x1, 16, z1), 'steel')
    all_faces((5, y, 5), (11, 15, 11), 'bore')


def thermometer(x, y):
    all_faces((x + 1, y - 1, LO - .5), (x + 2, y, LO), 'steel')                       # its pocket in the shell
    cube((x, y, LO - 1), (x + 3, y + 8, LO), {'north': face('thermo', [5, 0, 11, 16]), 'east': face('steel', [0, 0, 1, 8]),
                                             'west': face('steel', [0, 0, 1, 8]), 'up': face('steel', [0, 0, 3, 1]), 'down': face('steel', [0, 0, 3, 1])})


def gauge(x, y):
    all_faces((x + 2.5, y - 2, LO - 1), (x + 3.5, y, LO), 'steel')                    # the stem
    cube((x, y, LO - 1.5), (x + 6, y + 6, LO - .5), {'north': face('dial', [0, 0, 16, 16]), 'east': face('steel', [0, 0, 1, 6]),
                                                    'west': face('steel', [0, 0, 1, 6]), 'up': face('steel', [0, 0, 6, 1]), 'down': face('steel', [0, 0, 6, 1])})


def section(kind):
    elements.clear()
    if kind == 'top':
        shell(13, True, 'band')
        port_top(14)
        port_north(6)
        thermometer(18, 2)                      # cooling water in
        thermometer(-9, 2)                      # cold gas out
        gauge(-5, 3)                            # vessel pressure
    else:
        shell(16, False, {'bottom': 'base', 'inlet': 'band'}.get(kind, 'shell'))
        if kind == 'bottom':
            port_north(8)
            thermometer(18, 4)                  # hot water out
        elif kind == 'inlet':
            port_north(8)
            thermometer(18, 4)                  # compressed gas in
            gauge(-9, 5)                        # inlet pressure
    if kind == 'bottom':
        cube((LO, 0, LO), (HI, .01, HI), {'down': face('flange', [0, 0, 16, 16])})
    for e in elements:
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, e
    return {'textures': TEX, 'elements': [dict(e) for e in elements]}


elements = []


def main():
    textures()
    folder = ASSETS / 'models/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    kinds = ('bottom', 'inlet', 'middle', 'top')
    for kind in kinds:
        (folder / (kind + '.json')).write_text(json.dumps(section(kind), indent=1) + '\n')
    variants = {}
    for facing, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        for kind in kinds:
            v = {'model': MOD + 'block/' + NAME + '/' + kind}
            if y: v['y'] = y
            variants['facing=%s,section=%s' % (facing, kind)] = v
    (ASSETS / 'blockstates' / (NAME + '.json')).write_text(json.dumps({'variants': variants}, indent=2) + '\n')
    (ASSETS / 'models/item' / (NAME + '.json')).write_text(json.dumps({'parent': MOD + 'block/' + NAME + '/inlet', 'display': {
        'gui': {'rotation': [30, 225, 0], 'scale': [.2, .2, .2]}, 'ground': {'scale': [.15, .15, .15]},
        'fixed': {'scale': [.25, .25, .25]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [.2, .2, .2]},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [.15, .15, .15]}}}, indent=2) + '\n')


if __name__ == '__main__':
    main()
