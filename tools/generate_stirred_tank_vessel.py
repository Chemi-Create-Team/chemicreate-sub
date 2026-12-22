#!/usr/bin/env python3
"""The stirred tank's shared cells (models/block/stirred_tank/parts), reaction-plant internals, item models, recipes and names.

The walls use the original tank-shaped separator's skin. Run from the repository root.
"""
import json
import math
import random
from copy import deepcopy
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_kombinat'
D = ROOT / 'src/main/resources/data/create_kombinat'
NS = 'create_kombinat'
SIDES = 'north', 'east', 'south', 'west'
S = f'{NS}:block/reactor/silver/'


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8')


SEPARATOR = f'{NS}:block/tank/ammonia_separator'
LINING = f'{NS}:block/stirred_tank/internal/lining'
TEXTURES = {'particle': SEPARATOR, 'floor': LINING, 'bottom': SEPARATOR + '_top',
            'inner': LINING, 'rim': f'{NS}:block/stirred_tank/internal/steel', 'side': SEPARATOR}
STIRRED = f'{NS}:block/tank/stirred_tank'


def cell(outer, bottom=True):
    """The outer walls of one block, with the floor in the bottom layer; walls along X run the full length and walls along Z fit between them."""
    tex = dict(TEXTURES)
    elements = [{'from': [0, 0, 0], 'to': [16, 2, 16], 'faces': {'up': {'texture': '#floor'}, 'down': {'texture': '#bottom', 'cullface': 'down'}}}] if bottom else []
    for face, z0, z1, inward in (('north', 0, 2, 'south'), ('south', 14, 16, 'north')):
        if not outer[face]: continue
        faces = {face: {'texture': '#side', 'cullface': face}, inward: {'texture': '#inner'}, 'up': {'texture': '#rim'}}
        if outer['west']: faces['west'] = {'texture': '#side', 'cullface': 'west'}
        if outer['east']: faces['east'] = {'texture': '#side', 'cullface': 'east'}
        elements.append({'from': [0, 0, z0], 'to': [16, 16, z1], 'faces': faces})
    for face, x0, x1, inward in (('west', 0, 2, 'east'), ('east', 14, 16, 'west')):
        if not outer[face]: continue
        z0, z1 = (2 if outer['north'] else 0), (14 if outer['south'] else 16)
        faces = {face: {'texture': '#side', 'cullface': face}, inward: {'texture': '#inner'}, 'up': {'texture': '#rim'}}
        elements.append({'from': [x0, 0, z0], 'to': [x1, 16, z1], 'faces': faces})
    return {'parent': 'minecraft:block/block', 'textures': tex, 'elements': elements}


def name(outer, bottom=True):
    return 'cell_' + (''.join(face[0] for face in SIDES if outer[face]) or 'inside') + ('' if bottom else '_upper')


def ladder():
    """Two rails and a rung every 4 px standing 1 px off the north face, as on the distillation column."""
    boxes = [([4, 0, -1, 6, 16, 0], 'rail'), ([10, 0, -1, 12, 16, 0], 'rail')] + [([6, y, -1, 10, y + 1, 0], 'rung') for y in (2, 6, 10, 14)]
    return {'parent': 'minecraft:block/block', 'textures': {'rail': S + 'frame', 'rung': S + 'trim', 'particle': S + 'frame'},
            'elements': [{'from': b[:3], 'to': b[3:], 'faces': {face: surface(b, face, t)['faces'][face] for face in ('north', 'south', 'west', 'east', 'up', 'down')}} for b, t in boxes]}


