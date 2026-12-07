"""Block models and textures of the molecular sieve adsorber (分子ふるい吸着器): two stainless pressure vessels (columns x 0 and 2, three
cells tall, Create fluid tank tiles recoloured by the direct contact cooler generator) around a valve skid (column 1: header pipes, valves,
silencer; controller = regeneration heater). Models face north (front = north); x 0 is the viewer's left, so the east side of a north model.
Run: GRADLE_USER_HOME=/workspace/.gradle-home python3 tools/generate_molecular_sieve_adsorber.py
"""
import json
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_direct_contact_cooler as c

NAME = 'molecular_sieve_adsorber'
MOD = c.MOD
ASSETS = c.ASSETS
TEX = {'vt': MOD + 'block/%s/vessel_t' % NAME, 'vm': MOD + 'block/%s/vessel_m' % NAME, 'vb': MOD + 'block/%s/vessel_b' % NAME,
       'dome': MOD + 'block/%s/dome' % NAME, 'steel': MOD + 'block/%s/flange' % NAME, 'dial': MOD + 'block/direct_contact_cooler/dial',
       'brass': 'create:block/brass_casing', 'copper': 'create:block/copper_casing', 'pipe': 'create:block/pipes', 'andesite': 'create:block/andesite_casing', 'handle': 'create:block/valve_handle/valve_handle_red',
       'bore': 'minecraft:block/black_concrete', 'particle': MOD + 'block/%s/vessel_m' % NAME}


def textures():
    folder = ASSETS / 'textures/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    im = c.create_tank('fluid_tank_connected')
    for tile, r in (('t', 0), ('m', 1), ('b', 2)):
        im.crop((0, r * 16, 16, r * 16 + 16)).save(folder / ('vessel_' + tile + '.png'))
    c.create_tank('fluid_tank_top_connected').crop((0, 48, 16, 64)).save(folder / 'dome.png')
    flange = Image.new('RGBA', (16, 16))
    c.sheen(flange, c.STEEL, 0, 16, 0, 16)
    c.bevel(flange, c.STEEL, 0, 0, 16, 16)
    c.bevel(flange, c.STEEL, 1, 1, 15, 15)
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        c.px(flange, x, y, c.STEEL[0]); c.px(flange, x + 1, y + 1, c.STEEL[5])
    flange.save(folder / 'flange.png')


def box(lo, hi, tex, vside=None):
    """A box with one texture; vside = (v0, v1) to map a tank tile's height onto the side faces."""
    sx, sy, sz = (hi[i] - lo[i] for i in range(3))
    v = vside or (0, sy)
    f = lambda u0, u1, w: c.face(tex, [u0, v[0], u1, v[1]])
    c.cube(lo, hi, {'north': f(lo[0], hi[0], sx), 'south': f(lo[0], hi[0], sx), 'east': f(lo[2], hi[2], sz), 'west': f(lo[2], hi[2], sz),
                    'up': c.face(tex, [lo[0], lo[2], hi[0], hi[2]]), 'down': c.face(tex, [lo[0], lo[2], hi[0], hi[2]])})


def vessel(y, right):
    """right: this vessel is column 2 (skid on its east... see main), else column 0. The skid side is x 0 for column 0 and x 16 for column 2."""
    c.elements.clear()
    side = (0, 2) if not right else (14, 16)         # stub x range toward the skid
    if y == 0:
        for x in (3, 11):
            for z in (3, 11):
                box((x, 0, z), (x + 2, 4, z + 2), 'andesite')
        box((2, 4, 2), (14, 16, 14), 'vb', (0, 12))
        box((3, 3, 3), (13, 4, 13), 'steel')
        box((4, 6, 1), (12, 14, 2), 'steel')                       # side manway flange
        box((5.5, 7.5, .5), (10.5, 12.5, 1), 'brass')
        pipe((side[0], 2, 5), (side[1], 8, 11), 'x')               # outlet stub
    elif y == 1:
        box((2, 0, 2), (14, 16, 14), 'vm')
        box((7, 6, 0.5), (9, 8, 2), 'brass')                       # thermowell
    else:
        box((2, 0, 2), (14, 13, 14), 'vt', (3, 16))
        box((3, 13, 3), (13, 14.5, 13), 'dome')
        box((5, 14.5, 5), (11, 15.5, 11), 'dome')
        box((6.5, 15.5, 6.5), (9.5, 16, 9.5), 'steel')             # top manway
        box((7, 6, 0.5), (9, 8, 2), 'brass')
        pipe((side[0], 7, 5), (side[1], 13, 11), 'x')              # inlet stub
    return dump()


