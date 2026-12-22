"""Block, moving parts and assembled inventory view of the opposed compressor. Units are sixteenths."""
import json
import math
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
# Opaque RGBs sampled from Create 6.0.10's industrial_iron_block and
# industrial_iron_block_top textures (鋼材ブロック).
SHAFT_PALETTE = {(43, 43, 46), (53, 52, 56), (63, 62, 66), (68, 68, 68),
                 (73, 72, 72), (79, 79, 79), (89, 88, 88), (103, 97, 97),
                 (117, 113, 113), (129, 126, 126), (141, 139, 139), (152, 151, 151)}
parts = {}


def tank_palette():
    palette = set()
    for name in ('iron_tank.png', 'iron_tank_top.png'):
        with Image.open(TANK / name) as image:
            palette.update(pixel[:3] for pixel in image.convert('RGBA').getdata() if pixel[3] == 255)
    return palette


def textures():
    from random import Random

    iron_palette = tank_palette()

    def shades(value):
        return sorted(palette, key=lambda rgb: (sum((channel - value)**2 for channel in rgb), rgb))[:3]

    used = set()
    TEXTURES.mkdir(parents=True, exist_ok=True)
    for name, size in SIZES.items():
        palette = SHAFT_PALETTE if name == 'shaft' else iron_palette
        rng = Random(name)
        shadow, seam, dark, mid, face, light, edge, shine = {
            'panel': (94, 112, 126, 151, 173, 185, 206, 226),
            'barrel': (98, 119, 134, 160, 181, 192, 210, 229),
            'cap': (92, 125, 141, 155, 177, 190, 203, 225),
            'lid': (96, 115, 132, 157, 175, 187, 208, 227),
            'frame': (94, 112, 126, 153, 170, 177, 185, 206),
            'steel': (98, 120, 142, 162, 182, 190, 205, 213),
            'band': (100, 125, 150, 175, 184, 193, 207, 228),
            'shaft': (43, 53, 68, 89, 103, 117, 129, 152),
        }[name]
        tones = Image.new('L', size, mid)
        draw = ImageDraw.Draw(tones)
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
            # Short horizontal machining marks and a shallow nick near the lower edge.
            for y in range(4, h-4):
                x = rng.randint(3, w-5)
                draw.line((x, y, min(x+rng.randint(1, 3), w-4), y), fill=mid+15)
            draw.line((3, h-4, 4, h-4), fill=mid-14)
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
                    'shaft': (edge, shine, face, dark)}[name]
            for y in range(h):
                tone = ramp[min(y, 3)]
                draw.line((0, y, w-1, y), fill=tone)
                # Interrupted, lengthwise highlights also reach the narrow rod UVs.
                for x in range(rng.randint(1, 3), w-1, 6):
                    draw.line((x, y, min(x+rng.randint(1, 3), w-2), y),
                              fill=tone+rng.choice((-13, 13)))
            draw.line((0, 1, 0, h-1), fill=ramp[1])
            draw.line((w-1, 1, w-1, h-1), fill=ramp[3])

        # Neighboring texels share a shade choice in short, staggered brush strokes.
        colors_by_tone = {tone: shades(tone) for tone in set(tones.getdata())}
        image = Image.new('RGB', size)
        for y in range(size[1]):
            x = 0
            while x < size[0]:
                length = rng.randint(1, 3)
                offset = rng.choice((-11, -6, 0, 0, 6, 11))
                variation = rng.randrange(3)
                for px in range(x, min(x+length, size[0])):
                    tone = tones.getpixel((px, y)) + offset
                    if tone not in colors_by_tone:
                        colors_by_tone[tone] = shades(tone)
                    image.putpixel((px, y), colors_by_tone[tone][variation])
                x += length
        colors = set(image.getdata())
        assert colors <= palette
        if name != 'shaft':
            used.update(colors)
        image.save(TEXTURES / (name + '.png'))
        print(f'{name}.png: {size[0]}x{size[1]}, {len(colors)} colors')
    print(f'Iron tank opaque casing palette: {len(iron_palette)} colors; used: {len(used)}')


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
    # The crosshead reaches x=9.5 in the guide block at full outward stroke.
    # A constant octagonal bore surrounds the square 3px piston rod.
    sleeve = []
    bore = 2.3
    for start, end, radius, material in ((10, 11, 3.25, 'band'),
                                          (11, 14.5, 2.75, 'steel'),
                                          (14.5, 16, 3.5, 'frame')):
        half = radius * math.tan(math.pi / 8)
        for sign in (-1, 1):
            low, high = sorted((8 + sign * bore, 8 + sign * radius))
            sleeve.append(box((start, low, 8-half), (end, high, 8+half), material,
                              north=None, south=None))
            sleeve.append(box((start, 8-half, low), (end, 8+half, high), material,
                              up=None, down=None))
            for angle in (-45, 45):
                # Recess the diagonal end faces slightly to avoid coplanar rim overlaps.
                wall = box((start+.01, low, 8-half), (end-.01, high, 8+half), material,
                           north=None, south=None)
                wall['rotation'] = {'origin': [8, 8, 8], 'axis': 'x', 'angle': angle, 'rescale': False}
                sleeve.append(wall)
    save('opposed_guide', sleeve)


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
            if 'rotation' in source:
                x, y, z = source['rotation']['origin']
                e['rotation'] = dict(source['rotation'], origin=[
                    round(8 + .55 * a, 4) for a in (sign * (x + offset - 8), y - 8, z - 8)])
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
