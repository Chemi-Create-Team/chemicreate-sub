"""Java block models of the centrifugal gas compressor and the expansion turbine: one overhung volute casing with its axial eye at the front, a bearing
housing behind it on pedestals and the shaft end at the back. The compressor has a second suction nozzle opposite its discharge; the turbine has a flanged exhaust
duct and a darker casing. Built from cubes turned in 22.5 degree steps, like Create's crushing wheel, so they are plain block model jsons.

The models belong to the centre block of a 3x3x3 footprint (pixels relative to that block, 16 per block, -16..32 on every axis):
  ground y -16; shaft axis x 8 / y 8 along z (1.5 blocks above the ground)
  volute, a full ring 2.5 blocks across centred on z -8; the discharge (turbine: inlet) flange flush with the top y 32 over x 16..32, the compressor's suction nozzle over x -16..0
  eye (axial square port) flush with the front face z -16; the shaft end reaches the back face z 32
"""
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
FOLDER = 'block/centrifugal_turbomachine/'
CASINGS = {'compressor': 'create:block/andesite_block', 'turbine': 'create:block/industrial_iron_block'}
AX, AY = 8, 8
elements = []


def cube(lo, hi, tex, axis=None, angle=0, origin=None, plain=False):
    lo, hi = [round(v, 3) for v in lo], [round(v, 3) for v in hi]
    faces = {}
    size = [hi[i] - lo[i] for i in range(3)]
    dims = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}
    for side, (a, b) in dims.items():
        # plain: the inside of the texture stretched over the face, so many small turned cubes read as one smooth casting
        uv = [5, 5, 11, 11] if plain else [0, 0, min(16, max(.5, size[a])), min(16, max(.5, size[b]))]
        faces[side] = {'uv': uv, 'texture': '#' + tex}
    element = {'from': lo, 'to': hi, 'faces': faces}
    if angle:
        element['rotation'] = {'angle': angle, 'axis': axis, 'origin': [round(v, 3) for v in origin]}
    elements.append(element)


def turned(centre, half, tex, axis, degrees):
    """A cube of half sizes {half} (in its own frame) centred on {centre}, turned {degrees} about {axis}; quarter turns swap the sides."""
    q = round(degrees / 90)
    rest = degrees - 90 * q
    h = list(half)
    plane = {'x': (1, 2), 'y': (0, 2), 'z': (0, 1)}[axis]
    if q % 2:
        h[plane[0]], h[plane[1]] = h[plane[1]], h[plane[0]]
    if axis == 'y':
        rest = -rest                                    # Minecraft turns about y clockwise seen from above
    cube([centre[i] - h[i] for i in range(3)], [centre[i] + h[i] for i in range(3)], tex, axis, rest, centre, plain=True)


