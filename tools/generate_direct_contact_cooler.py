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
TEX = {'shell': MOD + 'block/' + NAME + '/shell', 'shell_edge': MOD + 'block/' + NAME + '/shell_edge',
       'roof': MOD + 'block/' + NAME + '/roof', 'band': MOD + 'block/' + NAME + '/band', 'steel': MOD + 'block/stainless_steel_block',
       'dial': MOD + 'block/' + NAME + '/dial', 'thermo': MOD + 'block/' + NAME + '/thermometer', 'bore': 'minecraft:block/black_concrete',
       'particle': MOD + 'block/' + NAME + '/shell'}


def textures():
    folder = ASSETS / 'textures/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    rnd = random.Random(7)
    white = lambda: tuple(min(255, c + rnd.randint(-4, 3)) for c in (240, 242, 244)) + (255,)
    band, rivet, rivet_hi, seam = (170, 175, 181, 255), (128, 133, 140, 255), (214, 218, 222, 255), (206, 209, 213, 255)

    def shell(edge):
        im = Image.new('RGBA', (16, 16))
        for x in range(16):
            for y in range(16):
                im.putpixel((x, y), white())
        for x in range(16):                                  # the section joint: a grey band with rivets along the top
            im.putpixel((x, 0), band); im.putpixel((x, 1), band)
            if x % 4 == 1: im.putpixel((x, 1), rivet); im.putpixel((x, 0), rivet_hi)
        im.putpixel((15, 15), seam)
        for y in range(2, 16):
            im.putpixel((15, y), seam)                       # plate seam
            if edge:
                im.putpixel((0, y), (196, 200, 205, 255))
                if y % 4 == 3: im.putpixel((1, y), rivet); im.putpixel((1, y - 1), rivet_hi)
        return im

    shell(False).save(folder / 'shell.png')
    shell(True).save(folder / 'shell_edge.png')
    roof = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            roof.putpixel((x, y), white())
    for i in range(16):
        for p in ((i, 0), (0, i)):
            roof.putpixel(p, seam)
    roof.save(folder / 'roof.png')
    b = Image.new('RGBA', (16, 16), band)
    for x in range(16):
        if x % 4 == 1: b.putpixel((x, 7), rivet); b.putpixel((x, 6), rivet_hi)
    b.save(folder / 'band.png')
    # Dial: stainless ring, white face, scale ticks, red needle.
    d = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for x in range(16):
        for y in range(16):
            r = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** .5
            if r < 6: d.putpixel((x, y), (246, 246, 240, 255))
            elif r < 8: d.putpixel((x, y), (150, 156, 162, 255) if r < 7 else (112, 118, 126, 255))
    for p in ((3, 9), (4, 5), (7, 3), (11, 5), (12, 9)):
        d.putpixel(p, (40, 40, 40, 255))
    for p in ((7, 8), (8, 7), (9, 6), (10, 5)):
        d.putpixel(p, (200, 30, 30, 255))
    d.putpixel((7, 7), (40, 40, 40, 255)); d.putpixel((8, 8), (40, 40, 40, 255))
    d.save(folder / 'dial.png')
    # Thermometer: stainless case, white scale, red column and bulb.
    t = Image.new('RGBA', (16, 16), (150, 156, 162, 255))
    for y in range(1, 15):
        for x in range(5, 11):
            t.putpixel((x, y), (246, 246, 240, 255))
    for y in range(2, 14, 2):
        t.putpixel((5, y), (40, 40, 40, 255))
    for y in range(5, 13):
        t.putpixel((8, y), (200, 30, 30, 255))
    for x in range(7, 10):
        for y in range(12, 14):
            t.putpixel((x, y), (200, 30, 30, 255))
    t.save(folder / 'thermometer.png')


def face(tex, uv):
    return {'uv': [round(v, 3) for v in uv], 'texture': '#' + tex}


def cube(lo, hi, faces):
    elements.append({'from': list(lo), 'to': list(hi), 'faces': faces})


def all_faces(lo, hi, tex):
    sx, sy, sz = (min(16, hi[i] - lo[i]) for i in range(3))
    cube(lo, hi, {'north': face(tex, [0, 0, sx, sy]), 'south': face(tex, [0, 0, sx, sy]), 'east': face(tex, [0, 0, sz, sy]),
                  'west': face(tex, [0, 0, sz, sy]), 'up': face(tex, [0, 0, sx, sz]), 'down': face(tex, [0, 0, sx, sz])})


def shell(top_y, roof):
    """The four walls in 16 px columns so the plate texture tiles 1:1; the outer columns carry the riveted edge."""
    cols = [(LO, 0), (0, 16), (16, HI)]
    h = top_y
    for i, (a, b) in enumerate(cols):
        w = b - a
        edge = 'shell_edge' if i != 1 else 'shell'
        u0 = 16 - w if i == 0 else 0
        # north and south walls (x columns), west and east walls (z columns)
        cube((a, 0, LO), (b, h, HI), {
            'north': face(edge, [u0, 0, u0 + w, h] if i != 2 else [16, 0, 16 - w, h]),
            'south': face(edge, [16, 0, 16 - w, h] if i == 0 else [u0, 0, u0 + w, h]),
        })
        cube((LO, 0, a), (HI, h, b), {
            'west': face(edge, [u0, 0, u0 + w, h] if i != 2 else [16, 0, 16 - w, h]),
            'east': face(edge, [16, 0, 16 - w, h] if i == 0 else [u0, 0, u0 + w, h]),
        })
    if roof:
        cube((LO, top_y - .01, LO), (HI, top_y, HI), {'up': face('roof', [0, 0, 16, 16])})
        all_faces((LO - 1, top_y - 1, LO - 1), (HI + 1, top_y, HI + 1), 'band')      # the roof lip


def port_north(y):
    """A Create-pipe port (6 px bore in a 10 px stainless frame) flush with the north face of the 3x3, on a stainless pad."""
    all_faces((1, y - 7, LO - .5), (15, y + 7, LO), 'steel')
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
        shell(13, True)
        port_top(14)
        port_north(6)
        thermometer(18, 2)                      # cooling water in
        thermometer(-9, 2)                      # cold gas out
        gauge(-5, 3)                            # vessel pressure
    else:
        shell(16, False)
        if kind == 'bottom':
            port_north(8)
            thermometer(18, 4)                  # hot water out
        elif kind == 'inlet':
            port_north(8)
            thermometer(18, 4)                  # compressed gas in
            gauge(-9, 5)                        # inlet pressure
    if kind == 'bottom':
        cube((LO, 0, LO), (HI, .01, HI), {'down': face('roof', [0, 0, 16, 16])})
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
