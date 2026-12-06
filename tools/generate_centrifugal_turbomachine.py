"""OBJ model of the centrifugal turbomachine: one casing that compresses (flow in at the eye) or expands (flow in at the top nozzle).

Block units, origin at the corner of the controller block (the one the shaft axis passes through, on the ground).
Footprint x -1..2 (3 wide), z 0..2 (2 deep), y 0..3:
  y 0.0-0.5  base skid and legs
  y 0.5-2.5  volute casing, about 2 blocks across, shaft axis at x 0.5 / y 1.5 along z
  y 2.5-3.0  discharge nozzle and flange, top face flush with y 3.0 over block column x 1..2, z 0..1
The axial eye (inlet for the compressor) has its flange flush with the front face z 0; the shaft stub ends at the back face z 2.
"""
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
FOLDER = 'block/centrifugal_turbomachine/'
TEXTURES = {name: MOD + 'block/gas_compressor/' + name for name in ('painted', 'satin', 'cast', 'steel', 'base')}
TEXTURES['particle'] = TEXTURES['painted']
AX, AY = .5, 1.5                       # shaft axis
Z0, Z1 = .15, .85                      # volute width along the shaft
TONGUE, GROWTH = .84, .16              # volute radius grows from the tongue to the outlet over one turn
DUCT_TOP = 2.75                        # top of the discharge duct; the flange sits on it up to y 3


class Mesh:
    def __init__(self):
        self.rows = ['mtllib turbomachine.mtl']
        self.v = 0
        self.vt = 0
        self.faces = 0

    def vertex(self, p):
        self.v += 1
        self.rows.append('v %.5f %.5f %.5f' % p)
        return self.v

    def face(self, points, material):
        """One planar polygon (3+ points, counter-clockwise seen from outside) with its UV projected along its normal and fitted to 0..1."""
        if self.rows[-1] != 'usemtl ' + material and not self.rows[-1].startswith('f '):
            pass
        self.rows.append('usemtl ' + material)
        a, b, c = points[0], points[1], points[2]
        n = cross(sub(b, a), sub(c, a))
        axis = max(range(3), key=lambda i: abs(n[i]))
        keep = [i for i in range(3) if i != axis]
        uv = [(p[keep[0]], p[keep[1]]) for p in points]
        u0, v0 = min(u for u, _ in uv), min(v for _, v in uv)
        span = max(1, max(u for u, _ in uv) - u0, max(v for _, v in uv) - v0)
        ids = [self.vertex(p) for p in points]
        tex = []
        for u, v in uv:
            self.vt += 1
            self.rows.append('vt %.5f %.5f' % ((u - u0) / span, (v - v0) / span))
            tex.append(self.vt)
        self.rows.append('f ' + ' '.join('%d/%d' % (i, t) for i, t in zip(ids, tex)))
        self.faces += 1

    def box(self, lo, hi, material):
        x0, y0, z0 = lo
        x1, y1, z1 = hi
        P = lambda x, y, z: (x, y, z)
        self.face([P(x0, y0, z0), P(x0, y1, z0), P(x1, y1, z0), P(x1, y0, z0)], material)  # -z
        self.face([P(x0, y0, z1), P(x1, y0, z1), P(x1, y1, z1), P(x0, y1, z1)], material)  # +z
        self.face([P(x0, y0, z0), P(x0, y0, z1), P(x0, y1, z1), P(x0, y1, z0)], material)  # -x
        self.face([P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1), P(x1, y0, z1)], material)  # +x
        self.face([P(x0, y0, z0), P(x1, y0, z0), P(x1, y0, z1), P(x0, y0, z1)], material)  # -y
        self.face([P(x0, y1, z0), P(x0, y1, z1), P(x1, y1, z1), P(x1, y1, z0)], material)  # +y

    def prism(self, outline, z0, z1, material, centre=None):
        """Extrudes an x-y outline (counter-clockwise) from z0 to z1; caps are fans from centre (the outline must be star-shaped about it) or one polygon."""
        n = len(outline)
        for i in range(n):
            (xa, ya), (xb, yb) = outline[i], outline[(i + 1) % n]
            self.face([(xa, ya, z0), (xb, yb, z0), (xb, yb, z1), (xa, ya, z1)], material)
        if centre is None:
            self.face([(x, y, z1) for x, y in outline], material)
            self.face([(x, y, z0) for x, y in reversed(outline)], material)
        else:
            cx, cy = centre
            for i in range(n):
                (xa, ya), (xb, yb) = outline[i], outline[(i + 1) % n]
                self.face([(cx, cy, z1), (xa, ya, z1), (xb, yb, z1)], material)
                self.face([(cx, cy, z0), (xb, yb, z0), (xa, ya, z0)], material)

    def cylinder_z(self, cx, cy, r, z0, z1, material, sides=16):
        ring = [(cx + r * math.cos(math.tau * (i + .5) / sides), cy + r * math.sin(math.tau * (i + .5) / sides)) for i in range(sides)]
        self.prism(ring, z0, z1, material, centre=(cx, cy))

    def cylinder_y(self, cx, cz, r, y0, y1, material, sides=16):
        ring = [(cx + r * math.cos(math.tau * (i + .5) / sides), cz - r * math.sin(math.tau * (i + .5) / sides)) for i in range(sides)]
        n = len(ring)
        for i in range(n):
            (xa, za), (xb, zb) = ring[i], ring[(i + 1) % n]
            self.face([(xa, y0, za), (xa, y1, za), (xb, y1, zb), (xb, y0, zb)], material)
            self.face([(cx, y1, cz), (xb, y1, zb), (xa, y1, za)], material)
            self.face([(cx, y0, cz), (xa, y0, za), (xb, y0, zb)], material)


