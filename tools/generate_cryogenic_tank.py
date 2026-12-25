#!/usr/bin/env python3
"""The cryogenic tank: a white-painted, vacuum-jacketed tank of regular octagonal section with a dished head at each end. Any square section from
1 x 1 to 5 x 5 forms a tank, at any length, lying along X or Z or standing upright. Writes its models for every width, place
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
A = ROOT / 'src/main/resources/assets/create_kombinat'
D = ROOT / 'src/main/resources/data'
NS = 'create_kombinat:'
BLOCK = 'cryogenic_tank'
TEXTURES = 'cryogenic_tank'  # the folder the models take their shell and head from; blocks built on this tank share it
WIDTHS = range(1, 6)
ENDS = {'single': (True, True), 'first': (True, False), 'middle': (False, False), 'last': (False, True)}
# The textures (textures/block/cryogenic_tank/) are drawn by hand and not written here.
TAN = math.tan(math.pi / 8)


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def uv(lo, hi):
    """A face's area of the sheet: its place within the block, so the pattern runs on across neighbouring blocks."""
    return [round(min(16, max(0, c)), 3) for c in (lo[0], 16 - hi[1], hi[0], 16 - lo[1])] if hi[0] - lo[0] <= 16 else [0, 0, 16, 16]


def box(lo, hi, faces, rotation=None):
    assert all(-16 <= c <= 32 for c in (*lo, *hi)), (lo, hi)
    out = {}
    for side, texture in faces.items():
        a, b = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}[side]
        out[side] = {'texture': '#' + texture, 'uv': uv((lo[a], lo[b]), (hi[a], hi[b]))}
        if side in ('east', 'west') and texture == 'shell':
            # Turned a quarter so the sheet's vertical runs along the tank, as on the up, down and slanted faces.
            out[side] = {'texture': '#shell', 'uv': uv((lo[1], lo[2]), (hi[1], hi[2])), 'rotation': 90}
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
        for e in end: faces[e] = 'head'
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
            for e in end: faces[e] = 'head'
            # On an end, the slanted plate's face sits a hair behind the flat bars' face, so where they overlap the bars show, not a flicker.
            n0, n1 = (z0 + .01 if 'north' in end else z0), (z1 - .01 if 'south' in end else z1)
            shapes.append(box((lx - piece / 2, ly - thick / 2, n0), (lx + piece / 2, ly + thick / 2, n1), faces,
                              {'angle': -45 if sx == sy else 45, 'axis': 'z', 'origin': [round(lx, 3), round(ly, 3), round((z0 + z1) / 2, 3)]}))
    return shapes


# The head's profile: fractions of its depth and the octagon's scale there. One straight slant from the shell to the flat crown.
HEAD_PROFILE = [(0, 1), (.5, .93), (1, .8)]
GAS_HEAD = [(0, 1), (.3, .97), (.6, .9), (.85, .8), (1, .68)]  # the cryogenic tank's deeper, rounder head
FLAT = False  # True: no dished heads, the shell ends in flat octagonal faces


def lift_of(width, first, last, upright):
    """How far an upright tank's bottom head stands off the ground on its legs."""
    return 0 if not (upright and first) else 4 if last else {1: 4, 2: 6}.get(width, 6)


def depth_of(width, first, last, upright=False):
    if upright and first and last: return 2  # a single upright block keeps room for its legs
    return 0 if FLAT else min(2 * width, 6 if first and last else 13)


