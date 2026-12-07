"""Block models and textures of the direct contact cooler (水洗冷却塔): a white-painted 3x3 tank shell (drawn from the centre cell,
pixels -16..32 across, inset 2 px) stacked in sections, the stainless pressure vessel inside fully covered; only its nozzles show.
Sections (facing north, ports on the north face of the 3x3): bottom = hot water out, inlet = compressed gas in, middle = plain,
top = cooling water in + cold gas out on the roof. Instruments (thermometers by each port, pressure gauges on the gas sections)
show what the machine is doing.
"""
import io
import json
import os
import zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
NAME = 'direct_contact_cooler'
LO, HI = -14, 30                       # shell faces, 2 px inside the 3x3 so the ports end flush with it
T = lambda n: MOD + 'block/' + NAME + '/' + n
TEX = {n: T(n) for n in [p + c + r for p in ('side_', 'roof_') for c in 'lmr' for r in 'tmb'] + ['flange', 'dial']}
TEX.update({'thermo': T('thermometer'), 'steel': T('flange'), 'bore': 'minecraft:block/black_concrete', 'particle': T('side_mm')})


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


def create_tank(sheet):
    """A tile sheet of Create's own fluid tank (its connected-texture sheet: columns single/left/middle/right, rows
    top/middle/bottom/single), recoloured from copper to white stainless by mapping each pixel's brightness onto PAINT."""
    jar = next(Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle')).glob(
        'caches/modules-2/files-2.1/maven.modrinth/create/*/*/create-*.jar'))
    with zipfile.ZipFile(jar) as z:
        im = Image.open(io.BytesIO(z.read('assets/create/textures/block/' + sheet + '.png'))).convert('RGBA')
    lum = lambda c: .299 * c[0] + .587 * c[1] + .114 * c[2]
    xy = [(x, y) for y in range(im.height) for x in range(im.width)]
    seen = [lum(im.getpixel(p)) for p in xy if im.getpixel(p)[3]]
    lo, hi = min(seen), max(seen)
    ramp = PAINT[::-1]
    for p in xy:
        c = im.getpixel(p)
        if not c[3]: continue
        t = (lum(c) - lo) / (hi - lo) * (len(ramp) - 1)
        i = min(int(t), len(ramp) - 2)
        a, b = ramp[i], ramp[i + 1]
        im.putpixel(p, tuple(round(a[k] + (b[k] - a[k]) * (t - i)) for k in range(3)) + (c[3],))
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
    for sheet, prefix in (('fluid_tank_connected', 'side_'), ('fluid_tank_top_connected', 'roof_')):
        im = create_tank(sheet)
        for c, col in enumerate('lmr'):
            for r, row in enumerate('tmb'):
                im.crop((16 + c * 16, r * 16, 32 + c * 16, r * 16 + 16)).save(folder / (prefix + col + row + '.png'))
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


def shell(top_y, roof, row):
    """The four walls in tile-wide columns so Create's tank tiles map 1:1 (the tower reads as one connected Create tank):
    row is the tile row, t/m/b for the top, middle and bottom sections; the outer columns keep their framed outer 14 px."""
    cols = [(LO, 0), (0, 16), (16, HI)]
    h = top_y

    def uv(i, low_is_left):
        col = 'lmr'[i] if low_is_left else 'rml'[i]           # the viewer's left column takes Create's left tile
        w = cols[i][1] - cols[i][0]
        u = 0 if col != 'r' else 16 - w
        return face('side_' + col + row, [u, 0, u + w, h])

    for i, (a, b) in enumerate(cols):
        cube((a, 0, LO), (b, h, HI), {'north': uv(i, False), 'south': uv(i, True)})
        cube((LO, 0, a), (HI, h, b), {'west': uv(i, True), 'east': uv(i, False)})
    if roof:
        # Create's 3x3 tank top: column by x (west to east), row by z (north to south), outer tiles keep their outer 14 px.
        for i, (x0, x1) in enumerate(cols):
            for j, (z0, z1) in enumerate(cols):
                u, v = (2 if i == 2 else 0), (2 if j == 2 else 0)
                f = face('roof_' + 'lmr'[i] + 'tmb'[j], [u, v, u + x1 - x0, v + z1 - z0])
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
        shell(13, True, 't')
        port_top(14)
        port_north(6)
        thermometer(18, 2)                      # cooling water in
        thermometer(-9, 2)                      # cold gas out
        gauge(-5, 3)                            # vessel pressure
    else:
        shell(16, False, 'b' if kind == 'bottom' else 'm')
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
