"""Block models and textures of the plate-fin main heat exchanger (板翅式換熱器): one tall brazed aluminium core (x/z 2..14) built from a stack of
cells, Create fluid tank tiles recoloured light aluminium. Sections: bottom (cold end), middle (plain core with a seam), top (warm end).
Top and bottom cells carry three stepped half-cylinder headers with copper nozzles: front (north), east (= L) and west (= R) of a north model.
Run: GRADLE_USER_HOME=/workspace/.gradle-home python3 tools/generate_plate_fin_heat_exchanger.py
"""
import json
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_direct_contact_cooler as c
import generate_molecular_sieve_adsorber as m

NAME = 'plate_fin_heat_exchanger'
MOD, ASSETS = c.MOD, c.ASSETS
# brazed aluminium: lighter than the cooler's paint, with a slight blue cast
ALUMINIUM = [(240, 244, 249), (218, 225, 234), (196, 206, 218), (172, 184, 199), (146, 158, 175), (118, 130, 148)]
T = lambda n: MOD + 'block/%s/%s' % (NAME, n)
TEX = {'vt': T('core_t'), 'vm': T('core_m'), 'vb': T('core_b'), 'dome': T('dome'), 'alu': T('flange'), 'hdr': T('header'), 'pipe': 'create:block/pipes', 'particle': T('core_m')}


def textures():
    folder = ASSETS / 'textures/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    c.PAINT = ALUMINIUM
    im = c.create_tank('fluid_tank_connected')
    for tile, r in (('t', 0), ('m', 1), ('b', 2)):
        im.crop((0, r * 16, 16, r * 16 + 16)).save(folder / ('core_' + tile + '.png'))
    c.create_tank('fluid_tank_top_connected').crop((0, 48, 16, 64)).save(folder / 'dome.png')
    flange = Image.new('RGBA', (16, 16))
    c.sheen(flange, ALUMINIUM, 0, 16, 0, 16)
    c.bevel(flange, ALUMINIUM, 0, 0, 16, 16)
    c.bevel(flange, ALUMINIUM, 1, 1, 15, 15)
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        c.px(flange, x, y, ALUMINIUM[0]); c.px(flange, x + 1, y + 1, ALUMINIUM[5])
    flange.save(folder / 'flange.png')
    hdr = Image.new('RGBA', (16, 16))
    dark = ALUMINIUM[2:] + [(92, 102, 120)]
    c.sheen(hdr, dark, 0, 16, 0, 16)
    c.bevel(hdr, dark, 0, 0, 16, 16)
    hdr.save(folder / 'header.png')


def box(lo, hi, tex, vside=None):
    m.box(lo, hi, tex, vside)


def header(side, y0, half=5.5):
    """A stepped half-cylinder header on one face (side north/east/west) centred at height y0, with a copper nozzle reaching the block face.
    u runs along the face (0..16), d is the depth from the block face inwards (0 = face)."""
    def xz(u0, u1, d0, d1):
        if side == 'north': return (u0, d0), (u1, d1)
        if side == 'east': return (16 - d1, u0), (16 - d0, u1)
        return (d0, u0), (d1, u1)
    def put(u0, u1, d0, d1, y_lo, y_hi, tex):
        (x0, z0), (x1, z1) = xz(u0, u1, d0, d1)
        box((x0, y_lo, z0), (x1, y_hi, z1), tex)
    for u0, u1, d0, d1 in ((2, 14, 1, 1.5), (3, 13, .6, 1), (4.5, 11.5, .3, .6)):
        put(u0, u1, d0, d1, y0 - half, y0 + half, 'hdr')
    for y in (y0 - half - .5, y0 + half - .5):                       # straps at both ends of the header
        put(1.5, 14.5, .8, 1.5, y, y + 1, 'alu')
    (x0, z0), (x1, z1) = xz(5, 11, 0, 1)
    m.pipe((x0, y0 - 3, z0), (x1, y0 + 3, z1), 'z' if side == 'north' else 'x')


def section(kind):
    c.elements.clear()
    if kind == 'bottom':
        box((1, 0, 1), (15, 2, 15), 'alu')                      # base plate
        box((1.5, 2, 1.5), (14.5, 16, 14.5), 'vb', (0, 14))
        for side in ('north', 'east', 'west'):
            header(side, 8)
    elif kind == 'middle':
        box((1.5, 0, 1.5), (14.5, 16, 14.5), 'vm')
        box((1, 7, 1), (15, 9, 15), 'alu')                          # brazed seam band
    else:
        box((1.5, 0, 1.5), (14.5, 13, 14.5), 'vt', (3, 16))
        box((3, 14, 3), (13, 15, 13), 'dome')
        box((5, 15, 5), (11, 16, 11), 'dome')
        box((1, 12.5, 1), (15, 14, 15), 'alu')                      # top closure band
        for side in ('north', 'east', 'west'):
            header(side, 7)
    return {'textures': TEX, 'elements': [dict(e) for e in c.elements]}


def main():
    textures()
    folder = ASSETS / 'models/block' / NAME
    folder.mkdir(parents=True, exist_ok=True)
    kinds = ('bottom', 'middle', 'top')
    for kind in kinds:
        (folder / (kind + '.json')).write_text(json.dumps(section(kind), indent=1) + '\n')
    variants = {}
    for facing, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        for kind in kinds:
            v = {'model': T(kind)}
            if y: v['y'] = y
            variants['facing=%s,section=%s' % (facing, kind)] = v
    (ASSETS / 'blockstates' / (NAME + '.json')).write_text(json.dumps({'variants': variants}, indent=2) + '\n')
    (ASSETS / 'models/item' / (NAME + '.json')).write_text(json.dumps({'parent': T('top'), 'display': {
        'gui': {'rotation': [30, 225, 0], 'scale': [.45, .45, .45]}, 'ground': {'scale': [.3, .3, .3]},
        'fixed': {'scale': [.5, .5, .5]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [.4, .4, .4]},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [.3, .3, .3]}}}, indent=2) + '\n')


if __name__ == '__main__':
    main()