def head_faces(width, base, depth, outward):
    """The dished head as flat faces, in section pixels: rings of octagon on the profile joined by slanted quads, closed by the crown.
    Each face is (points, outward normal)."""
    centre, radius = 8 * width, (8 * width - (INSET if gas() else 0)) / math.cos(math.pi / 8)
    rings = []
    for t, scale in (GAS_HEAD if gas() else HEAD_PROFILE):
        z = base + outward * depth * t
        rings.append([(centre + radius * scale * math.cos(math.pi / 8 + k * math.pi / 4),
                       centre + radius * scale * math.sin(math.pi / 8 + k * math.pi / 4), z) for k in range(8)])
    faces = []
    for low, high in zip(rings, rings[1:]):
        for k in range(8):
            quad = [low[k], low[(k + 1) % 8], high[(k + 1) % 8], high[k]]
            n = normal(quad)
            mid = [sum(c) / 4 for c in zip(*quad)]
            away = (mid[0] - centre, mid[1] - centre, (mid[2] - base) * outward)
            if n[0] * away[0] + n[1] * away[1] + n[2] * outward * abs(away[2]) < 0: n = tuple(-c for c in n)
            faces.append((quad, n, 'rim' if gas() and low is rings[0] else 'head'))
    faces.append((rings[-1], (0, 0, outward), 'crown' if gas() else 'head'))
    return faces


def normal(points):
    """A polygon's unit normal by Newell's method, which holds when a clipped polygon has points in a line."""
    n = [0.0, 0.0, 0.0]
    for i, (x0, y0, z0) in enumerate(points):
        x1, y1, z1 = points[(i + 1) % len(points)]
        n[0] += (y0 - y1) * (z0 + z1); n[1] += (z0 - z1) * (x0 + x1); n[2] += (x0 - x1) * (y0 + y1)
    length = math.sqrt(sum(c * c for c in n)) or 1
    return tuple(c / length for c in n)


def clip(points, axis, bound, keep_above):
    """Sutherland-Hodgman: the part of a polygon on one side of a plane across one section axis."""
    inside = lambda p: p[axis] >= bound if keep_above else p[axis] <= bound
    out = []
    for i, cur in enumerate(points):
        prev = points[i - 1]
        if inside(cur):
            if not inside(prev): out.append(cross(prev, cur, axis, bound))
            out.append(cur)
        elif inside(prev): out.append(cross(prev, cur, axis, bound))
    return out


def cross(p, q, axis, bound):
    f = (bound - p[axis]) / (q[axis] - p[axis])
    return tuple(a + (b - a) * f for a, b in zip(p, q))


def head_obj(width, a, b, first, last, upright=False):
    """The block's share of its dished heads as an OBJ in block units: every face clipped to the block's column, wound to face outward."""
    depth = depth_of(width, first, last, upright)
    faces = []
    if first: faces += head_faces(width, depth + lift_of(width, first, last, upright), depth, -1)
    if last: faces += head_faces(width, 16 - depth, depth, 1)
    ox, oy = 16 * a, 16 * b
    lines = ['mtllib head.mtl']
    count = normals = 0
    material = None
    for points, facing, mat in faces:
        for axis, bound, above in ((0, ox, True), (0, ox + 16, False), (1, oy, True), (1, oy + 16, False)):
            points = clip(points, axis, bound, above)
            if len(points) < 3: break
        if len(points) < 3: continue
        local = [((x - ox) / 16, (y - oy) / 16, z / 16) for x, y, z in points]
        if sum(c * f for c, f in zip(normal(local), facing)) < 0: local.reverse()
        if abs(sum(c * f for c, f in zip(normal(local), facing))) < .5: continue  # no area left after the cut
        if mat != material:
            lines.append(f'usemtl {mat}')
            material = mat
        lines.append('vn %.5f %.5f %.5f' % facing)
        normals += 1
        base = count
        for x, y, z in local:
            lines.append('v %.5f %.5f %.5f' % (x, y, z))
            lines.append('vt %.5f %.5f' % (x, y))
        count += len(local)
        for i in range(1, len(local) - 1):
            lines.append('f ' + ' '.join(f'{base + j + 1}/{base + j + 1}/{normals}' for j in (0, i, i + 1)))
    return '\n'.join(lines) + '\n'


def gas():
    return BLOCK == 'cryogenic_tank' and not FLAT


INSET = 2  # the tank's shell sits this far inside its blocks, which leaves room for flanges, seams and the saddles' base plates
SIX = ('north', 'south', 'east', 'west', 'up', 'down')


