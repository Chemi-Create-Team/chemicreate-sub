"""Models and 16 px materials for the reciprocating compressor."""
import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
MOD = 'create_refinery_n_reactors:'
FOLDER = 'block/reciprocating_compressor/'
MATERIALS = {name: MOD + 'block/gas_compressor/' + name for name in ('cast', 'steel', 'brass', 'fins', 'base', 'dial')}
MATERIALS['particle'] = MATERIALS['cast']
SHELL = {name: MOD + 'block/gas_compressor/' + name for name in ('painted', 'satin', 'pane')}
SHELL.update({name: MATERIALS[name] for name in ('cast', 'steel', 'base')})
SHELL['particle'] = SHELL['painted']
INDUSTRIAL = SHELL | {'cooling_rib': MOD + 'block/gas_compressor/cooling_rib'}
SIDES = ('north', 'south', 'east', 'west', 'up', 'down')


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + '\n')


def box(bounds, material, uv=None):
    dx, dy, dz = [min(16, bounds[i+3]-bounds[i]) for i in range(3)]
    faces = {}
    for side in SIDES:
        w, h = (dx, dz) if side in ('up', 'down') else (dx, dy) if side in ('north', 'south') else (dz, dy)
        face_uv = list(uv) if uv is not None else [(16-w)/2, (16-h)/2, (16+w)/2, (16+h)/2]
        faces[side] = {'texture': '#' + material, 'uv': face_uv}
    return {'from': list(bounds[:3]), 'to': list(bounds[3:]), 'faces': faces}


def model(name, elements, textures=MATERIALS, **options):
    write(ASSETS / 'models' / (FOLDER + name + '.json'), {'parent': 'minecraft:block/block', 'textures': textures, 'elements': elements, **options})
    return MOD + FOLDER + name


def octagon(y0, y1, radius, material):
    cut = radius * .4142
    return [box((8-cut, y0, 8-radius, 8+cut, y1, 8-cut), material),
            box((8-radius, y0, 8-cut, 8+radius, y1, 8+cut), material),
            box((8-cut, y0, 8+cut, 8+cut, y1, 8+radius), material)]


def opposed_textures():
    folder = ASSETS / 'textures/block/gas_compressor'
    for name, shades in {
        'painted': ((213, 219, 219), (230, 234, 233), (193, 201, 205)),
        'satin': ((133, 148, 157), (157, 172, 181), (105, 122, 134)),
        'cooling_rib': ((153, 170, 182), (173, 190, 198), (128, 147, 161)),
    }.items():
        surface = Image.new('RGB', (16, 16), shades[0])
        draw = ImageDraw.Draw(surface)
        draw.line((0, 0, 15, 0), shades[1])
        draw.line((0, 15, 15, 15), shades[2])
        for x, y, length in ((2, 3, 6), (10, 5, 3), (3, 10, 4), (8, 12, 5)):
            draw.line((x, y, x + length, y), shades[(x + y) % 2 + 1])
        surface.save(folder / f'{name}.png')
    glass = Image.new('RGBA', (16, 16))
    draw = ImageDraw.Draw(glass)
    draw.rectangle((2, 2, 13, 13), outline=(88, 104, 109, 255))
    draw.line((3, 3, 12, 3), (181, 198, 199, 255))
    glass.save(folder / 'pane.png')


