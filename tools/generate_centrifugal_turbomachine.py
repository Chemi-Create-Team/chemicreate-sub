"""OBJ model of the centrifugal turbomachine: a shaft with a volute at each end (compander layout). Either volute compresses when
gas comes in at its eye and expands when gas comes in at its top nozzle; the model is the same either way.

Block units, origin at the corner of the controller block (the front volute's eye block, on the ground). Footprint x -1..2, y 0..3, z 0..3.
  shaft axis x 0.5 / y 1.5 along z; volutes about 2 blocks across (y 0.5-2.5) centred on z 0.5 and z 2.5
  discharge nozzles rise tangentially to flanges flush with y 3.0 over block column x 1..2 (z 0..1 and z 2..3)
  eyes (axial nozzles) end flush with the front face z 0 and the back face z 3
  the shaft input (Create shaft) leaves the bearing housing through the west face x -1 at y 1.5, z 1.5
Faces are flat polygons on plain colours, read like Create's crushing wheel rather than pixel art.
"""
import json
import math
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
FOLDER = 'block/centrifugal_turbomachine/'
COLOURS = {'casing': (178, 184, 190), 'flange': (140, 146, 152), 'housing': (120, 126, 134), 'dark': (52, 56, 62), 'brass': (190, 150, 70)}
TEXTURES = {name: MOD + FOLDER + name for name in COLOURS}
TEXTURES['particle'] = TEXTURES['casing']
AX, AY = .5, 1.5
TAU = math.tau


class Mesh:
    def __init__(self):
        self.rows = ['mtllib turbomachine.mtl', 'vt 0.1 0.1', 'vt 0.9 0.1', 'vt 0.9 0.9', 'vt 0.1 0.9']
        self.v = 0
        self.faces = 0
        self.material = None

    def vertex(self, p):
        self.v += 1
        self.rows.append('v %.5f %.5f %.5f' % tuple(p))
        return self.v

    def face(self, ids, material):
        if material != self.material:
            self.rows.append('usemtl ' + material)
            self.material = material
        self.rows.append('f ' + ' '.join('%d/%d' % (i, 1 + k % 4) for k, i in enumerate(ids)))
        self.faces += 1

    def loft(self, rings, material, caps=(True, True)):
        """Joins rings of equal size into a tube; caps close the first and last ring with a fan."""
        ids = [[self.vertex(p) for p in ring] for ring in rings]
        n = len(rings[0])
        for a, b in zip(ids, ids[1:]):
            for i in range(n):
                j = (i + 1) % n
                self.face([a[i], a[j], b[j], b[i]], material)
        for ring, ring_ids, reverse, cap in ((rings[0], ids[0], True, caps[0]), (rings[-1], ids[-1], False, caps[1])):
            if not cap:
                continue
            centre = self.vertex([sum(p[k] for p in ring) / n for k in range(3)])
            for i in range(n):
                tri = [centre, ring_ids[i], ring_ids[(i + 1) % n]]
                self.face(tri[::-1] if reverse else tri, material)

    def disc_z(self, r, z0, z1, material, sides=24, cx=AX, cy=AY):
        ring = lambda z: [(cx + r * math.cos(TAU * (i + .5) / sides), cy + r * math.sin(TAU * (i + .5) / sides), z) for i in range(sides)]
        self.loft([ring(z0), ring(z1)], material)

    def disc_x(self, r, x0, x1, material, cy, cz, sides=16):
        ring = lambda x: [(x, cy + r * math.sin(TAU * (i + .5) / sides), cz + r * math.cos(TAU * (i + .5) / sides)) for i in range(sides)]
        self.loft([ring(x1), ring(x0)], material)

    def disc_y(self, r, y0, y1, material, cx, cz, sides=24):
        ring = lambda y: [(cx + r * math.cos(TAU * (i + .5) / sides), y, cz - r * math.sin(TAU * (i + .5) / sides)) for i in range(sides)]
        self.loft([ring(y0), ring(y1)], material)

    def box(self, lo, hi, material):
        (x0, y0, z0), (x1, y1, z1) = lo, hi
        self.loft([[(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)] for z in (z0, z1)], material)

    def bolts_z(self, radius, z0, z1, count, cx=AX, cy=AY, size=.035):
        for i in range(count):
            a = TAU * (i + .5) / count
            x, y = cx + radius * math.cos(a), cy + radius * math.sin(a)
            self.box((x - size, y - size, z0), (x + size, y + size, z1), 'dark')

    def bolts_y(self, radius, y0, y1, count, cx, cz, size=.035):
        for i in range(count):
            a = TAU * (i + .5) / count
            x, z = cx + radius * math.cos(a), cz + radius * math.sin(a)
            self.box((x - size, y0, z - size), (x + size, y1, z + size), 'dark')


def section(centre, direction, radius, zc, sides=12):
    """A ring of the swept tube: perpendicular to its in-plane direction, spanning the outward normal and z."""
    dx, dy = direction
    length = math.hypot(dx, dy)
    nx, ny = dy / length, -dx / length                                  # outward for a counter-clockwise path
    return [(centre[0] + radius * math.cos(TAU * i / sides) * nx, centre[1] + radius * math.cos(TAU * i / sides) * ny,
             zc + radius * math.sin(TAU * i / sides)) for i in range(sides)]