def shaft_bearing():
    pieces = (([3, 4, 3], [5, 6, 13]), ([11, 4, 3], [13, 6, 13]),
              ([5, 4, 3], [11, 6, 5]), ([5, 4, 11], [11, 6, 13]))
    elements = []
    for a, b in pieces:
        dx, dy, dz = (b[i] - a[i] for i in range(3))
        sizes = {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}
        elements.append({'from': a, 'to': b, 'faces': {face: {'texture': '#rim', 'uv': [0, 0, w, h]} for face, (w, h) in sizes.items()}})
    write(A / 'models/block/stirred_tank/parts/shaft_bearing.json', {'parent': 'minecraft:block/block', 'textures': {'rim': S + 'trim', 'particle': S + 'frame'}, 'elements': elements})


def models():
    parts = []
    for bottom in (True, False):
        for mask in range(16):
            outer = {face: bool(mask >> i & 1) for i, face in enumerate(SIDES)}
            write(A / f'models/block/stirred_tank/parts/{name(outer, bottom)}.json', cell(outer, bottom))
            when = {'bottom': str(bottom).lower(), **{face: str(outer[face]).lower() for face in SIDES}}
            parts.append({'when': when, 'apply': {'model': f'{NS}:block/stirred_tank/parts/{name(outer, bottom)}'}})
    # The north-facing model turns to the wall left of the front (opposite to the hinge).
    write(A / 'models/block/stirred_tank/parts/ladder.json', ladder())
    for hinge, turn in (('east', 0), ('south', 90), ('west', 180), ('north', 270)):
        parts.append({'when': {'ladder': 'true', 'facing': hinge}, 'apply': {'model': f'{NS}:block/stirred_tank/parts/ladder', 'y': turn}})
    return parts


STEEL = (45, 53, 55), (67, 76, 78), (90, 100, 102), (115, 125, 125), (141, 151, 149), (173, 184, 177)
BRASS = (68, 51, 32), (102, 76, 39), (145, 110, 54), (186, 148, 76), (214, 182, 111)
PELLET = (60, 40, 32), (87, 54, 38), (117, 76, 49), (144, 102, 67)


def pitched_impeller(y):
    """A four-blade pitched-paddle impeller, after the stirred tank photo: a clamp collar on the shaft, a flat arm out of it on each side
    and a rectangular blade plate bolted to each arm, tilted 45 degrees about the arm so every blade leads the same way as it turns.
    Blades reach 11 px from the axis (22 px across, about half the 40 px bore), are 4 px wide and 1 px thick; the centre is at y."""
    tex = {'steel': f'{NS}:block/stirred_tank/internal/steel', 'shaft': f'{NS}:block/stirred_tank/internal/shaft',
           'brass': f'{NS}:block/stirred_tank/internal/brass', 'particle': f'{NS}:block/stirred_tank/internal/steel'}
    def box(a, b, material, rotation=None):
        size = [b[i] - a[i] for i in range(3)]
        dims = {'north': (size[0], size[1]), 'south': (size[0], size[1]), 'west': (size[2], size[1]), 'east': (size[2], size[1]),
                'up': (size[0], size[2]), 'down': (size[0], size[2])}
        element = {'from': a, 'to': b, 'faces': {face: {'texture': '#' + material, 'uv': [0, 0, min(16, w), min(16, h)]} for face, (w, h) in dims.items()}}
        if rotation: element['rotation'] = rotation
        return element
    lo, hi = y - .5, y + .5
    elements = []
    # The split clamp collar with a bolt head on each arm's side.
    elements += [box([6, y - 2, 6], [10, y + 2, 10], 'steel'), box([5.5, y + 1, 5.5], [10.5, y + 2, 10.5], 'steel')]
    elements += [box([10, lo, 7.5], [12, hi, 8.5], 'steel'), box([4, lo, 7.5], [6, hi, 8.5], 'steel'),
                 box([7.5, lo, 10], [8.5, hi, 12], 'steel'), box([7.5, lo, 4], [8.5, hi, 6], 'steel')]
    # Turning a blade on +x by 90 degrees about y gives the others: +z turns about z by +45, -x about x by -45, -z about z by -45.
    elements += [box([11, lo, 6], [19, hi, 10], 'steel', {'angle': 45, 'axis': 'x', 'origin': [15, y, 8]}),
                 box([-3, lo, 6], [5, hi, 10], 'steel', {'angle': -45, 'axis': 'x', 'origin': [1, y, 8]}),
                 box([6, lo, 11], [10, hi, 19], 'steel', {'angle': 45, 'axis': 'z', 'origin': [8, y, 15]}),
                 box([6, lo, -3], [10, hi, 5], 'steel', {'angle': -45, 'axis': 'z', 'origin': [8, y, 1]})]
    return {'parent': 'minecraft:block/block', 'textures': tex, 'elements': elements}