def opposed_drive():
    body = [box((0, 0, 0, 16, 2, 16), 'base'), box((1, 2, 1, 15, 3, 15), 'satin')]
    body += [box((1, 3, .5, 15, 14, 2), 'painted'), box((1, 3, 14, 15, 14, 15.5), 'painted')]
    body += [box((0, 3, 1, 2, 14, 3), 'painted'), box((14, 3, 1, 16, 14, 3), 'painted'),
             box((0, 3, 13, 2, 14, 15), 'painted'), box((14, 3, 13, 16, 14, 15), 'painted')]
    for x in (0, 14):
        body += [box((x, 3, 3, x + 2, 5, 13), 'satin'), box((x, 11, 3, x + 2, 14, 13), 'painted')]
    for x0, x1 in ((-.125, .125), (15.875, 16.125)):
        body.append(box((x0, 13.1, 4.5, x1, 15.1, 11.5), 'satin'))
        for z in (4.8, 10.7):
            body.append(box((x0-.05, 13.7, z, x1+.05, 14.6, z+.5), 'cast'))
    body += [box((5, 5, 0, 11, 11, 1), 'satin'), box((6, 6, 14, 10, 10, 16), 'steel')]
    body += [box((0, 14, 0, 16, 16, 2), 'painted'), box((0, 14, 14, 16, 16, 16), 'painted'),
             box((0, 14, 2, 2, 16, 14), 'painted'), box((14, 14, 2, 16, 16, 14), 'painted')]
    lid = [box((2, 14, 2, 14, 15.5, 14), 'satin'), box((3, 15.5, 3, 13, 16, 13), 'painted')]
    for x, z in ((4,4), (11,4), (4,11), (11,11)):
        lid.append(box((x, 15.9, z, x + 1, 16, z + 1), 'cast'))
    model('opposed_closed', body + lid, SHELL)
    pane = box((2, 15.625, 2, 14, 15.875, 14), 'pane', (2, 2, 14, 14))
    pane['faces'] = {key: pane['faces'][key] for key in ('up', 'down')}
    model('opposed_window', body + [pane], SHELL, render_type='minecraft:cutout')
    guide = [box((0, 4, 4, 16, 5, 12), 'cast'), box((0, 11, 4, 16, 12, 12), 'satin')]
    for z in (4, 11):
        guide += [box((0, 5, z, 16, 6, z + 1), 'cast'), box((0, 10, z, 16, 11, z + 1), 'satin')]
        for x in (0, 14):
            guide.append(box((x, 6, z, x + 2, 10, z + 1), 'cast'))
    model('opposed_guide', guide, SHELL)
    crank = [box((4, 6, 4.5, 12, 10, 6.5), 'cast'), box((4, 6, 9.5, 12, 10, 11.5), 'cast'),
             box((4.5, 7, 5, 6.5, 9, 8), 'steel'), box((9.5, 7, 8, 11.5, 9, 11), 'steel')]
    model('opposed_crank', crank, SHELL)
    model('opposed_rod', [box((0, -1, -1, 12, 1, 1), 'steel')], SHELL)
    model('opposed_piston_rod', [box((0, -1, -1, 20, 1, 1), 'steel')], SHELL)
    model('opposed_crosshead', [box((-2.5, -2, -2.5, 2.5, 2, 2.5), 'cast'),
          box((-1.5, -1, -2.875, 1.5, 1, 2.875), 'satin')], SHELL)
    piston_mesh()
    industrial_parts()


