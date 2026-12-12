#!/usr/bin/env python3
"""The gas tank container: a bare steel tank of regular octagonal section with a dished head at each end. Any square section from
1 x 1 to 5 x 5 forms a tank, at any length, lying along X or Z or standing upright. Writes its textures, models for every width, place
across and end, the block state, item model, loot, tags and the Ponder scene and catalog entry. Its names and step texts live in the
language files, which are edited by hand. Run from the repository root.

Models are authored with the run along Z, north (z = 0) being the tank's first end, and the section across X (a) and Y (b); the block
state turns a tank along X by y = 270 and an upright one by x = 90, so its first end is at the bottom. cell = a + size * b. Every block
draws the part of the octagon that lies in it; the four slanted sides are plates turned 45 degrees, cut into short pieces, each drawn
by the block its middle lies in."""
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_petrochemical_ponder import OUT, Structure, integer, named, string

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
D = ROOT / 'src/main/resources/data'
NS = 'create_refinery_n_reactors:'
BLOCK = 'gas_tank_container'
TEXTURES = 'gas_tank_container'  # the folder the models take their shell and head from; blocks built on this tank share it
WIDTHS = range(1, 6)
ENDS = {'single': (True, True), 'first': (True, False), 'middle': (False, False), 'last': (False, True)}
STEEL = {'shine': (125, 130, 135, 255), 'light': (84, 87, 91, 255), 'base': (72, 75, 79, 255), 'dark': (60, 63, 67, 255), 'weld': (34, 37, 41, 255)}
TAN = math.tan(math.pi / 8)


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def textures():
    """The shell: steel plate with a seam along each block's edges, so the plates of a tank meet at the block grid. The head is one
    flat steel, so the overlapping pieces of an end never disagree."""
    from PIL import Image, ImageDraw
    folder = A / 'textures/block' / BLOCK
    for old in folder.glob('*.png'): old.unlink()
    folder.mkdir(parents=True, exist_ok=True)
    image = Image.new('RGBA', (16, 16), STEEL['base'])
    fill = lambda x0, y0, x1, y1, colour: ImageDraw.Draw(image).rectangle((x0, y0, x1, y1), fill=colour)
    for sx, sy, length in ((3, 3, 3), (9, 5, 4), (4, 10, 2), (10, 12, 3)):
        fill(sx, sy, sx + length - 1, sy, STEEL['light']); fill(sx + 1, sy + 1, sx + length, sy + 1, STEEL['dark'])
    fill(0, 0, 15, 0, STEEL['weld']); fill(0, 0, 0, 15, STEEL['weld']); fill(1, 1, 15, 1, STEEL['shine']); fill(1, 1, 1, 15, STEEL['shine'])
    image.save(folder / 'shell.png')
    Image.new('RGBA', (16, 16), STEEL['light']).save(folder / 'head.png')


def uv(lo, hi):
    """A face's area of the sheet: its place within the block, so the pattern runs on across neighbouring blocks."""
    return [round(min(16, max(0, c)), 3) for c in (lo[0], 16 - hi[1], hi[0], 16 - lo[1])] if hi[0] - lo[0] <= 16 else [0, 0, 16, 16]


def box(lo, hi, faces, rotation=None):
    assert all(-16 <= c <= 32 for c in (*lo, *hi)), (lo, hi)
    out = {}
    for side, texture in faces.items():
        a, b = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}[side]
        out[side] = {'texture': '#' + texture, 'uv': uv((lo[a], lo[b]), (hi[a], hi[b]))}
    shape = {'from': [round(c, 3) for c in lo], 'to': [round(c, 3) for c in hi], 'faces': out}
    if rotation: shape['rotation'] = rotation
    return shape