def internal_model(parts):
    """Merge exposed voxel surfaces, split at texture tiles; no buried faces or stretched UVs."""
    voxels = {}
    for bounds, side, ends in parts:
        x0, y0, z0, x1, y1, z1 = bounds
        for x in range(x0, x1):
            for y in range(y0, y1):
                for z in range(z0, z1): voxels[x, y, z] = side, ends
    directions = {'west': (-1, 0, 0), 'east': (1, 0, 0), 'down': (0, -1, 0),
                  'up': (0, 1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1)}
    planes = {}
    for (x, y, z), (side, ends) in voxels.items():
        for face, (dx, dy, dz) in directions.items():
            if (x + dx, y + dy, z + dz) in voxels: continue
            if dx: plane, u, v = x + (dx > 0), z, y
            elif dy: plane, u, v = y + (dy > 0), x, z
            else: plane, u, v = z + (dz > 0), x, y
            material = ends if dy else side
            planes.setdefault((face, plane, material, u // 16, v // 16), set()).add((u, v))
    elements, textures = [], {}
    for (face, plane, material, _, _), pixels in sorted(planes.items()):
        textures[material] = f'{NS}:block/stirred_tank/internal/{material}'
        while pixels:
            u, v = min(pixels, key=lambda p: (p[1], p[0]))
            width, height = 1, 1
            while (u + width, v) in pixels: width += 1
            while all((uu, v + height) in pixels for uu in range(u, u + width)): height += 1
            pixels.difference_update((uu, vv) for uu in range(u, u + width) for vv in range(v, v + height))
            if face in ('west', 'east'): bounds = [plane, v, u, plane, v + height, u + width]
            elif face in ('down', 'up'): bounds = [u, plane, v, u + width, plane, v + height]
            else: bounds = [u, v, plane, u + width, v + height, plane]
            elements.append(surface(bounds, face, material))
    return {'parent': 'minecraft:block/block', 'textures': {**textures, 'particle': f'{NS}:block/stirred_tank/internal/steel'}, 'elements': elements}


def internals():
    write(A / 'models/block/stirred_tank/parts/internal/reactor_impeller_wide.json', pitched_impeller(14))
    write(A / 'models/block/stirred_tank/parts/internal/reactor_impeller_blades.json', pitched_impeller(8))


def tank_icon(covered):
    """Eight outer and inner panels around a cropped copy of the in-world octagonal cap."""
    name = 'covered_stirred_tank' if covered else 'stirred_tank'
    cap = 'stirred_cap_covered' if covered else 'stirred_cap'
    sheet = Image.open(A / f'textures/block/stirred_tank/{cap}.png').convert('RGBA')
    for y in range(48):
        for x in range(48):
            dx, dz = abs(x - 23.5), abs(y - 23.5)
            radius = max(dx, dz, (dx + dz) / math.sqrt(2))
            if radius > 24 or (not covered and radius < 20):
                sheet.putpixel((16 + x, y), (0, 0, 0, 0))
    sheet.save(A / f'textures/item/{name}_cap.png')
    elements = []
    textures = {'particle': STIRRED, 'side': STIRRED, 'inner': LINING, 'cap': f'{NS}:item/{name}_cap',
                'steel': S + 'trim', 'shaft': 'create:block/axis', 'end': 'create:block/axis_top'}

    def box(start, end, faces, angle=0):
        part = {'from': start, 'to': end, 'faces': {k: {'texture': '#' + t, 'uv': uv} for k, (t, uv) in faces.items()}}
        if angle:
            part['rotation'] = {'angle': angle, 'axis': 'y', 'origin': [8, 8, 8]}
        elements.append(part)

    for angle in (0, 45):
        for radius, texture, reverse in ((8, 'side', False), (6.6667, 'inner', True)):
            half = round(radius * (math.sqrt(2) - 1), 5)
            for i, face in enumerate(SIDES):
                axis = 2 if i % 2 == 0 else 0
                start, end = [8 - half, 2, 8 - half], [8 + half, 13, 8 + half]
                start[axis] = end[axis] = 8 + (radius if i in (1, 2) else -radius)
                box(start, end, {SIDES[(i + 2) % 4] if reverse else face: (texture, [0, 0, 16, 16])}, angle)
    box([0, 13, 0], [16, 13, 16], {'up': ('cap', [4, 0, 16, 12])})
    # The floor is also octagonal. Use the solid lid for its underside.
    textures['floor'] = f'{NS}:item/covered_stirred_tank_cap'
    box([0, 2, 0], [16, 2, 16], {side: ('floor', [4, 0, 16, 12]) for side in ('up', 'down')})

    def bar(start, end):
        box(start, end, {side: ('steel', [0, 0, 12, 3]) for side in (*SIDES, 'up', 'down')})
    if not covered:
        bar([3, 7, 7.5], [13, 8, 8.5])
        bar([7.5, 7, 3], [8.5, 8, 7.5])
        bar([7.5, 7, 8.5], [8.5, 8, 13])
    bar([.5, 13, 7.35], [15.5, 13.85, 8.65])
    bar([7.35, 13, .5], [8.65, 13.85, 7.35])
    bar([7.35, 13, 8.65], [8.65, 13.85, 15.5])
    bar([6.5, 13.85, 6.5], [9.5, 14.3, 9.5])
    box([7.33, 13 if covered else 4, 7.33], [8.67, 15, 8.67],
        {**{side: ('shaft', [6, 0, 10, 16]) for side in SIDES}, 'up': ('end', [6, 6, 10, 10])})
    write(A / f'models/item/{name}.json', {'parent': 'minecraft:block/block', 'textures': textures,
          'display': {'gui': {'rotation': [34, 211, 0], 'scale': [.92, .92, .92]}}, 'elements': elements})


NAMES = {
    f'block.{NS}.stirred_tank': ('Stirred Tank', '撹拌槽'),
    f'stirred_tank_vessel.{NS}.lid.open': ('Hatch open', 'ハッチ：開'),
    f'stirred_tank_vessel.{NS}.lid.closed': ('Hatch closed', 'ハッチ：閉'),
    f'item.{NS}.reactor_separator_core': ('Reaction Trays', '反応棚段'),
    f'reactor.{NS}.status.vessel': ('Use a 1×1 centrifuge vessel or a 3×3 reaction vessel', '遠心分離は1×1、反応槽は3×3で組み立ててください'),
    f'reactor.{NS}.status.contents': ('Empty the vessel first: it cannot hold anything of its own', '槽の中身を空にしてください'),
    f'reactor.{NS}.status.lid': ('Close the vessel hatch', '槽のハッチを閉じてください'),
}


def names():
    for lang, index in (('en_us', 0), ('ja_jp', 1)):
        path = A / 'lang' / f'{lang}.json'
        raw = path.read_bytes().decode('utf-8'); newline = '\r\n' if '\r\n' in raw else '\n'
        strings = json.loads(raw)
        for key, text in NAMES.items(): strings[key] = text[index]
        path.write_bytes((json.dumps(strings, ensure_ascii=False, indent=2).replace('\n', newline) + newline).encode('utf-8'))


# The separator sheet's grey levels, from its darkest groove to its brightest highlight.
GREY = 37, 51, 80, 101, 121, 142, 160, 224


def lining_texture():
    """The vessel's inside: plain brushed stainless with a girth weld along the foot, seamless all round so it wraps the round bore."""
    rng = random.Random(23)
    im = Image.new('RGBA', (16, 16))
    for y in range(15):
        x = 0
        while x < 16:
            run, level = rng.randint(3, 8), rng.choice((4, 4, 4, 5, 3))
            for k in range(min(run, 16 - x)):
                grey = GREY[level] + rng.choice((0, 0, 2, -2))
                im.putpixel((x + k, y), (grey, grey, grey + 2, 255))
            x += run
    for x in range(16):
        im.putpixel((x, 15), (GREY[2], GREY[2], GREY[2] + 2, 255))
        im.putpixel((x, 0), (GREY[6], GREY[6], GREY[6] + 2, 255))
    out = A / 'textures/block/stirred_tank/internal/lining.png'
    out.parent.mkdir(parents=True, exist_ok=True)
    im.save(out)


def stirred_tank(state):
    """The stirred tank: the shared cells and hatch with a side that stretches the separator's middle panel across the whole face.

    The Create RECTANGLE sheet has columns single, left, middle, right and rows top, middle, bottom, single. Across a face the panel's own
    7 px frame and rounded corner sit at both ends and its striped plate repeats every block between them."""
    src = Image.open(A / 'textures/block/tank/ammonia_separator_connected.png').convert('RGBA')
    def source_column(x, width=48):
        # Column in a three-wide face of the original sheet: the panel frame starts 9 px in and ends 9 px before the right edge.
        return 9 + x if x < 7 else 38 - (width - 1 - x) if x >= width - 7 else 16 + (x - 7) % 16
    sheet = Image.new('RGBA', (64, 64))
    for tx in range(4):
        for ty in range(4):
            for y in range(16):
                for x in range(16):
                    if tx == 0: face_x = x if x < 7 else 32 + x if x >= 9 else x
                    else: face_x = (tx - 1) * 16 + x
                    sx = source_column(face_x)
                    tile = 1 if sx < 16 else 2 if sx < 32 else 3
                    sheet.putpixel((tx * 16 + x, ty * 16 + y), src.getpixel((tile * 16 + sx % 16, ty * 16 + y)))
    sheet.save(A / 'textures/block/tank/stirred_tank_connected.png')
    sheet.crop((0, 48, 16, 64)).save(A / 'textures/block/tank/stirred_tank.png')
    # Each shared cell model in stirred_tank/parts only swaps the side texture.
    for part in state['multipart']:
        model = part['apply']['model']
        if '/cell_' not in model: continue
        cell = model.split('/')[-1]
        write(A / f'models/block/stirred_tank/{cell}.json', {'parent': model, 'textures': {'side': STIRRED, 'particle': STIRRED}})
        part['apply']['model'] = f'{NS}:block/stirred_tank/{cell}'
    octagon_corners(state)
    write(A / 'blockstates/stirred_tank.json', state)
    write(D / 'loot_table/blocks/stirred_tank.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1,
        'entries': [{'type': 'minecraft:item', 'name': f'{NS}:stirred_tank'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})

    tag = ROOT / 'src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json'
    raw = tag.read_bytes().decode('utf-8'); newline = '\r\n' if '\r\n' in raw else '\n'
    values = json.loads(raw)
    if f'{NS}:stirred_tank' not in values['values']:
        values['values'].append(f'{NS}:stirred_tank')
        tag.write_bytes((json.dumps(values, ensure_ascii=False, indent=2).replace('\n', newline) + newline).encode('utf-8'))


# The formed 3x3 stirred tank is a regular octagon: shell apothem 24 px, 2 px walls, flat faces on the middle cells (each running 1.94 px
# into the corner cells) and a diagonal across each corner cell. Corner models are drawn for the north-west cell and turned for the others.
OCT_TAN = math.tan(math.pi / 8)
OCT_EDGE = 24 - 24 * OCT_TAN          # where a flat face meets the diagonal, from the corner cell's outer edges
CORNERS = (('north', 'west', 0), ('north', 'east', 90), ('south', 'east', 180), ('south', 'west', 270))


def r4(v): return round(v, 4)


def corner_cell(bottom):
    """The north-west corner of the octagon: the diagonal wall, the two short ends of the flat faces and, in the bottom layer, the floor."""
    edge = r4(OCT_EDGE)
    # The wall's middle line lies 1 px in from the outer diagonal x + z = OCT_EDGE; it runs the diagonal's full length.
    c = r4((OCT_EDGE + math.sqrt(2)) / 2)
    half = r4(24 * OCT_TAN)
    def wall_faces(extra):
        faces = {'north': {'texture': '#side', 'uv': [0, 0, 16, 16]}, 'south': {'texture': '#inner'}, 'up': {'texture': '#rim'}}
        faces.update(extra)
        return faces
    down = {'down': {'texture': '#bottom'}} if bottom else {}
    elements = [{'from': [r4(c - half), 0, r4(c - 1)], 'to': [r4(c + half), 16, r4(c + 1)], 'rotation': {'angle': 45, 'axis': 'y', 'origin': [c, 8, c]},
                 'faces': wall_faces(down)}]
    # The flat faces' last 1.94 px: the panel's frame edge, so each face reads as its own framed plate.
    elements.append({'from': [edge, 0, 0], 'to': [16, 16, 2], 'faces': {'north': {'texture': '#side', 'uv': [0, 0, r4(16 - edge), 16], 'cullface': 'north'},
        'south': {'texture': '#inner'}, 'up': {'texture': '#rim'}, **down}})
    elements.append({'from': [0, 0, edge], 'to': [2, 16, 16], 'faces': {'west': {'texture': '#side', 'uv': [edge, 0, 16, 16], 'cullface': 'west'},
        'east': {'texture': '#inner'}, 'up': {'texture': '#rim'}, **down}})
    if bottom:
        # The floor inside the diagonal as a fine staircase whose steps all stay behind the wall.
        line, step = OCT_EDGE + 1.4, 1.25
        x = 0.0
        while x < 16:
            z = max(0.0, line - x)
            elements.append({'from': [r4(x), 0, r4(z)], 'to': [16, 2, 16], 'faces': {'up': {'texture': '#floor'}, 'down': {'texture': '#bottom', 'cullface': 'down'}}})
            x += step
    return {'parent': 'minecraft:block/block', 'textures': {**TEXTURES, 'side': STIRRED, 'particle': STIRRED}, 'elements': elements}


def diagonal_ladder():
    """The ladder of ladder() on the north-west diagonal, 1 px off its middle."""
    o = r4(OCT_EDGE / 2)
    boxes = [([-4, 0, -1, -2, 16, 0], 'rail'), ([2, 0, -1, 4, 16, 0], 'rail')] + [([-2, y, -1, 2, y + 1, 0], 'rung') for y in (2, 6, 10, 14)]
    elements = []
    for b, t in boxes:
        box = [r4(o + b[0]), b[1], r4(o + b[2]), r4(o + b[3]), b[4], r4(o + b[5])]
        elements.append({'from': box[:3], 'to': box[3:], 'rotation': {'angle': 45, 'axis': 'y', 'origin': [o, 8, o]},
                         'faces': {face: surface([b[0] + 8, b[1], b[2] + 1, b[3] + 8, b[4], b[5] + 1], face, t)['faces'][face] for face in ('north', 'south', 'west', 'east', 'up', 'down')}})
    return {'parent': 'minecraft:block/block', 'textures': {'rail': S + 'frame', 'rung': S + 'trim', 'particle': S + 'frame'}, 'elements': elements}


def octagon_corners(state):
    """In a formed 3x3 tank (drive) the corner cells and the ladder take the octagon's diagonal instead of the square corner."""
    for bottom in (True, False):
        write(A / f'models/block/stirred_tank/corner{"" if bottom else "_upper"}.json', corner_cell(bottom))
    write(A / 'models/block/stirred_tank/ladder_diagonal.json', diagonal_ladder())
    corner_masks = {(a, b) for a, b, _ in CORNERS}
    parts = []
    for part in state['multipart']:
        when = part['when']
        outer = {face for face in SIDES if when.get(face) == 'true'}
        is_corner = '/cell_' in part['apply']['model'] and any(outer == {a, b} for a, b in corner_masks)
        if is_corner or when.get('ladder') == 'true': when['drive'] = 'false'
        parts.append(part)
    for bottom in (True, False):
        for a, b, turn in CORNERS:
            when = {'drive': 'true', 'bottom': str(bottom).lower(), **{face: str(face in (a, b)).lower() for face in SIDES}}
            parts.append({'when': when, 'apply': {'model': f'{NS}:block/stirred_tank/corner{"" if bottom else "_upper"}', 'y': turn}})
    # The ladder stands on the corner cell along the hinge (see StirredTankBlockEntity.ladder): north -> NW, east -> NE, south -> SE, west -> SW.
    for hinge, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        parts.append({'when': {'drive': 'true', 'ladder': 'true', 'facing': hinge}, 'apply': {'model': f'{NS}:block/stirred_tank/ladder_diagonal', 'y': turn}})
    state['multipart'] = parts


def stirred_cap(covered=False):
    """The 3x3 stirred tank's roof: the stainless cap sheet's joined 48 px square redrawn as the octagonal ring between the 40 px bore and the shell.

    Only the 48 px joined cap (sheet x 16..64, y 0..48) changes, measured like the octagons (see octagon_corners): the dark bore, a rolled rim
    round it, plain plate, and a darker edge along the shell; the corners outside the shell are never drawn."""
    rng = random.Random(41)
    sheet = Image.open(ROOT / 'tools/data/stirred_tank_cap_connected.png').convert('RGBA')
    def grey(level, shift=0):
        g = GREY[level] + shift
        return g, g + 4, g + 4, 255
    def octagonal(dx, dy):
        return max(abs(dx), abs(dy), (abs(dx) + abs(dy)) / math.sqrt(2))
    for y in range(48):
        x = 0
        while x < 48:
            run, level = rng.randint(3, 8), rng.choice((4, 4, 4, 5, 3))
            for k in range(min(run, 48 - x)):
                px = x + k
                r = octagonal(px + .5 - 24, y + .5 - 24)
                bolt = any(math.hypot(px + .5 - 24 - 18.5 * math.cos(k8 * math.pi / 4 + math.pi / 8), y + .5 - 24 - 18.5 * math.sin(k8 * math.pi / 4 + math.pi / 8)) < 1 for k8 in range(8))
                colour = ((grey(6, -30) if bolt else grey(1) if r >= 17 else grey(2) if r >= 16 else grey(level, rng.choice((0, 0, 2, -2))))
                          if covered and r < 20 else grey(0) if r < 20 else grey(7, -48) if r < 20.8 else grey(2) if r < 21.6
                          else grey(1) if r >= 23.2 else grey(level, rng.choice((0, 0, 2, -2))))
                sheet.putpixel((16 + px, y), colour)
            x += run
    # The covered tank's lid plate: a flange bolted round the bore and plain plate inside it.
    sheet.save(A / f"textures/block/stirred_tank/{'stirred_cap_covered' if covered else 'stirred_cap'}.png")


if __name__ == '__main__':
    state = models()
    shaft_bearing()
    shell_connected()
    top_textures()
    window_texture()
    internal_textures()
    internals()
    lining_texture()
    stirred_tank(state)
    stirred_cap()
    stirred_cap(True)
    tank_icon(True)
    tank_icon(False)
    names()