class Mesh:
    def __init__(self, *, planar_uv=False):
        self.rows = ['mtllib industrial.mtl', 'vt 0 0', 'vt 1 0', 'vt 1 1', 'vt 0 1']
        self.vertices = 0
        self.texture_vertices = 4
        self.planar_uv = planar_uv

    def tube(self, path, radial, material, *, sides=12, caps=(True, True)):
        start = self.vertices + 1
        profile = [(math.cos(angle), math.sin(angle)) for angle in
                   (math.tau * (i + .5) / sides for i in range(sides))]
        for centre, radius in path:
            for a, b in profile:
                vector = radial(centre, a * radius, b * radius)
                self.rows.append('v ' + ' '.join(f'{n / 16:.5f}' for n in vector))
                self.vertices += 1

        planar_rings = {}

        def planar_ring(row):
            if row not in planar_rings:
                radius = path[row][1]
                planar_rings[row] = [self.uv(a * radius, b * radius) for a, b in profile]
            return planar_rings[row]

        self.rows.append('usemtl ' + material)
        for row in range(len(path) - 1):
            planar = self.planar_uv and path[row][0] == path[row + 1][0]
            if planar:
                from_tex, to_tex = planar_ring(row), planar_ring(row + 1)
            for i in range(sides):
                a = start + row * sides
                b = (i + 1) % sides
                tex = (from_tex[i], from_tex[b], to_tex[b], to_tex[i]) if planar else None
                self.face(a+i, a+b, a+sides+b, a+sides+i, tex=tex)
        for row, reverse, cap in ((0, True, caps[0]), (len(path)-1, False, caps[1])):
            if not cap:
                continue
            self.rows.append('v ' + ' '.join(f'{n / 16:.5f}' for n in path[row][0]))
            self.vertices += 1
            ring = start + row * sides
            if self.planar_uv:
                ring_tex = planar_ring(row)
                centre_tex = self.uv(0, 0)
            for i in range(0, sides, 2):
                fan = (i, (i + 1) % sides, (i + 2) % sides)
                if reverse:
                    fan = fan[::-1]
                tex = (centre_tex, *(ring_tex[j] for j in fan)) if self.planar_uv else None
                self.face(self.vertices, *(ring + j for j in fan), tex=tex)

    def uv(self, a, b):
        self.texture_vertices += 1
        self.rows.append(f'vt {.5 + a / 16:.6f} {.5 + b / 16:.6f}')
        return self.texture_vertices

    def face(self, *vertices, tex=None):
        self.rows.append('f ' + ' '.join(f'{vertex}/{uv}' for vertex, uv in zip(vertices, tex or range(1, 5))))

    def group(self, name):
        self.rows.append('g ' + name)

    def save(self, name):
        folder = ASSETS / 'models' / FOLDER
        (folder / (name + '.obj')).write_text('\n'.join(self.rows) + '\n')
        write(folder / (name + '.json'), {'parent': 'minecraft:block/block', 'textures': SHELL,
            'loader': 'neoforge:obj', 'model': MOD + 'models/' + FOLDER + name + '.obj', 'automatic_culling': False, 'flip_v': True})


def octagonal_head(mesh, centre, radial, start, depth, radius):
    def point(distance):
        return centre(start + depth * distance)

    def section(profile, material, cap=False):
        mesh.tube([(point(distance), radius * size) for distance, size in profile],
                  radial, material, sides=8, caps=(False, cap))

    mesh.group('Main_octagonal_flange')
    section(((0, .79), (0, .88), (.07, .88)), 'cast')
    section(((.07, .88), (.15, 1), (.31, 1), (.38, .94), (.38, .63)), 'painted')
    section(((.38, .63), (.46, .60), (.46, .45)), 'satin', cap=True)
    mesh.group('Stepped_central_connector')
    mesh.tube([(point(distance), r) for distance, r in
        ((.44, 1.94), (.54, 1.94), (.61, 1.52), (.66, 1.52), (.66, 1.72), (.72, 1.72),
         (.76, 1.46), (.88, 1.46), (.88, 1.61), (.95, 1.61), (1, 1.38), (1, .85), (.92, .85))],
        radial, 'satin', caps=(False, False))
    mesh.tube([(point(.92), .85), (point(.92), .55)], radial, 'cast', caps=(False, True))
    mesh.group('Main_flange_bolts')
    for bolt in range(8):
        angle = math.tau * (bolt + .5) / 8
        a, b = .79 * radius * math.cos(angle), .79 * radius * math.sin(angle)
        mesh.tube([(radial(point(distance), a, b), r * radius) for distance, r in
            ((.36, .092), (.46, .092), (.50, .074))], radial, 'satin', sides=6, caps=(False, True))