def octagon(width, a, b, apothem, z0, z1, side, end):
    """The part of an octagonal prism round the section's middle, from z0 to z1, that block (a, b) of a width-wide section draws.
    side is the texture of its outer sides, end the face ('north' or 'south') its end shows, if any."""
    centre, half = 8 * width, apothem * TAN
    ox, oy = 16 * a, 16 * b
    shapes = []
    for (x0, x1, y0, y1), outer in (((centre - apothem, centre + apothem, centre - half, centre + half), ('east', 'west')),
                                    ((centre - half, centre + half, centre - apothem, centre + apothem), ('up', 'down'))):
        lo = [max(0, x0 - ox), max(0, y0 - oy), z0]
        hi = [min(16, x1 - ox), min(16, y1 - oy), z1]
        if lo[0] >= hi[0] or lo[1] >= hi[1]: continue
        bound = {'east': x1 - ox, 'west': x0 - ox, 'up': y1 - oy, 'down': y0 - oy}
        faces = {s: side for s in outer if 0 <= bound[s] <= 16 and abs((hi if s in ('east', 'up') else lo)['xyz'.index('x' if s in ('east', 'west') else 'y')] - bound[s]) < 1e-6}
        if end: faces[end] = 'head'
        if faces: shapes.append(box(lo, hi, faces))
    # The slanted sides: a plate as long as a side and as thick as the corner it fills, its outer face on the octagon.
    length, thick = 2 * half, (apothem - half) / math.sqrt(2)
    pieces = max(1, math.ceil(length / 12))
    for sx, sy in ((1, 1), (-1, 1), (-1, -1), (1, -1)):
        mid = (apothem + half) / 2
        ex, ey = sx * mid, sy * mid
        dx, dy = -sx / math.sqrt(2), sy / math.sqrt(2)
        nx, ny = sx / math.sqrt(2), sy / math.sqrt(2)
        for i in range(pieces):
            # The two end pieces reach a little past the octagon's corners, so no crack opens where they meet the flat sides.
            s0 = length * (i / pieces - .5) - (.15 if i == 0 else 0)
            s1 = length * ((i + 1) / pieces - .5) + (.15 if i == pieces - 1 else 0)
            px = centre + ex + dx * (s0 + s1) / 2 - nx * thick / 2
            py = centre + ey + dy * (s0 + s1) / 2 - ny * thick / 2
            if not (ox <= px < ox + 16 and oy <= py < oy + 16): continue
            lx, ly, piece = px - ox, py - oy, s1 - s0
            faces = {'up': side, 'down': side}
            if end: faces[end] = 'head'
            shapes.append(box((lx - piece / 2, ly - thick / 2, z0), (lx + piece / 2, ly + thick / 2, z1), faces,
                              {'angle': -45 if sx == sy else 45, 'axis': 'z', 'origin': [round(lx, 3), round(ly, 3), round((z0 + z1) / 2, 3)]}))
    return shapes


def head(width, a, b, apothem, base, depth, outward):
    """A dished head: steps of octagon narrowing on an ellipse from the shell at {@code base} out {@code depth} along {@code outward}."""
    steps = max(2, round(depth / 2))
    shapes = []
    for k in range(steps):
        near, far = depth * k / steps, depth * (k + 1) / steps
        radius = apothem * math.sqrt(1 - (near / (depth * 1.15)) ** 2)  # the first step is the shell itself, so no gap opens into it
        z0, z1 = (base - far, base - near) if outward < 0 else (base + near, base + far)
        shapes += octagon(width, a, b, radius, z0, z1, 'head', 'north' if outward < 0 else 'south')
    return shapes


def cell_model(width, a, b, first, last):
    apothem = 8 * width
    depth = min(4 * width, 6 if first and last else 13)
    z0, z1 = (depth if first else 0), (16 - depth if last else 16)
    shapes = octagon(width, a, b, apothem, z0, z1, 'shell', None)
    if first: shapes += head(width, a, b, apothem, z0, depth, -1)
    if last: shapes += head(width, a, b, apothem, z1, depth, 1)
    return shapes