def disc(axis, centre, radius, half_length, tex, sides=16):
    """A regular {sides}-gon cylinder (radius = apothem) from planks across it turned in 360/{sides} degree steps, as Create builds its wheels."""
    along = 'xyz'.index(axis)
    width = radius * math.tan(math.pi / sides)
    for k in range(sides // 2):
        half = [radius, width, radius] if axis != 'y' else [radius, radius, width]
        if axis == 'x':
            half = [half_length, radius, width]
        half[along] = half_length
        turned(centre, half, tex, axis, 360 / sides * k)


def rim(axis, centre, inward):
    """Create's pipe end: a 10 px square frame 2 px deep around the 8 px bore, the dark bore 1 px in from the outer face."""
    along = 'xyz'.index(axis)
    u, v = [i for i in range(3) if i != along]
    for (u0, u1), (v0, v1) in (((-5, -3), (-5, 5)), ((3, 5), (-5, 5)), ((-3, 3), (-5, -3)), ((-3, 3), (3, 5)), ((-3, 3), (-3, 3))):
        bore = u0 == -3 and v0 == -3
        f, t = list(centre), list(centre)
        f[along], t[along] = (min(centre[along], centre[along] + inward), max(centre[along], centre[along] + inward)) if bore else (centre[along] - 1, centre[along] + 1)
        f[u], t[u] = centre[u] + u0, centre[u] + u1
        f[v], t[v] = centre[v] + v0, centre[v] + v1
        cube(f, t, 'bore' if bore else 'alloy')


def volute(zc, outboard, suction):
    """The volute centred on zc; its eye opens on the block face outboard (-1 = z -16, +1 = z 32). The compressor ({suction}) has a second suction nozzle."""
    steps = 16
    outer, rc = 20, 6                                                # a full ring; its outer wall at x 28 is the discharge pipe's
    for i in range(steps):
        theta = 360 * i / steps                                      # turned only in the 22.5 degree steps block models allow
        a = math.radians(theta)
        c = (AX + (outer - rc) * math.cos(a), AY + (outer - rc) * math.sin(a), zc)
        chord = outer * math.tan(math.pi / steps) + 1.2
        turned(c, (rc, chord, rc * .72), 'alloy', 'z', theta)
        turned(c, (rc * .72, chord, rc), 'alloy', 'z', theta)
    # Discharge: a straight square pipe (Create's 8 px bore) sunk into the ring's east side and rising to the top face, with a 10 px rim.
    cube((20, AY, zc - 4), (28, 30, zc + 4), 'alloy')
    rim('y', (24, 31, zc), -1)
    if suction:
        # Suction nozzle: the same pipe on the ring's west side, a second feed into the eye's suction.
        cube((-12, AY, zc - 4), (-4, 30, zc + 4), 'alloy')
        rim('y', (-8, 31, zc), -1)
    # Side walls inside the scroll ring; the eye is the same square pipe with its rim on the block face.
    disc('z', (AX, AY, zc), 10.5, 4, 'alloy')
    face = zc + 8 * outboard
    cube((AX - 4, AY - 4, min(face - 2 * outboard, face - 5 * outboard)), (AX + 4, AY + 4, max(face - 2 * outboard, face - 5 * outboard)), 'alloy')
    rim('z', (AX, AY, face - outboard), -outboard)


def build(turbine):
    elements.clear()
    volute(-8, -1, not turbine)
    if turbine:
        disc('z', (AX, AY, -13.5), 7.5, 1, 'alloy')                  # the exhaust duct's flange around the eye
    disc('z', (AX, AY, 10), 7, 12.5, 'alloy')                        # bearing housing behind the volute
    disc('z', (AX, AY, -3), 8.5, 1.5, 'alloy')                       # flanges of the housing; the front one meets the volute
    disc('z', (AX, AY, 21.5), 8.5, 1, 'alloy')
    cube((AX - 2, AY - 2, 22), (AX + 2, AY + 2, 32), 'alloy')       # the shaft end the Create shaft joins
    disc('z', (AX, AY, 25), 5, 1.5, 'alloy')                         # coupling flange
    cube((3, -16, -14), (13, -12, 19), 'casing')                     # skid under the whole machine
    cube((2, -12, -14), (14, -10, -2), 'casing')                     # the volute's foot on the skid
    for z0 in (1, 15):                                               # bearing pedestals from the skid up to the housing
        cube((2, -12, z0), (14, AY - 6, z0 + 4), 'casing')
    boxes = [bounds(e) for e in elements]
    for e in elements:
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, e
    assert len(parts(boxes)) == 1, 'the model has floating parts: %d' % len(parts(boxes))


def bounds(e):
    """The axis-aligned box of an element, including its turn."""
    corners = [[(e['from'], e['to'])[i >> k & 1][k] for k in range(3)] for i in range(8)]
    r = e.get('rotation')
    if r:
        a, ax, o = math.radians(r['angle']), 'xyz'.index(r['axis']), r['origin']
        u, v = [i for i in range(3) if i != ax]
        for c in corners:
            du, dv = c[u] - o[u], c[v] - o[v]
            c[u], c[v] = o[u] + du * math.cos(a) - dv * math.sin(a), o[v] + du * math.sin(a) + dv * math.cos(a)
    return [min(c[i] for c in corners) for i in range(3)], [max(c[i] for c in corners) for i in range(3)]


def parts(boxes):
    """Groups of boxes that touch or overlap, so a floating part shows as a second group."""
    groups = []
    for lo, hi in boxes:
        joined = [g for g in groups if any(all(lo[i] <= h[i] + .01 and l[i] <= hi[i] + .01 for i in range(3)) for l, h in g)]
        merged = [b for g in joined for b in g] + [(lo, hi)]
        groups = [g for g in groups if g not in joined] + [merged]
    return groups


def main():
    textures = {'casing': 'create:block/andesite_casing', 'bore': 'minecraft:block/black_concrete', 'particle': 'create:block/andesite_block'}
    folder = ASSETS / 'models' / FOLDER
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob('*'):
        old.unlink()
    for name, casing in CASINGS.items():
        build(name == 'turbine')
        (folder / f'{name}.json').write_text(json.dumps({'textures': {**textures, 'alloy': casing}, 'elements': elements}, indent=1) + '\n')
        print(name, 'elements', len(elements))
    (folder / 'part.json').write_text(json.dumps({'textures': {'particle': textures['particle']}}, indent=2) + '\n')


if __name__ == '__main__':
    main()