def valve_chamber(mesh, name, azimuth, inclination, root_x):
    y, z = math.cos(azimuth), math.sin(azimuth)
    forward, outward = math.cos(inclination), math.sin(inclination)

    def centre(distance):
        offset = 2.9 + distance * outward
        return root_x + distance * forward, 8 + offset * y, 8 + offset * z

    def radial(c, a, b):
        return c[0] - a * outward, c[1] + a * forward * y - b * z, c[2] + a * forward * z + b * y

    mesh.group(name + '_cast_chamber')
    mesh.tube([(centre(d), r) for d, r in ((0, 2.05), (1.4, 2.82), (2.8, 2.92), (3.8, 2.65), (4.08, 2.48))],
              radial, 'painted', caps=(False, False))
    mesh.group(name + '_round_cover')
    mesh.tube([(centre(4.08), 2.48), (centre(4.2), 2.48)], radial, 'cast', caps=(False, False))
    mesh.tube([(centre(d), r) for d, r in ((4.2, 2.48), (4.32, 2.59), (4.67, 2.59), (4.84, 2.35),
                                           (4.84, 1.63), (4.93, 1.53))],
              radial, 'painted', caps=(False, True))
    mesh.group(name + '_cover_bolts')
    for bolt in range(6):
        angle = math.tau * bolt / 6
        a, b = 1.98 * math.cos(angle), 1.98 * math.sin(angle)
        mesh.tube([(radial(centre(4.81), a, b), .29), (radial(centre(5.15), a, b), .25)],
                  radial, 'satin', sides=6, caps=(False, True))


def industrial_cylinder():
    barrel = Mesh(planar_uv=True)
    centre = lambda x: (x, 8, 8)
    radial_x = lambda c, a, b: (c[0], c[1] + a, c[2] + b)
    profiles = ((0, 4.48, 0), (1.1, 5.12, 0), (3.1, 5.58, .25),
                (5.9, 5.66, .74), (8.55, 5.44, .68), (10, 5.23, .36),
                (11.4, 5.18, 0))
    shoulders = {x: shoulder for x, _, shoulder in profiles}

    def casting_radial(c, y, z):
        angle = math.atan2(abs(z), y)
        scale = 1 + shoulders[c[0]] * math.sin(2 * angle)**2 / math.hypot(y, z)
        return radial_x(c, y * scale, z * scale)

    barrel.group('Main_casting')
    barrel.tube([(centre(x), radius) for x, radius, _ in profiles], casting_radial, 'painted', sides=16)
    for name, azimuth, inclination, root_x in (
        ('Upper_left', -46, 61, 7.25), ('Upper_right', 46, 61, 7.25),
        ('Lower_left', -134, 64, 7.55), ('Lower_right', 134, 64, 7.55),
    ):
        valve_chamber(barrel, name, math.radians(azimuth), math.radians(inclination), root_x)
    octagonal_head(barrel, centre, radial_x, 10.8, 5.2, 6.35)
    barrel.save('industrial_cylinder')


def cylinder_ports():
    mesh = Mesh(planar_uv=True)
    mesh.group('Round_suction_and_discharge')
    mesh.tube([((8, y, 8), r) for y, r in
        ((.8, 1.3), (0, 1.3), (0, 3.05), (.45, 3.25), (1.25, 3.25),
         (2.3, 2.3), (13.7, 2.3), (14.75, 3.25), (15.55, 3.25),
         (16, 3.05), (16, 1.3), (15.2, 1.3))],
        lambda c, a, b: (c[0] + b, c[1], c[2] + a), 'satin', sides=12)
    mesh.save('cylinder')


def industrial_parts():
    radial_z = lambda c, a, b: (c[0] + a, c[1] + b, c[2])
    folder = ASSETS / 'models' / FOLDER
    (folder / 'industrial.mtl').write_text(''.join(f'newmtl {m}\nmap_Kd #{m}\n' for m in ('satin', 'painted', 'cast', 'steel')))
    industrial_cylinder()
    cylinder_ports()

    wheel = Mesh()
    wheel.tube([((8,9,z),r) for z,r in ((.5,10.7),(1.6,12),(8.5,12),(11.2,10),(11.9,9.5))], radial_z, 'painted', sides=16)
    wheel.tube([((8,9,z),r) for z,r in ((11.85,4.5),(14.5,4.5),(15.5,3.5))], radial_z, 'satin')
    wheel.save('industrial_flywheel_cover')

    motor = [box((-.5, 0, .1, 16.5, 2, 16), 'base'), box((.25, 2, 0, 15.75, 15.5, 16), 'satin'),
             box((1.25, 15.5, 0, 14.75, 18.5, 16), 'satin'), box((4, 18.5, 5, 12, 21, 13), 'painted')]
    for z in (1, 3.5, 6, 8.5, 11, 13.5):
        motor += [box((-.4, 3, z, .25, 15, z + 1), 'cooling_rib'), box((15.75, 3, z, 16.4, 15, z + 1), 'cooling_rib')]
    model('industrial_motor', motor, INDUSTRIAL)
    instruments = [box((3, 16, 9, 6, 18, 12), 'satin'), box((3.4, 18, 9.4, 5.6, 18.8, 11.6), 'cast'),
                   box((11, 16, 4, 12, 18.6, 5), 'steel'), box((10.5, 18.6, 3.5, 12.5, 20.5, 5.5), 'satin')]
    model('industrial_instruments', instruments, SHELL)