def cell_model(width, a, b, first, last, upright=False):
    """The block's share of the shell as model elements; the heads are an OBJ beside it."""
    depth = depth_of(width, first, last, upright)
    z0, z1 = (depth + lift_of(width, first, last, upright) if first else 0), (16 - depth if last else 16)
    ends = (('north',) if first else ()) + (('south',) if last else ()) if FLAT else ()
    if not gas(): return octagon(width, a, b, 8 * width, z0, z1, 'shell', ends)
    return vessel(width, a, b, z0, z1, first, last, upright)


def piece(width, a, b, lo, hi, texture, faces=SIX, uvs=None):
    """A box given in section pixels, cut to block (a, b); a block on the outside of the section may reach one block beyond it.
    Faces on a cut side are dropped, the neighbour draws on. uvs maps a face to its patch of the texture."""
    ox, oy = 16 * a, 16 * b
    bx = (ox - (16 if a == 0 else 0), ox + 16 + (16 if a == width - 1 else 0))
    by = (oy - (16 if b == 0 else 0), oy + 16 + (16 if b == width - 1 else 0))
    l = [max(lo[0], bx[0]), max(lo[1], by[0]), lo[2]]
    h = [min(hi[0], bx[1]), min(hi[1], by[1]), hi[2]]
    if l[0] >= h[0] or l[1] >= h[1]: return []
    keep = set(faces)
    if l[0] > lo[0]: keep.discard('west')
    if h[0] < hi[0]: keep.discard('east')
    if l[1] > lo[1]: keep.discard('down')
    if h[1] < hi[1]: keep.discard('up')
    size = [h[k] - l[k] for k in range(3)]
    out = {}
    for f in SIX:
        if f not in keep: continue
        du, dv = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}[f]
        out[f] = {'texture': '#' + texture, 'uv': (uvs or {}).get(f, [0, 0, round(min(16, size[du]), 3), round(min(16, size[dv]), 3)])}
    return [{'from': [round(l[0] - ox, 3), round(l[1] - oy, 3), round(l[2], 3)],
             'to': [round(h[0] - ox, 3), round(h[1] - oy, 3), round(h[2], 3)], 'faces': out}]


def vessel(width, a, b, z0, z1, first, last, upright):
    """The cryogenic tank: a regular octagonal shell of big plates, a bead along every edge where two plates meet,
    a flange where each head joins and, lying down, two steel saddles and a drain."""
    c, A = 8 * width, 8 * width - INSET
    h = A * TAN
    P = lambda lo, hi, t, **k: piece(width, a, b, lo, hi, t, **k)
    out = octagon(width, a, b, A, z0, z1, 'shell', ())
    F = 3  # the brass flange where a head joins: long and proud enough to outline the tank's ends, as on Create's tanks
    zs, ze = z0 + (F if first else 0), z1 - (F if last else 0)  # the shell between the flanges
    for on, f0 in ((first, z0), (last, z1 - F)):
        if not on: continue
        out += octagon(width, a, b, A + 1.5, f0, f0 + F, 'brass', ('north', 'south'))
    if ze > zs:
        for vx, vy in ((A, h), (h, A)):
            for sx in (1, -1):
                for sy in (1, -1):  # the bead on the edge
                    x, y = c + sx * vx, c + sy * vy
                    out += P((x - .75, y - .75, zs), (x + .75, y + .75, ze), 'band', uvs={f: [0, 0, 1.5, 16] for f in SIX})
    if upright:
        if first:  # standing, the bottom head rests on four legs set under its rim on the diagonals, reaching up to the flange
            s = .5 + .75 * width
            d = (A + 1.5) / 2 ** .5 - s
            for sx in (1, -1):
                for sy in (1, -1):
                    x, y = c + sx * d, c + sy * d
                    out += P((x - s, y - s, 0), (x + s, y + s, z0), 'casing')
                    out += P((x - s - .5, y - s - .5, 0), (x + s + .5, y + s + .5, 1), 'casing')
        return out
    # Saddles: one near each end, set back from the head towards the middle; a single block has one in its middle.
    if first and last: saddles = [((zs + ze) / 2 - 2.5, (zs + ze) / 2 + 2.5)]
    else:  # on a wide tank the head leaves little shell in the end block, so the saddle may reach in under the flange
        saddles = ([(max(z0 + .5, ze - 6), ze - 1)] if first else []) + ([(zs + 1, min(z1 - .5, zs + 6))] if last else [])
    X1, X0 = c - h, c - A  # where the bottom plate ends and where the side plate begins, on the left
    for s0, s1 in saddles:
        if s1 - s0 < 2: continue
        # A blocky andesite cradle: a slab under the tank, two big steps up under each lower slanted plate and a post at each side.
        out += P((0, 0, s0 - 1), (16 * width, INSET, s1 + 1), 'casing')
        mid = (X0 + X1) / 2
        for xa, xb in ((mid, X1), (X0, mid)):
            top = INSET + (X1 - xb)
            out += P((xa, INSET, s0), (xb, top, s1), 'casing')
            out += P((2 * c - xb, INSET, s0), (2 * c - xa, top, s1), 'casing')
        out += P((X0 - 2, INSET, s0 - .5), (X0, c - h, s1 + .5), 'casing')
        out += P((2 * c - X0, INSET, s0 - .5), (2 * c - X0 + 2, c - h, s1 + .5), 'casing')
    if first and not last and saddles and saddles[0][0] - zs >= 4:  # the drain, under the shell between the flange and the saddle
        d = zs + 2
        out += P((c - 1.5, INSET - .5, d - 1.5), (c + 1.5, INSET, d + 1.5), 'band')
        out += P((c - 1, 0, d - 1), (c + 1, INSET - .5, d + 1), 'band')
        out += P((c - 1.5, .5, d - 1.5), (c + 1.5, 1.5, d + 1.5), 'brass')
    return out


