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
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
FOLDER = 'block/centrifugal_turbomachine/'
COLOURS = {'casing': (176, 182, 188), 'flange': (136, 142, 150), 'housing': (112, 118, 128), 'dark': (46, 50, 56), 'brass': (196, 152, 66), 'base': (88, 92, 98)}
AX, AY = 8, 8
elements = []


def cube(lo, hi, tex, axis=None, angle=0, origin=None):
    lo, hi = [round(v, 3) for v in lo], [round(v, 3) for v in hi]
    faces = {}
    size = [hi[i] - lo[i] for i in range(3)]
    dims = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}
    for side, (a, b) in dims.items():
        faces[side] = {'uv': [0, 0, min(16, max(.5, size[a])), min(16, max(.5, size[b]))], 'texture': '#' + tex}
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
    cube([centre[i] - h[i] for i in range(3)], [centre[i] + h[i] for i in range(3)], tex, axis, rest, centre)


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


def volute(zc, outboard):
    steps = 16
    for i in range(steps):
        t = (i + .5) / steps
        theta = 360 * t
        outer = 12.8 + 3.2 * t
        rc = 2.6 + 4.4 * t
        rr = outer - rc
        a = math.radians(theta)
        c = (AX + rr * math.cos(a), AY + rr * math.sin(a), zc)
        chord = outer * math.tan(math.pi / steps) + 1.2
        # Rounded section: a wide flat cube and a narrow tall one, turned to the scroll's direction.
        turned(c, (rc, chord, rc * .72), 'casing', 'z', theta)
        turned(c, (rc * .72, chord, rc), 'casing', 'z', theta)
    # Discharge: rises from the end of the scroll to the nozzle over x 24.
    end_x, end_rc = AX + 16 - 7, 7
    for k in range(5):
        s = (k + .5) / 5
        x = end_x + (24 - end_x) * s
        y = AY + 1 + s * 17
        rc = end_rc + (5 - end_rc) * s
        cube((x - rc, y - 2.4, zc - rc * .72), (x + rc, y + 2.4, zc + rc * .72), 'casing')
        cube((x - rc * .72, y - 2.4, zc - rc), (x + rc * .72, y + 2.4, zc + rc), 'casing')
    disc('y', (24, 28, zc), 5, 2, 'casing', sides=8)
    disc('y', (24, 30.9, zc), 7.5, 1, 'flange')
    disc('y', (24, 31, zc), 3.5, 1, 'dark', sides=8)
    # Side walls inside the scroll ring, the eye nozzle and its flange at the block face.
    disc('z', (AX, AY, zc), 10.5, 4, 'casing')
    face = zc + 8 * outboard                                         # the block face the eye opens on
    disc('z', (AX, AY, face - 3.5 * outboard), 5, 2.5, 'casing', sides=8)
    disc('z', (AX, AY, face - 1.1 * outboard), 7, 1, 'flange')
    disc('z', (AX, AY, face - 1 * outboard), 3.5, 1, 'dark', sides=8)


def build():
    volute(-8, -1)
    volute(24, 1)
    disc('z', (AX, AY, 8), 7, 10.5, 'housing')                      # bearing housing between the volutes
    for z in (-1.5, 8, 17.5):
        disc('z', (AX, AY, z), 8.5, 1, 'flange')
    for z0 in (0, 12):                                               # pedestals under the bearings, on foot plates
        cube((3, -14, z0), (13, AY - 6, z0 + 4), 'base')
        cube((1, -16, z0 - 1), (15, -14, z0 + 5), 'base')
    cube((-4, 3, 4), (2, 13, 12), 'housing')                         # gearbox for the shaft input
    cube((-16, 6, 6), (-4, 10, 10), 'brass')
    cube((5, 14.6, -1), (6, 15.6, 17), 'brass')                      # lube oil lines along the top
    cube((10, 14.6, -1), (11, 15.6, 17), 'brass')
    for e in elements:
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, e


def main():
    build()
    textures = {name: MOD + FOLDER + name for name in COLOURS}
    textures['particle'] = textures['casing']
    folder = ASSETS / 'models' / FOLDER
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob('*'):
        old.unlink()
    (folder / 'block.json').write_text(json.dumps({'textures': textures, 'elements': elements}, indent=1) + '\n')
    tex = ASSETS / 'textures' / FOLDER
    tex.mkdir(parents=True, exist_ok=True)
    for name, colour in COLOURS.items():                             # plain colour with a slightly darker rim, Create style
        image = Image.new('RGBA', (16, 16), colour + (255,))
        ImageDraw.Draw(image).rectangle((0, 0, 15, 15), outline=tuple(int(c * .86) for c in colour) + (255,))
        image.save(tex / (name + '.png'))
    print('elements', len(elements))


if __name__ == '__main__':
    main()
