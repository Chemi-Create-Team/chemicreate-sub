"""Block, moving parts and assembled inventory view of the opposed compressor. Units are sixteenths."""
import json
from pathlib import Path

MODELS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/models'
PARTS = MODELS / 'block/reciprocating_compressor'
MATERIALS = {
    'frame': 'andesite_block', 'steel': 'industrial_iron_block', 'dark': 'railway_casing',
    'wood': 'brass_casing', 'gold': 'brass_block', 'socket': 'brass_gearbox',
    'casing': 'copper_casing', 'copper': 'engine', 'particle': 'brass_casing'
}
parts = {}


def box(start, end, material, **overrides):
    x, y, z = [b-a for a, b in zip(start, end)]
    assert min(x, y, z) > 0
    faces = {}
    for side, w, h in [('north', x, y), ('south', x, y), ('east', z, y), ('west', z, y), ('up', x, z), ('down', x, z)]:
        key = overrides.get(side, material)
        if key is None:
            continue
        if key == 'copper':
            # The solid copper plate on the engine atlas is 14 pixels square.
            uv = [1, 9, 1 + min(w, 12)/2, 9 + min(h, 12)/2]
        elif key in ('wood', 'socket', 'casing'):
            uv = [0, 0, 16, 16]
        elif key == 'dark':
            uv = [3, 3, 13, 13]
        else:
            uv = [0, 0, min(w, 16), min(h, 16)]
        faces[side] = {'texture': '#' + key, 'uv': uv}
    return {'from': list(start), 'to': list(end), 'faces': faces}


def save(name, elements, display=None):
    parts[name] = elements
    path = PARTS / (name + '.json') if not display else MODELS / 'item/reciprocating_compressor.json'
    keys = {'particle'} | {f['texture'][1:] for e in elements for f in e['faces'].values()}
    textures = {k: 'create:block/' + v for k, v in MATERIALS.items() if k in keys}
    for e in elements:
        assert all(-16 <= v <= 32 for k in ('from', 'to') for v in e[k])
    lines = ['{', '  "parent": "minecraft:block/block",', '  "textures": ' + json.dumps(textures) + ',']
    if display:
        lines.append('  "display": ' + json.dumps(display) + ',')
    lines += ['  "elements": [', ',\n'.join('    ' + json.dumps(e) for e in elements), '  ]', '}']
    path.write_text('\n'.join(lines) + '\n')


def housing():
    # Front bearing plate sits behind the wheel, leaving the sides open to the connecting rods.
    e = [box((0, 0, 0), (16, 2, 16), 'steel'),
         box((0, 2, 2), (16, 14, 3), 'gold', north='wood'),
         box((0, 2, 14), (16, 14, 16), 'gold', south='socket')]
    for x in (0, 14):
        e += [box((x, 2, 0), (x+2, 14, 2), 'gold'),
              box((x, 2, 12), (x+2, 14, 14), 'gold'),
              box((x, 14, 0), (x+2, 16, 16), 'gold')]
    for z in (0, 14):
        e.append(box((2, 14, z), (14, 16, z+2), 'gold'))
    for x in (0, 13):
        for z in (0, 13):
            e.append(box((x, 0, z), (x+3, 2.5, z+3), 'frame'))
    save('opposed_window', e)
    save('opposed_closed', e + [box((2, 14, 2), (14, 15.75, 14), 'steel', up='wood'),
                               box((6, 15.75, 2), (10, 16, 3), 'steel')])


def cylinder():
    # Fixed suction and discharge collars, centered over the pipe grid.
    ports = []
    for y in (0, 13):
        ports += [box((5, y, 5), (11, y+3, 11), 'steel'),
                  box((4, y+1, 4), (12, y+2, 12), 'copper')]
    save('cylinder', ports)
    e = [box((1, 3, 3), (15, 13, 13), 'steel', north='casing', south='casing'),
         box((0, 4, 4), (1, 12, 12), 'gold', west='socket'),
         box((15, 3, 3), (16, 13, 13), 'frame', east='casing'),
         box((1, 2, 2), (3, 14, 14), 'frame'),
         box((13, 2, 2), (15, 14, 14), 'frame')]
    for x in (3, 11):
        e += [box((x, 2, 2), (x+2, 14, 14), 'copper'),
              box((x-1, 0, 3), (x+3, 2, 13), 'steel')]
        for z in (1.65, 13.95):
            e.append(box((x+.5, 7, z), (x+1.5, 9, z+.4), 'gold'))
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
             box((4.5, 7, 5), (6.5, 9, 8), 'gold'),
             box((9.5, 7, 8), (11.5, 9, 11), 'gold'),
             box((3, 7, .5), (13, 9, 1.5), 'steel'),
             box((7, 3, .5), (9, 13, 1.5), 'steel'),
             box((6, 6, .25), (10, 10, 2), 'gold'),
             box((7, 7, 0), (9, 9, .25), 'copper')]
    for x, y, w, h in [(6,2.5,4,1.5),(6,12,4,1.5),(2.5,6,1.5,4),(12,6,1.5,4)]:
        crank.append(box((x,y,.35), (x+w,y+h,1.75), 'gold'))
    for x in (3.5, 10):
        for y in (3.5, 10):
            crank.append(box((x,y,.375), (x+2.5,y+2.5,1.725), 'gold'))
    save('opposed_crank', crank)
    save('opposed_rod', [box((0,-1,-.875), (12,1,.875), 'frame'),
                         box((-1.5,-1.5,-1), (1.5,1.5,1), 'gold')])
    save('opposed_crosshead', [box((-2,-3,-3), (2,2,3), 'gold'),
                               box((-1.5,-1.5,-3.5), (1.5,1.5,3.5), 'steel'),
                               box((2,-2,-2), (3,2,2), 'copper')])
    save('opposed_piston_rod', [box((3,-1.5,-1.5), (20,1.5,1.5), 'frame')])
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
    housing()
    cylinder()
    movement()
    inventory()