# Equalize the crown and slope texture means before Minecraft applies face lighting.
CROWN_GAIN = 220.5 / 245.65


def write_head_materials(heads, rounded):
    materials = 'newmtl head\nmap_Kd #head\n'
    if rounded:
        materials += 'newmtl rim\nmap_Kd #rim\nnewmtl crown\n'
        materials += 'Kd ' + ' '.join([f'{CROWN_GAIN:.4f}'] * 3) + '\nmap_Kd #crown\n'
    (heads / 'head.mtl').write_text(materials)


def assets():
    texture = NS + f'block/{TEXTURES}/'
    textures_of = {'shell': texture + 'shell', 'head': texture + 'head', 'particle': texture + 'shell'}
    if BLOCK == 'cryogenic_tank':  # the cryogenic tank wears white paint and silver steel; the high-pressure separator keeps shell/head
        textures_of = {'shell': texture + 'tank_shell', 'head': texture + 'tank_head', 'rim': texture + 'tank_head_rim',
                       'crown': texture + 'tank_head_crown', 'band': texture + 'tank_band', 'brass': texture + 'tank_flange',
                       'casing': texture + 'tank_saddle',
                       'particle': texture + 'tank_shell'}
    folder = A / f'models/block/{BLOCK}'
    for old in folder.glob('*.json'): old.unlink()
    heads = A / f'models/block/{BLOCK}/heads'
    for old in heads.glob('*.obj'): old.unlink()
    heads.mkdir(parents=True, exist_ok=True)
    write_head_materials(heads, gas())
    def model(name, shapes, head=None):
        # Shapes reach into the neighbouring blocks, where ambient occlusion would darken them by blocks they do not touch.
        shell = {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': textures_of, 'elements': shapes}
        if head is None: write(folder / f'{name}.json', shell)
        else:
            # The dished heads are smooth faces, which elements cannot slant two ways, so an OBJ draws them beside the shell's elements.
            (heads / f'{name}.obj').write_text(head)
            write(folder / f'{name}.json', {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'loader': 'neoforge:composite',
                'textures': textures_of, 'children': {'shell': shell, 'head': {'parent': 'minecraft:block/block', 'ambientocclusion': False,
                'loader': 'neoforge:obj', 'model': NS + f'models/block/{BLOCK}/heads/{name}.obj', 'flip_v': True,
                'automatic_culling': False, 'textures': textures_of}}})
        return NS + f'block/{BLOCK}/{name}'
    models = {}
    for width in WIDTHS:
        for cell in range(width * width):
            for ends, (first, last) in ENDS.items():
                a, b = cell % width, cell // width
                head = head_obj(width, a, b, first, last) if (first or last) and not FLAT else None
                lying = cell_model(width, a, b, first, last)
                models[width, cell, ends] = model(f'size_{width}_{cell}_{ends}', lying, head)
                standing = cell_model(width, a, b, first, last, True)
                # Standing, the tank has no saddles or fittings on its side; only blocks that carry them need a model of their own.
                models[width, cell, ends, 'y'] = models[width, cell, ends] if standing == lying else \
                    model(f'size_{width}_{cell}_{ends}_upright', standing, head)
    loose = models[1, 0, 'single']
    variants = {}
    for axis, turn in (('z', {}), ('x', {'y': 270}), ('y', {'x': 90})):
        for size in range(6):
            for cell in range(25):
                for bottom in (False, True):
                    for top in (False, True):
                        ends = 'single' if bottom and top else 'first' if bottom else 'last' if top else 'middle'
                        path = models[(max(1, size), cell if cell < size * size else 0, ends if size else 'single') + (('y',) if axis == 'y' else ())]
                        key = f'axis={axis},bottom={str(bottom).lower()},cell={cell},size={size},top={str(top).lower()}'
                        variants[key] = {'model': path, **turn}
    write(A / f'blockstates/{BLOCK}.json', {'variants': variants})
    write(A / f'models/item/{BLOCK}.json', {'parent': loose})


SIZED = {1: 'cryogenic_tank', 2: 'cryogenic_tank_2x2', 3: 'cryogenic_tank_3x3'}  # the cryogenic tanks' fixed sections and their blocks


def section_heads(span, first, last, upright=False):
    """A whole span x span section's dished heads as one OBJ centred on the middle block: each cell's share keeps its own 0..1 texture
    coordinates (beyond them the atlas would show other sprites) and is moved to its place around the block."""
    depth = depth_of(span, first, last, upright)
    faces = []
    if first: faces += head_faces(span, depth + lift_of(span, first, last, upright), depth, -1)
    if last: faces += head_faces(span, 16 - depth, depth, 1)
    off = 8 * (span - 1)
    lines = ['mtllib head.mtl']
    count = normals = 0
    material = None
    for a in range(span):
        for b in range(span):
            ox, oy = 16 * a, 16 * b
            for points, facing, mat in faces:
                for axis, bound, above in ((0, ox, True), (0, ox + 16, False), (1, oy, True), (1, oy + 16, False)):
                    points = clip(points, axis, bound, above)
                    if len(points) < 3: break
                if len(points) < 3: continue
                local = [((x - ox) / 16, (y - oy) / 16, z / 16) for x, y, z in points]
                if sum(c * f for c, f in zip(normal(local), facing)) < 0: local.reverse()
                if abs(sum(c * f for c, f in zip(normal(local), facing))) < .5: continue
                if mat != material:
                    lines.append(f'usemtl {mat}')
                    material = mat
                lines.append('vn %.5f %.5f %.5f' % facing)
                normals += 1
                base = count
                for x, y, z in local:
                    lines.append('v %.5f %.5f %.5f' % (x + (ox - off) / 16, y + (oy - off) / 16, z))
                    lines.append('vt %.5f %.5f' % (x, y))
                count += len(local)
                for i in range(1, len(local) - 1):
                    lines.append('f ' + ' '.join(f'{base + j + 1}/{base + j + 1}/{normals}' for j in (0, i, i + 1)))
    return '\n'.join(lines) + '\n'


def section_elements(span, first, last, upright):
    """Every cell's share of the shell, moved so the section is centred on the middle block (models reach at most one block out)."""
    off = 8 * (span - 1)
    out = []
    for a in range(span):
        for b in range(span):
            dx, dy = 16 * a - off, 16 * b - off
            for e in cell_model(span, a, b, first, last, upright):
                e = json.loads(json.dumps(e))
                for key in ('from', 'to'):
                    e[key] = [round(e[key][0] + dx, 3), round(e[key][1] + dy, 3), e[key][2]]
                if 'rotation' in e:
                    o = e['rotation']['origin']
                    e['rotation']['origin'] = [round(o[0] + dx, 3), round(o[1] + dy, 3), o[2]]
                assert all(-16 <= c <= 32 for c in e['from'] + e['to']), e
                out.append(e)
    if span == 2 and not upright:
        # A 2 x 2 section ends halfway down the block below, so its saddles carry on down to the ground under the cells round it.
        for e in list(out):
            if e['from'][1] == -8 and all(f['texture'] == '#casing' for f in e['faces'].values()):
                size = [e['to'][k] - e['from'][k] for k in range(3)]
                out.append({'from': [e['from'][0], -16, e['from'][2]], 'to': [e['to'][0], -8, e['to'][2]], 'faces': {f: {'texture': '#casing',
                    'uv': [0, 0, round(min(16, size[0 if f in ('north', 'south', 'up', 'down') else 2]), 3),
                           round(min(16, 8 if f not in ('up', 'down') else size[2]), 3)]} for f in SIX}})
    return out


PIPE_SIDES = {'east': {'rotation': 90}, 'west': {'rotation': 90, 'flip': True}, 'up': {'rotation': 180, 'flip': True}, 'down': {'rotation': 180}}


def pipe_stub():
    """The short pipe a 2 x 2 tank's shell cell shows when a pipe meets its outer face: from that face (north) in to the shell, 10 px."""
    shapes = []
    for z0, z1 in ((0, 4), (4, 8), (8, 10)):
        faces = {}
        for f, how in PIPE_SIDES.items():
            v = (z1 - z0) / 2
            faces[f] = {'texture': '#pipe', 'uv': [0, v, 4, 0] if how.get('flip') else [0, 0, 4, v], 'rotation': how['rotation']}
        shapes.append({'from': [4, 4, z0], 'to': [12, 12, z1], 'faces': faces})
    shapes.append({'from': [3, 3, 8.5], 'to': [13, 13, 10], 'faces': {f: {'texture': '#brass'} for f in SIX if f != 'south'}})
    return shapes


def sized_assets():
    """Models and block states of the three fixed-section cryogenic tanks and of the shell cells round the wider two."""
    texture = NS + f'block/{TEXTURES}/'
    textures_of = {'shell': texture + 'tank_shell', 'head': texture + 'tank_head', 'rim': texture + 'tank_head_rim',
                   'crown': texture + 'tank_head_crown', 'band': texture + 'tank_band', 'brass': texture + 'tank_flange',
                   'casing': texture + 'tank_saddle', 'particle': texture + 'tank_shell'}
    folder = A / 'models/block/cryogenic_tank'
    heads = folder / 'heads'
    for old in list(folder.glob('*.json')) + list(heads.glob('*.obj')): old.unlink()
    heads.mkdir(parents=True, exist_ok=True)
    write_head_materials(heads, True)
    def model(name, shapes, head):
        shell = {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'textures': textures_of, 'elements': shapes}
        if head is None: write(folder / f'{name}.json', shell)
        else:
            (heads / f'{name}.obj').write_text(head)
            write(folder / f'{name}.json', {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'loader': 'neoforge:composite',
                'textures': textures_of, 'children': {'shell': shell, 'head': {'parent': 'minecraft:block/block', 'ambientocclusion': False,
                'loader': 'neoforge:obj', 'model': NS + f'models/block/cryogenic_tank/heads/{name}.obj', 'flip_v': True,
                'automatic_culling': False, 'textures': textures_of}}})
        return NS + f'block/cryogenic_tank/{name}'
    for span, block in SIZED.items():
        models = {}
        for ends, (first, last) in ENDS.items():
            for upright in (False, True):
                head = section_heads(span, first, last, upright) if first or last else None
                models[ends, upright] = model(f'{span}x{span}_{ends}' + ('_upright' if upright else ''), section_elements(span, first, last, upright), head)
        variants = {}
        for axis, turn in (('z', {}), ('x', {'y': 270}), ('y', {'x': 90})):
            for bottom in (False, True):
                for top in (False, True):
                    ends = 'single' if bottom and top else 'first' if bottom else 'last' if top else 'middle'
                    variants[f'axis={axis},bottom={str(bottom).lower()},top={str(top).lower()}'] = {'model': models[ends, axis == 'y'], **turn}
        if span == 1:
            # Each unit renders only its own part, including at chunk boundaries.
            parts = [{'when': dict(size='0|1', **dict(pair.split('=') for pair in key.split(','))), 'apply': value}
                     for key, value in variants.items()]
            for width in (2, 3):
                for cell in range(width ** 2):
                    a, b = cell % width, cell // width
                    for ends, (first, last) in ENDS.items():
                        for upright in (False, True):
                            head = head_obj(width, a, b, first, last, upright) if first or last else None
                            name = f'cell_{width}_{cell}_{ends}' + ('_upright' if upright else '')
                            path = model(name, cell_model(width, a, b, first, last, upright), head)
                            for axis, turn in ([('y', {'x': 90})] if upright else [('z', {}), ('x', {'y': 270})]):
                                parts.append({'when': dict(axis=axis, size=str(width), cell=str(cell),
                                    bottom=str(first).lower(), top=str(last).lower()), 'apply': {'model': path, **turn}})
            write(A / f'blockstates/{block}.json', {'multipart': parts})
        else:
            write(A / f'blockstates/{block}.json', {'variants': variants})
        scale = (.70, .86, 1.0)[span - 1]
        write(A / f'models/item/{block}.json', {'parent': models['single', True], 'display': {
            'gui': {'rotation': [-60, 0, 45], 'scale': [round(.575 * scale / span, 4)] * 2 + [round(.65 * scale, 4)]},
            'ground': {'translation': [0, 3, 0], 'scale': [round(.25 / span, 4)] * 3},
            'fixed': {'scale': [round(.5 / span, 4)] * 3},
            'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [round(.375 / span, 4)] * 3},
            'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [round(.4 / span, 4)] * 3},
            'firstperson_lefthand': {'rotation': [0, 225, 0], 'scale': [round(.4 / span, 4)] * 3}}})
    write(folder / 'shell_cell.json', {'textures': {'particle': textures_of['shell']}, 'elements': []})
    write(folder / 'pipe_stub.json', {'textures': {'pipe': 'create_kombinat:block/transport/stainless_steel_pipes', 'brass': textures_of['brass'], 'particle': textures_of['shell']},
                                      'elements': pipe_stub()})
    across = {'x': ('up', 'south'), 'y': ('east', 'south'), 'z': ('east', 'up')}
    opposite = {'up': 'down', 'south': 'north', 'east': 'west'}
    turn = {'north': {}, 'south': {'y': 180}, 'east': {'y': 90}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
    variants = {}
    for axis in 'xyz':
        for u in range(3):
            for v in range(3):
                du, dv = u - 1, v - 1
                out = None if (du == 0) == (dv == 0) else (across[axis][0] if du > 0 else opposite[across[axis][0]]) if du else \
                    (across[axis][1] if dv > 0 else opposite[across[axis][1]])
                for size in (2, 3):
                    for pipe in (False, True):
                        key = f'axis={axis},pipe={str(pipe).lower()},size={size},u={u},v={v}'
                        variants[key] = {'model': NS + 'block/cryogenic_tank/pipe_stub', **turn[out]} if pipe and out and size == 2 else \
                            {'model': NS + 'block/cryogenic_tank/shell_cell'}
    write(A / 'blockstates/cryogenic_tank_shell.json', {'variants': variants})


def sized_data():
    for block in SIZED.values():
        write(D / f'create_kombinat/loot_table/blocks/{block}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1,
            'entries': [{'type': 'minecraft:item', 'name': NS + block}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    tag = D / 'minecraft/tags/block/mineable/pickaxe.json'
    current = json.loads(tag.read_text())
    current['values'] = list(dict.fromkeys(current['values'] + [NS + b for b in SIZED.values()] + [NS + 'cryogenic_tank_shell']))
    write(tag, current)


def data():
    write(D / f'create_kombinat/loot_table/blocks/{BLOCK}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1,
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


def sized_tank(scene, span, core, length, axis, piped=()):
    """A fixed-section cryogenic tank running length blocks along +axis from core, with its shell cells; piped lists the shell cells
    (as u, v) whose outer face meets a pipe."""
    run = 'xyz'.index(axis)
    across = {'x': (1, 2), 'y': (0, 2), 'z': (0, 1)}[axis]
    block = SIZED[span]
    for i in range(length):
        at = list(core)
        at[run] += i
        nbt = [string('id', NS + block), named(11, 'LastKnownPos', b''.join(integer(c) for c in (3, *at)))]
        nbt += [named(3, 'Size', integer(1)), named(3, 'Height', integer(length))] if i == 0 else \
            [named(11, 'Controller', b''.join(integer(c) for c in (3, *core)))]
        scene.block(*at, NS + block, nbt=nbt, axis=axis, size='1', cell='0', bottom=str(i == 0).lower(), top=str(i == length - 1).lower(), shape='plain')
        if span < 2: continue
        for u in range(3):
            for v in range(3):
                if u == 1 and v == 1: continue
                cell = list(at)
                cell[across[0]] += u - 1
                cell[across[1]] += v - 1
                scene.block(*cell, NS + 'cryogenic_tank_shell', nbt=[string('id', NS + 'cryogenic_tank_shell')], axis=axis, u=str(u), v=str(v),
                            size=str(span), pipe=str((i, u, v) in piped).lower())


def sized_lesson():
    scene = Structure(11, 5)
    sized_tank(scene, 1, (1, 1, 1), 3, 'x')
    sized_tank(scene, 2, (1, 2, 4), 4, 'x', piped={(1, 1, 2)})
    sized_tank(scene, 3, (8, 1, 8), 3, 'y')
    for z in (6, 7):  # a pipe meeting the 2 x 2 tank's side, where the tank runs a short pipe out to it
        scene.block(2, 2, z, 'create_kombinat:stainless_steel_pipe', north='true', south='true', east='false', west='false', up='false', down='false', waterlogged='false')
    scene.save(BLOCK)
    (A / f'ponder/plant/{BLOCK}.nbt').write_bytes((OUT / f'{BLOCK}.nbt').read_bytes())
    (OUT / f'{BLOCK}.nbt').unlink()
    steps = [{'target': [2, 1, 1], 'reveal': [1, 1, 1, 3, 1, 1], 'item': NS + 'cryogenic_tank'},
             {'target': [2, 3, 4], 'reveal': [1, 1, 3, 4, 3, 5], 'item': NS + 'cryogenic_tank_2x2'},
             {'target': [8, 4, 8], 'reveal': [7, 1, 7, 9, 3, 9], 'item': NS + 'cryogenic_tank_3x3'},
             {'target': [2, 2, 6], 'reveal': [2, 2, 6, 2, 2, 7]}]
    return {'id': BLOCK, 'size': 11, 'height': 5, 'scale': .55, 'components': list(SIZED.values()),
            'steps': [{'key': f'step_{i}', **step} for i, step in enumerate(steps)]}


def tutorials():
    path = A / 'ponder/tutorials.json'
    catalog = json.loads(path.read_text())
    write(path, [(sized_lesson() if BLOCK == 'cryogenic_tank' else lesson()) if e['id'] == BLOCK else e for e in catalog])


if __name__ == '__main__':
    sized_assets()
    sized_data()
    tutorials()
    print('Generated the cryogenic tanks (1 x 1, 2 x 2, 3 x 3) and their shell cells: models, block states, loot and their lesson')