def volute(m, zc, outboard):
    """One volute centred on zc; its eye faces outboard (-1 = toward z 0, +1 = toward z 3)."""
    steps = 40
    path = []
    for i in range(steps + 1):                                          # scroll: once round counter-clockwise from the tongue on the +x side
        t = TAU * i / steps
        rc = .16 + .26 * t / TAU                                        # tube radius grows toward the outlet
        rr = .80 + .20 * t / TAU - rc                                   # outer edge grows from 0.80 to 1.00
        path.append(((AX + rr * math.cos(t), AY + rr * math.sin(t)), (-math.sin(t), math.cos(t)), rc))
    end_x, end_r = path[-1][0][0], path[-1][2]
    for k in range(1, 9):                                               # discharge: up and outward to the grid column x 1.5, narrowing to the nozzle
        s = k / 8
        x = end_x + (1.5 - end_x) * (3 * s * s - 2 * s * s * s)
        y = AY + s * (2.62 - AY)
        dxds = (1.5 - end_x) * (6 * s - 6 * s * s)
        path.append(((x, y), (dxds, 2.62 - AY), end_r + (.3 - end_r) * s))
    rings = [section(c, d, r, zc) for c, d, r in path]
    m.loft(rings, 'casing')
    m.disc_y(.3, 2.6, 2.875, 'casing', 1.5, zc)                         # nozzle neck
    m.disc_y(.44, 2.875, 3.0, 'flange', 1.5, zc)                        # flange, top face flush with y 3
    m.bolts_y(.37, 2.85, 2.875, 8, 1.5, zc)
    m.disc_y(.2, 2.995, 3.0, 'dark', 1.5, zc)                           # bore
    # Front and back walls of the scroll's inner disc, the eye nozzle and its flange.
    face = zc + outboard * .3
    m.disc_z(.72, min(zc, face), max(zc, face), 'casing', sides=28)
    m.disc_z(.72, min(zc, zc - outboard * .3), max(zc, zc - outboard * .3), 'housing', sides=28)
    edge = zc + outboard * .5                                           # the block face
    m.disc_z(.32, min(face, edge - outboard * .08), max(face, edge - outboard * .08), 'casing')
    m.disc_z(.44, min(edge, edge - outboard * .08), max(edge, edge - outboard * .08), 'flange')
    m.bolts_z(.37, min(edge - outboard * .08, edge - outboard * .1), max(edge - outboard * .08, edge - outboard * .1), 8)
    m.disc_z(.22, min(edge, edge - outboard * .005), max(edge, edge - outboard * .005), 'dark')


def build():
    m = Mesh()
    volute(m, .5, -1)
    volute(m, 2.5, 1)
    # Bearing housing between the volutes, with bolted end flanges and a split band.
    m.disc_z(.46, .78, 2.22, 'housing', sides=20)
    for z in (.78, 2.12):
        m.disc_z(.56, z, z + .1, 'flange', sides=20)
        m.bolts_z(.52, z - .02 if z < 1 else z + .1, z if z < 1 else z + .12, 10)
    m.disc_z(.5, 1.45, 1.55, 'flange', sides=20)
    # Gearbox on the west side driving the shaft, with the Create shaft stub to the west face (x -1).
    m.box((-.3, 1.15, 1.2), (.1, 1.85, 1.8), 'housing')
    m.disc_x(.2, -.45, -.3, 'flange', 1.5, 1.5)
    m.box((-1.0, 1.375, 1.375), (-.45, 1.625, 1.625), 'brass')
    # Lube oil lines along the housing.
    m.box((.34, 1.93, .9), (.4, 1.99, 2.1), 'brass')
    m.box((.6, 1.93, .9), (.66, 1.99, 2.1), 'brass')
    return m


def main():
    m = build()
    folder = ASSETS / 'models' / FOLDER
    folder.mkdir(parents=True, exist_ok=True)
    (folder / 'body.obj').write_text('\n'.join(m.rows) + '\n')
    (folder / 'turbomachine.mtl').write_text(''.join('newmtl %s\nmap_Kd #%s\n' % (n, n) for n in COLOURS))
    (folder / 'body.json').write_text(json.dumps({'parent': 'minecraft:block/block', 'textures': TEXTURES, 'loader': 'neoforge:obj',
        'model': MOD + 'models/' + FOLDER + 'body.obj', 'automatic_culling': False, 'flip_v': True}, indent=2) + '\n')
    textures = ASSETS / 'textures' / FOLDER
    textures.mkdir(parents=True, exist_ok=True)
    for name, colour in COLOURS.items():                                # plain colours: the faces and the light do the shading
        Image.new('RGBA', (16, 16), colour + (255,)).save(textures / (name + '.png'))
    print('faces', m.faces)


if __name__ == '__main__':
    main()
