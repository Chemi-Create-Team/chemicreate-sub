"""Assemble inventory models of one base layer of each wet cooling tower."""
import argparse
import json
from pathlib import Path


ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
PARTS = ASSETS / 'models/block/cooler_radiator'
HORIZONTAL = ('south', 'west', 'north', 'east')
SCALE = .32 * 46 / 48


def turn(point, quarter):
    x, y, z = point
    for _ in range(quarter):
        x, z = 16 - z, x
    return [x, y, z]


def item_model(open_tower):
    textures = {'particle': 'create_kombinat:block/fin_fan/wet_end_sheet'}
    elements = []

    def add(name, cell=(0, 0, 0), quarter=0):
        model = json.loads((PARTS / (name + '.json')).read_text())
        cx, cy, cz = cell

        def position(point):
            x, y, z = turn(point, quarter)
            return [8 + (x + 16 * cx - 8) * SCALE,
                    8 + (y + 16 * cy - 8) * SCALE,
                    8 + (z + 16 * cz - 8) * SCALE]

        for element in model['elements']:
            a, b = position(element['from']), position(element['to'])
            element['from'] = [round(min(u, v), 6) for u, v in zip(a, b)]
            element['to'] = [round(max(u, v), 6) for u, v in zip(a, b)]
            if 'rotation' in element:
                rotation = element['rotation']
                rotation['origin'] = [round(v, 6) for v in position(rotation['origin'])]
                if rotation['axis'] != 'y':
                    axis = (('x', 1), ('z', 1), ('x', -1), ('z', -1))
                    index = 0 if rotation['axis'] == 'x' else 1
                    # Positive Y turns local +X to +Z in the blockstate convention.
                    direction, sign = axis[(index + quarter) % 4]
                    rotation['axis'] = direction
                    rotation['angle'] *= sign

            faces = {}
            for side, face in element['faces'].items():
                face.pop('cullface', None)
                if side in HORIZONTAL:
                    side = HORIZONTAL[(HORIZONTAL.index(side) + quarter) % 4]
                elif quarter:
                    face['rotation'] = (quarter * (90 if side == 'up' else -90)) % 360
                texture = model['textures'][face['texture'][1:]]
                if texture.endswith('/wet_end_sheet') and side in ('north', 'south'):
                    # Reproduce the 3×3 connected panel, including its reversed inside face.
                    column = cx + 1 if side == 'south' else 1 - cx
                    row = 2 - cy
                    texture += '_connected'
                    u1, v1, u2, v2 = face['uv']
                    face['uv'] = [(u1 + 16 * column) / 3, (v1 + 16 * row) / 3,
                                  (u2 + 16 * column) / 3, (v2 + 16 * row) / 3]
                key = texture.split('/')[-1]
                textures[key] = texture
                face['texture'] = '#' + key
                faces[side] = face
            element['faces'] = faces
            elements.append(element)

    for x in range(-1, 2):
        for z in range(-1, 2):
            add('formed_drive' if x == z == 0 else 'sump_floor', (x, 0, z))
            for quarter, exposed in enumerate((z == 1, x == -1, z == -1, x == 1)):
                if not exposed:
                    continue
                add('intake_base', (x, 0, z), quarter)
                add('end_sill' if quarter % 2 == 0 else 'intake_sill', (x, 0, z), quarter)

    add('open_sump' if open_tower else 'sump_riser')
    add('central_port', (0, 0, -1), 2)
    if not open_tower:
        add('water_port', (0, 0, 1))

    return {
        'parent': 'minecraft:block/block',
        'render_type': 'minecraft:cutout',
        'ambientocclusion': False,
        'textures': textures,
        'elements': elements,
        'display': {
            'gui': {'rotation': [30, 45, 0], 'scale': [.70, .70, .70]},
            'ground': {'translation': [0, 3, 0], 'scale': [.25, .25, .25]},
            'fixed': {'scale': [.5, .5, .5]},
            'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [.4, .4, .4]},
            'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [.35, .35, .35]},
        },
    }


def serialize(model):
    # Keep each element on one line.
    elements = model.pop('elements')
    header = json.dumps(model, indent=2)
    return header[:-2] + ',\n  "elements": [\n' + ',\n'.join(
        '    ' + json.dumps(element, separators=(',', ':')) for element in elements
    ) + '\n  ]\n}\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='verify the generated item models')
    args = parser.parse_args()
    for name, open_tower in (('closed_cooling_tower_layer', False), ('open_cooling_tower_layer', True)):
        path = ASSETS / 'models/item' / (name + '.json')
        generated = serialize(item_model(open_tower))
        if args.check:
            if path.read_text() != generated:
                raise SystemExit(f'{path.name} is stale')
        else:
            path.write_text(generated)
        print(f'{name}: {len(json.loads(generated)["elements"])} elements')


if __name__ == '__main__':
    main()