def assets():
    texture = NS + f'block/{TEXTURES}/'
    textures_of = {'shell': texture + 'shell', 'head': texture + 'head', 'particle': texture + 'shell'}
    folder = A / f'models/block/{BLOCK}'
    for old in folder.glob('*.json'): old.unlink()
    def model(name, shapes):
        # Shapes reach into the neighbouring blocks, where ambient occlusion would darken them by blocks they do not touch.
        write(folder / f'{name}.json', {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': textures_of, 'elements': shapes})
        return NS + f'block/{BLOCK}/{name}'
    models = {}
    for width in WIDTHS:
        for cell in range(width * width):
            for ends, (first, last) in ENDS.items():
                models[width, cell, ends] = model(f'size_{width}_{cell}_{ends}', cell_model(width, cell % width, cell // width, first, last))
    loose = models[1, 0, 'single']
    variants = {}
    for axis, turn in (('z', {}), ('x', {'y': 270}), ('y', {'x': 90})):
        for size in range(6):
            for cell in range(25):
                for bottom in (False, True):
                    for top in (False, True):
                        ends = 'single' if bottom and top else 'first' if bottom else 'last' if top else 'middle'
                        path = models[max(1, size), cell if cell < size * size else 0, ends if size else 'single']
                        key = f'axis={axis},bottom={str(bottom).lower()},cell={cell},size={size},top={str(top).lower()}'
                        variants[key] = {'model': path, **turn}
    write(A / f'blockstates/{BLOCK}.json', {'variants': variants})
    write(A / f'models/item/{BLOCK}.json', {'parent': loose})


def data():
    write(D / f'create_refinery_n_reactors/loot_table/blocks/{BLOCK}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1,
        'entries': [{'type': 'minecraft:item', 'name': NS + BLOCK}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    tag = D / 'minecraft/tags/block/mineable/pickaxe.json'
    current = json.loads(tag.read_text())
    current['values'] = list(dict.fromkeys(current['values'] + [NS + BLOCK]))
    write(tag, current)


def tank(scene, first, width, length, axis):
    """A finished tank from {@code first} running length blocks along +axis, its block entities naming the controller at that corner."""
    run = 'xyz'.index(axis)
    for i in range(length):
        for p in range(width):
            for q in range(width):
                offset = [0, 0, 0]
                offset[run] = i
                cross = [k for k in range(3) if k != run]
                offset[cross[0]], offset[cross[1]] = p, q
                at = tuple(f + o for f, o in zip(first, offset))
                dx, dy, dz = offset
                a, b = {'z': (dx, dy), 'x': (width - 1 - dz, dy), 'y': (dx, width - 1 - dz)}[axis]
                nbt = [string('id', NS + BLOCK), named(11, 'LastKnownPos', b''.join(integer(c) for c in (3, *at)))]
                nbt += [named(3, 'Size', integer(width)), named(3, 'Height', integer(length))] if at == tuple(first) else \
                    [named(11, 'Controller', b''.join(integer(c) for c in (3, *first)))]
                scene.block(*at, NS + BLOCK, nbt=nbt, axis=axis, size=str(width), cell=str(a + width * b), bottom=str(i == 0).lower(),
                            top=str(i == length - 1).lower(), shape='plain')


def lesson():
    scene = Structure(11, 5)
    tank(scene, (1, 1, 1), 1, 3, 'x')
    tank(scene, (1, 1, 3), 2, 4, 'x')
    tank(scene, (6, 1, 5), 3, 3, 'y')
    scene.save(BLOCK)
    (A / f'ponder/plant/{BLOCK}.nbt').write_bytes((OUT / f'{BLOCK}.nbt').read_bytes())
    (OUT / f'{BLOCK}.nbt').unlink()
    steps = [{'target': [2, 1, 1], 'reveal': [1, 1, 1, 8, 3, 7], 'item': NS + BLOCK}, {'target': [7, 3, 6]}, {'target': [3, 1, 3]}]
    return {'id': BLOCK, 'size': 11, 'height': 5, 'scale': .55, 'formed': 'step_1', 'components': [BLOCK],
            'steps': [{'key': f'step_{i}', **step} for i, step in enumerate(steps)]}


def tutorials():
    path = A / 'ponder/tutorials.json'
    catalog = json.loads(path.read_text())
    write(path, [lesson() if e['id'] == BLOCK else e for e in catalog])


if __name__ == '__main__':
    textures()
    assets()
    data()
    tutorials()
    print('Generated the gas tank container: textures, models for each width, place and end, block state, loot and its lesson')