def piston_mesh():
    # Diameter 8 px. The chamfer offsets give eight straight faces at 45 degree intervals.
    chamfer = math.sqrt(2) - 1
    profile = [(1, chamfer), (chamfer, 1), (-chamfer, 1), (-1, chamfer),
               (-1, -chamfer), (-chamfer, -1), (chamfer, -1), (1, -chamfer)]
    rings = [(-2.5, 3.5), (-2, 4), (-1.15, 4), (-1, 3.75), (-.85, 4),
             (.85, 4), (1, 3.75), (1.15, 4), (2, 4), (2.5, 3.5)]
    rows = ['mtllib opposed_piston.mtl', 'usemtl steel']
    for x, radius in rings:
        rows += [f'v {x / 16:.6f} {y * radius / 16:.6f} {z * radius / 16:.6f}' for y, z in profile]
    rows += [f'v {x / 16:.6f} 0 0' for x in (rings[0][0], rings[-1][0])]
    rows += ['vt 0.25 0.25', 'vt 0.75 0.25', 'vt 0.75 0.75', 'vt 0.25 0.75']
    for ring in range(len(rings) - 1):
        for i in range(8):
            j = (i + 1) % 8
            indices = (ring*8+i+1, ring*8+j+1, (ring+1)*8+j+1, (ring+1)*8+i+1)
            rows.append('f ' + ' '.join(f'{vertex}/{uv}' for uv, vertex in enumerate(indices, 1)))
    for i in (0, 2, 4, 6):
        end = (len(rings) - 1)*8
        for indices in ((len(rings)*8 + 1, (i+2)%8 + 1, i+2, i+1),
                        (len(rings)*8 + 2, end+i+1, end+i+2, end+(i+2)%8+1)):
            rows.append('f ' + ' '.join(f'{vertex}/{uv}' for uv, vertex in enumerate(indices, 1)))
    folder = ASSETS / 'models' / FOLDER
    (folder / 'opposed_piston.obj').write_text('\n'.join(rows) + '\n')
    (folder / 'opposed_piston.mtl').write_text('newmtl steel\nmap_Kd #steel\n')
    write(folder / 'opposed_piston.json', {'parent': 'minecraft:block/block', 'textures': SHELL,
        'loader': 'neoforge:obj', 'model': MOD + 'models/' + FOLDER + 'opposed_piston.obj', 'automatic_culling': False, 'flip_v': True})