def pipe(lo, hi, axis):
    """A Create copper pipe run along axis; side faces use the plain pipe strip of create:block/pipes."""
    side = lambda rot: dict(c.face('pipe', [0, 0, 4, 8]), **({'rotation': 90} if rot else {}))
    end = c.face('pipe', [1, 11, 7, 15])
    f = {'x': dict(north=side(1), south=side(1), up=side(1), down=side(1), east=end, west=end),
         'z': dict(east=side(1), west=side(1), up=side(0), down=side(0), north=end, south=end),
         'y': dict(north=side(0), south=side(0), east=side(0), west=side(0), up=end, down=end)}[axis]
    c.cube(lo, hi, f)


def valve(x, y):
    """Switching valve on a header at height y: copper body with a red actuator handle on top."""
    box((x, y - 1, 4), (x + 4, y + 7, 12), 'copper')
    box((x + .5, y + 7, 6), (x + 3.5, y + 9, 10), 'handle')


def skid(y):
    c.elements.clear()
    if y == 2:
        pipe((0, 7, 5), (16, 13, 11), 'x')                         # top header to both vessel inlets
        for x in (1, 11):
            valve(x, 6)
        pipe((5, 7, 0), (11, 13, 5), 'z')                          # wet air inlet nozzle
        box((4, 6, .5), (12, 14, 1.5), 'steel')
        pipe((6, 0, 6), (10, 7, 10), 'y')                          # riser down to the heater
        box((6, 13, 6), (10, 14, 10), 'steel')
        box((5, 14, 5), (11, 16, 11), 'vm', (0, 2))                # vent silencer, open to the UP port
        box((4.5, 15.5, 4.5), (11.5, 16, 11.5), 'steel')
    elif y == 1:
        box((1, 2, 2), (15, 14, 14), 'copper')                     # regeneration heater
        box((2, 0, 3), (14, 2, 13), 'steel')
        pipe((5, 5, 14), (11, 11, 16), 'z')                        # regeneration gas nozzle
        box((4, 4, 15), (12, 12, 15.5), 'steel')
        box((9, 9, 1), (13, 13, 2), 'dial')
        pipe((6, 14, 6), (10, 16, 10), 'y')
    else:
        box((0, 0, 1), (16, 2, 15), 'andesite')                    # base frame over the burner
        pipe((0, 2, 5), (16, 8, 11), 'x')                          # bottom header from both vessel outlets
        for x in (1, 11):
            valve(x, 3)
        pipe((5, 2, 0), (11, 8, 5), 'z')                           # dry air outlet nozzle
        box((4, 1, .5), (12, 9, 1.5), 'steel')
        pipe((6, 8, 6), (10, 16, 10), 'y')                         # riser up to the heater
    return dump()


def dump():
    for e in c.elements:
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, e
    return {'textures': TEX, 'elements': [dict(e) for e in c.elements]}


def main():
    textures()
    folder = ASSETS / 'models/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob('*.json'):
        old.unlink()
    for y in range(3):
        (folder / ('skid_%d.json' % y)).write_text(json.dumps(skid(y), indent=1) + '\n')
        for x in (0, 2):
            (folder / ('vessel_%d_%d.json' % (x, y))).write_text(json.dumps(vessel(y, x == 2), indent=1) + '\n')
    model = lambda n: MOD + 'block/%s/%s' % (NAME, n)
    rot = (('north', 0), ('east', 90), ('south', 180), ('west', 270))
    ctrl, part = {}, {}
    for f, r in rot:
        v = {'model': model('skid_1')}
        if r: v['y'] = r
        ctrl['facing=' + f] = v
        for x in range(3):
            for y in range(3):
                v = {'model': model('skid_%d' % y if x == 1 else 'vessel_%d_%d' % (x, y))}
                if r: v['y'] = r
                part['facing=%s,x=%d,y=%d' % (f, x, y)] = v
    (ASSETS / 'blockstates' / (NAME + '.json')).write_text(json.dumps({'variants': ctrl}, indent=2) + '\n')
    (ASSETS / 'blockstates' / (NAME + '_part.json')).write_text(json.dumps({'variants': part}, indent=2) + '\n')
    (ASSETS / 'models/item' / (NAME + '.json')).write_text(json.dumps({'parent': model('skid_2')}, indent=2) + '\n')


if __name__ == '__main__':
    main()