def sub(a, b): return tuple(x - y for x, y in zip(a, b))
def cross(a, b): return (a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0])


def volute_radius(theta):
    return TONGUE + GROWTH * theta / math.tau


def build():
    m = Mesh()
    # Volute scroll: a spiral from the tongue (theta 0, +x side) once round counter-clockwise (seen from the eye) to the outlet.
    steps = 48
    spiral = [(AX + volute_radius(t) * math.cos(t), AY + volute_radius(t) * math.sin(t))
              for t in (math.tau * i / steps for i in range(steps + 1))]
    m.prism(spiral[:-1] + [spiral[-1]], Z0, Z1, 'painted', centre=(AX, AY))
    # Discharge diffuser: rises tangentially from the end of the scroll, its outer wall flaring out, to the nozzle.
    inner, outer_end = AX + TONGUE, AX + TONGUE + GROWTH
    duct = [(inner, AY), (outer_end, AY), (AX + 1.25, AY + .7), (AX + 1.25, DUCT_TOP), (inner, DUCT_TOP)]
    m.prism(duct, Z0, Z1, 'painted')
    nozzle_x, nozzle_z = 1.5, .5
    m.cylinder_y(nozzle_x, nozzle_z, .3, DUCT_TOP - .1, 2.875, 'satin')
    m.cylinder_y(nozzle_x, nozzle_z, .42, 2.875, 3.0, 'steel')                     # discharge flange, flush with y 3
    for i in range(8):                                                             # flange bolts
        a = math.tau * (i + .5) / 8
        bx, bz = nozzle_x + .35 * math.cos(a), nozzle_z + .35 * math.sin(a)
        m.box((bx - .03, 2.85, bz - .03), (bx + .03, 2.875, bz + .03), 'cast')
    # Split line ribs round the scroll and on the diffuser.
    rib = [(AX + (volute_radius(t) + .04) * math.cos(t), AY + (volute_radius(t) + .04) * math.sin(t))
           for t in (math.tau * i / steps for i in range(steps + 1))]
    m.prism(rib, .46, .54, 'cast', centre=(AX, AY))
    # Eye (axial inlet): shroud, nozzle and flange flush with the front face.
    m.cylinder_z(AX, AY, .6, .08, Z0, 'satin')
    m.cylinder_z(AX, AY, .34, .08, .1, 'satin')
    m.cylinder_z(AX, AY, .45, .02, .08, 'steel')
    for i in range(8):
        a = math.tau * (i + .5) / 8
        m.box((AX + .38 * math.cos(a) - .03, AY + .38 * math.sin(a) - .03, 0), (AX + .38 * math.cos(a) + .03, AY + .38 * math.sin(a) + .03, .02), 'cast')
    m.cylinder_z(AX, AY, .26, .015, .02, 'cast')                                   # dark bore of the eye
    # Back cover, bearing housing, coupling and shaft stub to the back face.
    m.cylinder_z(AX, AY, .62, Z1, .95, 'satin')
    m.cylinder_z(AX, AY, .28, .95, 1.7, 'cast')
    for i in range(6):                                                             # cooling fins on the bearing housing
        z = 1.05 + i * .11
        m.cylinder_z(AX, AY, .34, z, z + .04, 'cast')
    m.cylinder_z(AX, AY, .36, 1.7, 1.8, 'steel')
    m.box((AX - .125, AY - .125, 1.8), (AX + .125, AY + .125, 2.0), 'steel')
    # Base skid (y 0-0.125), legs under the scroll and a pedestal under the bearing, up to the casing.
    for x in (-.55, 1.35):
        m.box((x, 0, .05), (x + .2, .125, 1.95), 'base')
    for z in (.1, 1.75):
        m.box((-.55, 0, z), (1.55, .125, z + .15), 'base')
    m.box((-.55, 0, .7), (1.55, .125, .85), 'base')
    m.box((-.55, 0, 1.275), (1.55, .125, 1.425), 'base')                            # under the bearing pedestal
    for x in (-.15, 1.0):
        y_top = AY - math.sqrt(max(0, volute_radius(math.atan2(-1, x - AX) % math.tau) ** 2 - (x + .075 - AX) ** 2)) + .06
        m.box((x, .125, Z0 + .05), (x + .15, y_top, Z1 - .05), 'base')
        m.box((x - .05, .125, Z0), (x + .2, .2, Z1), 'base')                       # foot plate
    m.box((AX - .2, .125, 1.1), (AX + .2, AY - .22, 1.6), 'base')
    m.box((AX - .3, .125, 1.05), (AX + .3, .2, 1.65), 'base')
    return m


def main():
    m = build()
    folder = ASSETS / 'models' / FOLDER
    folder.mkdir(parents=True, exist_ok=True)
    (folder / 'body.obj').write_text('\n'.join(m.rows) + '\n')
    (folder / 'turbomachine.mtl').write_text(''.join('newmtl %s\nmap_Kd #%s\n' % (n, n) for n in ('painted', 'satin', 'cast', 'steel', 'base')))
    (folder / 'body.json').write_text(json.dumps({'parent': 'minecraft:block/block', 'textures': TEXTURES, 'loader': 'neoforge:obj',
        'model': MOD + 'models/' + FOLDER + 'body.obj', 'automatic_culling': False, 'flip_v': True}, indent=2) + '\n')
    print('faces', m.faces)


if __name__ == '__main__':
    main()