def main():
    opposed_textures()
    opposed_drive()
    frame = [box((0, 0, 0, 16, 2, 16), 'base'), box((1, 2, 1, 15, 4, 15), 'cast')]
    for x in (1, 12):
        for z in (2, 12):
            frame += [box((x, 4, z, x+3, 24, z+2), 'cast'), box((x+.6, 5, z+.25, x+2.4, 23, z+.6), 'steel')]
    for y in (4, 22):
        frame += [box((1, y, 2, 15, y+2, 4), 'steel'), box((1, y, 12, 15, y+2, 14), 'steel')]
    for x in (1, 13):
        for z in (1, 13):
            frame.append(box((x, 2, z, x+2, 3, z+2), 'brass', (6, 6, 10, 10)))
    frame += octagon(3, 5, 4, 'steel')
    frame += [box((4, 4, 4, 12, 5, 12), 'cast')]
    model('block', frame)
    variants = {}
    for face in ('floor', 'ceiling', 'wall'):
        for facing, angle in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items():
            x = 180 if face == 'ceiling' else 90 if face == 'wall' else 0
            y = (angle+180) % 360 if face == 'ceiling' else angle
            for water in ('true', 'false'):
                variants[f'opposed=false,face={face},facing={facing},waterlogged={water}'] = {'model': MOD + FOLDER + 'block', 'x': x, 'y': y}
    for facing, angle in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items():
        for window, suffix in (('false', 'closed'), ('true', 'window')):
            variants[f'opposed=true,facing={facing},window={window}'] = {'model': MOD + FOLDER + f'opposed_{suffix}', 'y': angle}
    write(ASSETS / 'blockstates/reciprocating_compressor.json', {'variants': variants})
    write(ASSETS / 'models/item/reciprocating_compressor.json', {'parent': MOD + FOLDER + 'opposed_closed'})
    (ASSETS / 'models' / FOLDER / 'item.json').unlink(missing_ok=True)
    piston = [box((5.5, -2, 4.5, 10.5, 2, 11.5), 'steel'), box((7, -17, 7, 9, -2, 9), 'steel'),
              box((4.5, -1.2, 6.5, 11.5, 1.2, 9.5), 'brass'), box((5, -1, 3.5, 11, 1, 4.5), 'cast'), box((5, -1, 11.5, 11, 1, 12.5), 'cast')]
    # Keep JSON coordinates in the legal [-16,32] interval; piston pin is y=1 px.
    for element in piston:
        element['from'][1] += 1
        element['to'][1] += 1
    model('piston', piston)
    rod = [box((7, 0, 7, 9, 24, 9), 'steel'), box((6, 0, 6, 10, 3, 10), 'brass'), box((5, 21, 5, 11, 24, 11), 'brass'),
           box((7.4, 3, 6.5, 8.6, 21, 7), 'cast'), box((4, 21.5, 6, 12, 23.5, 10), 'steel')]
    model('linkage', rod)
    crank = [box((1, 6, 6, 15, 10, 10), 'steel'), box((4, 4, 4, 6, 12, 12), 'cast'),
             box((10, 4, 4, 12, 12, 12), 'cast'), box((5, 6.5, 10.5, 11, 9.5, 13.5), 'brass')]
    def disc(x0, x1, radius, material):
        for y in range(math.floor(8-radius), math.ceil(8+radius)):
            half = round(math.sqrt(max(0, radius*radius-(y+.5-8)**2)))
            if half:
                crank.append(box((x0, y, 8-half, x1, y+1, 8+half), material))
    for x in (3.5, 11.5):
        disc(x, x+1, 6, 'cast')
        disc(x-.2, x, 4.8, 'steel')
        disc(x+1, x+1.2, 4.8, 'steel')
        for y in (5, 10):
            for z in (5, 10):
                crank += [box((x-.4, y, z, x-.15, y+1, z+1), 'brass'),
                          box((x+1.15, y, z, x+1.4, y+1, z+1), 'brass')]
    model('crank', crank)
    path = MOD + FOLDER + 'cylinder'
    write(ASSETS / 'blockstates/reciprocating_cylinder.json', {'variants': {'': {'model': path}}})
    write(ASSETS / 'models/item/reciprocating_cylinder.json', {'parent': path})
    # The original white recolours are no longer used by the compressor.
    for name in ('reciprocating_engine', 'reciprocating_linkage', 'reciprocating_cylinder'):
        (ASSETS / 'textures/block' / (name + '.png')).unlink(missing_ok=True)
    (ASSETS / 'models/block/reciprocating_cylinder.json').unlink(missing_ok=True)
    print('Generated reciprocating compressor housings, cylinders and moving models')


if __name__ == '__main__':
    main()
