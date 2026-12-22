"""Block, moving parts and assembled inventory view of the opposed compressor. Units are sixteenths."""
import json
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
MODELS = ASSETS / 'models'
PARTS = MODELS / 'block/reciprocating_compressor'
TEXTURES = ASSETS / 'textures/block/reciprocating_compressor'
TANK = ASSETS / 'textures/block/tank'
SIZES = {'frame': (16, 16), 'steel': (16, 16), 'band': (16, 16),
         'panel': (16, 16), 'barrel': (16, 16), 'cap': (16, 16),
         'lid': (16, 16), 'shaft': (32, 16)}
parts = {}


def tank_palette():
    palette = set()
    for name in ('iron_tank.png', 'iron_tank_top.png'):
        with Image.open(TANK / name) as image:
            palette.update(pixel[:3] for pixel in image.convert('RGBA').getdata() if pixel[3] == 255)
    return palette


def textures():
    palette = tank_palette()
    # Select exact neutral iron shades from the opaque exterior casing pixels.
    def shade(value):
        return min(palette, key=lambda rgb: (sum((channel - value)**2 for channel in rgb), rgb))

    shadow, seam, dark, mid, face, light, edge, shine = [
        shade(value) for value in (92, 115, 134, 153, 173, 191, 207, 227)
    ]
    used = set()
    TEXTURES.mkdir(parents=True, exist_ok=True)
    for name, size in SIZES.items():
        image = Image.new('RGB', size, mid)
        draw = ImageDraw.Draw(image)
        if name in ('panel', 'barrel', 'cap', 'lid'):
            w, h = {'panel': (16, 12), 'barrel': (14, 10),
                    'cap': (10, 10), 'lid': (12, 12)}[name]
            draw.rectangle((0, 0, w-1, h-1), fill=seam)
            draw.rectangle((0, 0, w-2, h-2), fill=face)
            draw.line((0, h-2, 0, 0, w-2, 0), fill=edge)
            draw.rectangle((2, 2, w-3, h-3), fill=dark)
            draw.line((2, h-3, 2, 2, w-3, 2), fill=shadow)
            draw.line((3, h-3, w-3, h-3, w-3, 3), fill=light)
            draw.rectangle((3, 3, w-4, h-4), fill=mid)
            draw.line((4, 3, w-5, 3), fill=face)
            if name == 'panel':
                draw.line((4, 7, 11, 7), fill=seam)
                draw.line((4, 8, 11, 8), fill=face)
            for x in (1, w-2):
                for y in (1, h-2):
                    draw.point((x, y), fill=shine if y == 1 else shadow)
        else:
            w, h = size
            ramp = {'frame': (face, mid, dark, seam),
                    'steel': (edge, face, mid, dark),
                    'band': (shine, edge, light, mid),
                    'shaft': (edge, light, face, dark)}[name]
            for y in range(h):
                draw.line((0, y, w-1, y), fill=ramp[min(y, 3)])
            draw.line((0, 0, w-1, 0), fill=ramp[0])
            draw.line((0, 1, 0, h-1), fill=ramp[1])
            draw.line((w-1, 1, w-1, h-1), fill=ramp[3])
        colors = set(image.getdata())
        assert colors <= palette
        used.update(colors)
        image.save(TEXTURES / (name + '.png'))
        print(f'{name}.png: {size[0]}x{size[1]}, {len(colors)} colors')
    print(f'Iron tank opaque casing palette: {len(palette)} colors; used: {len(used)}')


def box(start, end, material, **overrides):
    x, y, z = [b-a for a, b in zip(start, end)]
    assert min(x, y, z) > 0
    faces = {}
    for side, w, h in [('north', x, y), ('south', x, y), ('east', z, y), ('west', z, y), ('up', x, z), ('down', x, z)]:
        key = overrides.get(side, material)
        if key is None:
            continue
        tw, th = SIZES[key]
        assert w <= tw and h <= th, (key, w, h)
        uv = [0, 0, 16 * w / tw, 16 * h / th]
        faces[side] = {'texture': '#' + key, 'uv': uv}
    return {'from': list(start), 'to': list(end), 'faces': faces}


def save(name, elements, display=None):
    parts[name] = elements
    path = PARTS / (name + '.json') if not display else MODELS / 'item/reciprocating_compressor.json'
    keys = {'particle'} | {f['texture'][1:] for e in elements for f in e['faces'].values()}
    textures = {k: 'create_kombinat:block/reciprocating_compressor/' + ('frame' if k == 'particle' else k)
                for k in sorted(keys)}
    for e in elements:
        assert all(-16 <= v <= 32 for k in ('from', 'to') for v in e[k])
    lines = ['{', '  "parent": "minecraft:block/block",', '  "textures": ' + json.dumps(textures) + ',']
    if display:
        lines.append('  "display": ' + json.dumps(display) + ',')
    lines += ['  "elements": [', ',\n'.join('    ' + json.dumps(e) for e in elements), '  ]', '}']
    path.write_text('\n'.join(lines) + '\n')


