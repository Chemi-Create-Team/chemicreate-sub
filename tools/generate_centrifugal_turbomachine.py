"""Java block model of the centrifugal turbomachine (compander layout): a shaft with a volute at each end and a bearing housing on two
pedestals between them. Built from cubes turned in 22.5 degree steps, like Create's crushing wheel, so it is a plain block model json.

The model belongs to the centre block of a 3x3x3 footprint (pixels relative to that block, 16 per block, -16..32 on every axis):
  ground y -16; shaft axis x 8 / y 8 along z (1.5 blocks above the ground)
  volutes about 2 blocks across, centred on z -8 and z 24; discharge flanges flush with the top y 32 over x 16..32
  eyes (axial nozzles) flush with the front face z -16 and the back face z 32; Create shaft stub out of the west face x -16
"""
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
FOLDER = 'block/centrifugal_turbomachine/'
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


def volute(zc, outboard):
    """One volute centred on zc; its eye opens on the block face outboard (-1 = z -16, +1 = z 32)."""
    steps = 16
    for i in range(steps):
        t = (i + .5) / steps                                         # how far round, for the size
        theta = 360 * i / steps                                      # turned only in the 22.5 degree steps block models allow
        outer = 12.8 + 7.2 * t                                       # grows until its outer wall meets the discharge pipe's at x 28
        rc = 2.6 + 5.4 * t
        rr = outer - rc
        a = math.radians(theta)
        c = (AX + rr * math.cos(a), AY + rr * math.sin(a), zc)
        chord = outer * math.tan(math.pi / steps) + 1.2
        turned(c, (rc, chord, min(rc * .72, 6.5)), 'alloy', 'z', theta)
        turned(c, (rc * .72, chord, min(rc, 6.5)), 'alloy', 'z', theta)
    # Discharge: a straight square pipe (Create's 8 px bore) rising tangentially from the scroll to the top face, with a 10 px rim.
    cube((20, 2, zc - 4), (28, 30, zc + 4), 'alloy')
    rim('y', (24, 31, zc), -1)
    # Side walls inside the scroll ring; the eye is the same square pipe with its rim on the block face.
    disc('z', (AX, AY, zc), 10.5, 4, 'alloy')
    face = zc + 8 * outboard
    cube((AX - 4, AY - 4, min(face - 2 * outboard, face - 5 * outboard)), (AX + 4, AY + 4, max(face - 2 * outboard, face - 5 * outboard)), 'alloy')
    rim('z', (AX, AY, face - outboard), -outboard)


def build():
    volute(-8, -1)
    volute(24, 1)
    disc('z', (AX, AY, 8), 7, 10.5, 'alloy')                         # bearing housing between the volutes
    for z in (-1.5, 17.5):
        disc('z', (AX, AY, z), 8.5, 1, 'alloy')
    for z0 in (-1, 13):                                              # bearing pedestals down to the ground
        cube((2, -16, z0), (14, AY - 6, z0 + 4), 'casing')
    # Gearbox under the bearing housing between the pedestals; the Create shaft comes in through the west face of the
    # bottom-left block (x -16, y -8, z 8) and turns the machine.
    cube((1, -16, 3), (15, 1.5, 13), 'gearbox')
    cube((-16, -10, 6), (1, -6, 10), 'axis')
    for e in elements:
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, e


def main():
    build()
    textures = {'alloy': 'create:block/andesite_block', 'casing': 'create:block/andesite_casing', 'gearbox': 'create:block/gearbox',
                'axis': 'create:block/axis', 'bore': 'minecraft:block/black_concrete', 'particle': 'create:block/andesite_block'}
    folder = ASSETS / 'models' / FOLDER
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob('*'):
        old.unlink()
    (folder / 'block.json').write_text(json.dumps({'textures': textures, 'elements': elements}, indent=1) + '\n')
    tex = ASSETS / 'textures' / FOLDER
    for old in tex.glob('*.png'):
        old.unlink()
    if tex.exists():
        tex.rmdir()
    print('elements', len(elements))


if __name__ == '__main__':
    main()
