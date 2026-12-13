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
A = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
D = ROOT / 'src/main/resources/data'
NS = 'create_refinery_n_reactors:'
BLOCK = 'cryogenic_tank'
TEXTURES = 'cryogenic_tank'  # the folder the models take their shell and head from; blocks built on this tank share it
WIDTHS = range(1, 6)
ENDS = {'single': (True, True), 'first': (True, False), 'middle': (False, False), 'last': (False, True)}
# The textures (textures/block/cryogenic_tank/, and gas_tank_container/ for the separator) are drawn by hand and not written here.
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


def depth_of(width, first, last):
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


def head_obj(width, a, b, first, last):
    """The block's share of its dished heads as an OBJ in block units: every face clipped to the block's column, wound to face outward."""
    depth = depth_of(width, first, last)
    faces = []
    if first: faces += head_faces(width, depth, depth, -1)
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
    depth = depth_of(width, first, last)
    z0, z1 = (depth if first else 0), (16 - depth if last else 16)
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
    """The cryogenic tank: a regular octagonal shell of big plates, a bead along every edge where two plates meet with rivets beside it,
    a bolted flange where each head joins and, lying down, two steel saddles, a gas nozzle, a safety valve, a gauge and a drain."""
    c, A = 8 * width, 8 * width - INSET
    h = A * TAN
    P = lambda lo, hi, t, **k: piece(width, a, b, lo, hi, t, **k)
    out = octagon(width, a, b, A, z0, z1, 'shell', ())
    F = 3  # the brass flange where a head joins: long and proud enough to outline the tank's ends, as on Create's tanks
    zs, ze = z0 + (F if first else 0), z1 - (F if last else 0)  # the shell between the flanges
    for on, f0 in ((first, z0), (last, z1 - F)):
        if not on: continue
        out += octagon(width, a, b, A + 1.5, f0, f0 + F, 'brass', ('north', 'south'))
        for t in (-.6, 0, .6):  # bolts on the flange's four flat sides
            m = c + t * h
            for lo, hi in (((c + A + 1.5, m - .5), (c + A + 2, m + .5)), ((c - A - 2, m - .5), (c - A - 1.5, m + .5)),
                           ((m - .5, c + A + 1.5), (m + .5, c + A + 2)), ((m - .5, c - A - 2), (m + .5, c - A - 1.5))):
                out += P((lo[0], lo[1], f0 + 1), (hi[0], hi[1], f0 + 2), 'frame')
    if ze > zs:
        for vx, vy in ((A, h), (h, A)):
            for sx in (1, -1):
                for sy in (1, -1):  # the bead on the edge, then rivets on the flat plate beside it
                    x, y = c + sx * vx, c + sy * vy
                    out += P((x - .75, y - .75, zs), (x + .75, y + .75, ze), 'band', uvs={f: [0, 0, 1.5, 16] for f in SIX})
                    for zr in (8,):
                        if zs + .5 <= zr - .5 and zr + .5 <= ze - .5:
                            if vx == A: out += P((x + sx * (0 if sx > 0 else .5) - (.5 if sx < 0 else 0), y - sy * 2.5 - .5, zr - .5),
                                                (x + sx * (.5 if sx > 0 else 0) + (0 if sx < 0 else 0), y - sy * 2.5 + .5, zr + .5), 'frame')
                            else: out += P((x - sx * 2.5 - .5, y + (0 if sy > 0 else -.5), zr - .5),
                                           (x - sx * 2.5 + .5, y + (.5 if sy > 0 else 0), zr + .5), 'frame')
    if upright: return out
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
    top = c + A
    def nozzle(z):
        return (P((c - 2.5, top - .5, z - 2.5), (c + 2.5, top + .5, z + 2.5), 'band') +
                P((c - 1.5, top + .5, z - 1.5), (c + 1.5, top + 4, z + 1.5), 'band') +
                P((c - 2.5, top + 4, z - 2.5), (c + 2.5, top + 5, z + 2.5), 'brass'))
    def safety(z):
        dial = {f: [0, 0, 16, 16] for f in ('east', 'west')}
        rim = {f: [0, 0, 1, 16] for f in ('north', 'south', 'up', 'down')}
        return (P((c - 2, top - .5, z - 2), (c + 2, top + .5, z + 2), 'band') +
                P((c - 1.5, top + .5, z - 1.5), (c + 1.5, top + 3, z + 1.5), 'band') +
                P((c - 2, top + 3, z - 2), (c + 2, top + 3.5, z + 2), 'brass') +
                P((c - 1, top + 3.5, z - 1), (c + 1, top + 6.5, z + 1), 'band') +
                P((c - 1.5, top + 6.5, z - 1.5), (c + 1.5, top + 7.5, z + 1.5), 'brass') +
                P((c - .5, top + .5, z + 3), (c + .5, top + 3, z + 4), 'frame') +  # the gauge on its stem beside the valve
                P((c - .5, top + 3, z + 1.5), (c + .5, top + 7, z + 5.5), 'gauge', uvs={**dial, **rim}))
    if first and last:
        if ze - zs >= 10: out += nozzle(zs + 3) + safety(ze - 5)
    elif first: out += nozzle((zs + ze) / 2)
    elif last: out += safety((zs + ze) / 2 - 1)
    if first and not last and saddles and saddles[0][0] - zs >= 4:  # the drain, under the shell between the flange and the saddle
        d = zs + 2
        out += P((c - 1.5, INSET - .5, d - 1.5), (c + 1.5, INSET, d + 1.5), 'band')
        out += P((c - 1, 0, d - 1), (c + 1, INSET - .5, d + 1), 'band')
        out += P((c - 1.5, .5, d - 1.5), (c + 1.5, 1.5, d + 1.5), 'brass')
    return out


def assets():
    texture = NS + f'block/{TEXTURES}/'
    textures_of = {'shell': texture + 'shell', 'head': texture + 'head', 'particle': texture + 'shell'}
    if BLOCK == 'cryogenic_tank':  # the cryogenic tank wears white paint and silver steel; the high-pressure separator keeps shell/head
        textures_of = {'shell': texture + 'tank_shell', 'head': texture + 'tank_head', 'rim': texture + 'tank_head_rim',
                       'crown': texture + 'tank_head_crown', 'band': texture + 'tank_band', 'brass': texture + 'tank_flange',
                       'frame': texture + 'tank_frame', 'casing': texture + 'tank_saddle', 'gauge': texture + 'tank_gauge',
                       'particle': texture + 'tank_shell'}
    folder = A / f'models/block/{BLOCK}'
    for old in folder.glob('*.json'): old.unlink()
    heads = A / f'models/block/{BLOCK}/heads'
    for old in heads.glob('*.obj'): old.unlink()
    heads.mkdir(parents=True, exist_ok=True)
    (heads / 'head.mtl').write_text(''.join(f'newmtl {m}\nmap_Kd #{m}\n' for m in (('head', 'rim', 'crown') if gas() else ('head',))))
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
    assets()
    data()
    tutorials()
    print('Generated the cryogenic tank: models for each width, place and end, block state, loot and its lesson')