def housing():
    # Recessed front cover leaves the sides open to the connecting rods.
    e = [box((0, 0, 0), (16, 2, 16), 'steel'),
         box((0, 2, 2), (16, 14, 3), 'steel', north='panel'),
         box((0, 2, 14), (16, 14, 16), 'steel', south='panel')]
    for x in (0, 14):
        e += [box((x, 2, 0), (x+2, 14, 2), 'band'),
              box((x, 2, 12), (x+2, 14, 14), 'band'),
              box((x, 14, 0), (x+2, 16, 16), 'band')]
    for z in (0, 14):
        e.append(box((2, 14, z), (14, 16, z+2), 'band'))
    for x in (0, 13):
        for z in (0, 13):
            e.append(box((x, 0, z), (x+3, 2.5, z+3), 'frame'))
    save('opposed_window', e)
    save('opposed_closed', e + [box((2, 14, 2), (14, 15.75, 14), 'steel', up='lid'),
                               box((6, 15.75, 2), (10, 16, 3), 'steel')])


def cylinder():
    # Fixed suction and discharge collars, centered over the pipe grid.
    ports = []
    for y in (0, 13):
        ports += [box((5, y, 5), (11, y+3, 11), 'steel'),
                  box((4, y+1, 4), (12, y+2, 12), 'band')]
    save('cylinder', ports)
    e = [box((1, 3, 3), (15, 13, 13), 'steel', north='barrel', south='barrel'),
         box((0, 4, 4), (1, 12, 12), 'band', west='steel'),
         box((15, 3, 3), (16, 13, 13), 'frame', east='cap'),
         box((1, 2, 2), (3, 14, 14), 'frame'),
         box((13, 2, 2), (15, 14, 14), 'frame')]
    for x in (3, 11):
        e += [box((x, 2, 2), (x+2, 14, 14), 'band'),
              box((x-1, 0, 3), (x+3, 2, 13), 'steel')]
        for z in (1.65, 13.95):
            e.append(box((x+.5, 7, z), (x+1.5, 9, z+.4), 'band'))
    save('industrial_cylinder', e)
    # Symmetric ways, below the moving rod. Bearings sit on the crosshead, not on the ways.
    save('opposed_guide', [box((0, 0, 3), (16, 2, 13), 'steel'),
                           box((0, 2, 4), (16, 4, 12), 'frame'),
                           box((0, 4, 4), (16, 5, 6), 'steel'),
                           box((0, 4, 10), (16, 5, 12), 'steel')])


def movement():
    # Axle is Z. All rotating geometry stays within a radius of six pixels.
    crank = [box((4, 6, 4), (12, 10, 5), 'steel'),
             box((4, 6, 11), (12, 10, 12), 'steel'),
             box((4.5, 7, 5), (6.5, 9, 8), 'band'),
             box((9.5, 7, 8), (11.5, 9, 11), 'band')]
    save('opposed_crank', crank)
    save('opposed_rod', [box((0,-1,-.875), (12,1,.875), 'frame'),
                         box((-1.5,-1.5,-1), (1.5,1.5,1), 'band')])
    save('opposed_crosshead', [box((-2,-3,-3), (2,2,3), 'band'),
                               box((-1.5,-1.5,-3.5), (1.5,1.5,3.5), 'steel'),
                               box((2,-2,-2), (3,2,2), 'band')])
    save('opposed_piston_rod', [box((3,-1.5,-1.5), (20,1.5,1.5), 'shaft')])
    save('opposed_piston', [box((-1,-4,-4), (1,4,4), 'steel')])


def inventory():
    elements = []

    def add(part, offset=0, sign=1, moving=False):
        for source in parts[part]:
            e = dict(source)
            for key in ('from', 'to'):
                x, y, z = source[key]
                if moving:
                    y += 8
                    z += 8
                e[key] = [round(8 + .55 * a, 4) for a in (sign * (x + offset - 8), y - 8, z - 8)]
            if sign < 0:
                e['from'][0], e['to'][0] = e['to'][0], e['from'][0]
                e['faces'] = {dict(east='west', west='east').get(face,face): f for face,f in e['faces'].items()}
            elements.append(e)

    add('opposed_closed')
    add('opposed_crank')
    for sign in (-1, 1):
        add('cylinder', 32, sign)
        add('industrial_cylinder', 32, sign)
        add('opposed_guide', 16, sign)
        add('opposed_rod', 8, sign, True)
        add('opposed_crosshead', 20, sign, True)
        add('opposed_piston_rod', 20, sign, True)
    save('item', elements, {
        'gui': {'rotation': [26, 215, 22], 'scale': [.39]*3},
        'ground': {'translation': [0, 3, 0], 'scale': [.25]*3},
        'fixed': {'scale': [.32]*3},
        'firstperson_righthand': {'rotation': [0, 135, 0], 'scale': [.29]*3},
        'thirdperson_righthand': {'rotation': [65, 45, 0], 'translation': [0, 2.5, 0], 'scale': [.25]*3}
    })


if __name__ == '__main__':
    textures()
    housing()
    cylinder()
    movement()
    inventory()
