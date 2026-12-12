#!/usr/bin/env python3
"""The iron tank's models: Create's fluid tank models with 2 px walls like the stainless tank, the walls' inward faces wearing the
stainless tank's side. Reads the models from the Create jar given as the first argument. Run from the repository root."""
import json
import sys
import zipfile
from pathlib import Path

A = Path('src/main/resources/assets/create_refinery_n_reactors')
NS = 'create_refinery_n_reactors:block/tank/'
TEXTURES = {'0': NS + 'iron_tank_top', '1': NS + 'iron_tank', '3': NS + 'iron_tank_window', '4': NS + 'iron_tank_inner',
            '5': NS + 'iron_tank_window_single', 's': NS + 'ammonia_separator', 'particle': NS + 'iron_tank'}
# Wall planes 1 px in from the sides move to 2 px; the glass, just inside the old wall, sits in the middle of the new one.
MOVE = {1: 2, 15: 14, 0.95: 1, 15.05: 15}
INWARD = {('south', 2), ('north', 14), ('east', 2), ('west', 14)}  # (face, plane) of a wall face looking into the tank
AXIS = {'north': (2, 0), 'south': (2, 1), 'east': (0, 1), 'west': (0, 0)}


def thicken(span):
    """A face across a 1 px wall's thickness covers 2 px of the sheet, from the same edge."""
    lo, hi = span
    if abs(hi - lo) != 1: return span
    return (14, 16) if min(lo, hi) == 15 else (0, 2) if min(lo, hi) == 0 else span


def convert(model):
    elements = []
    for e in model['elements']:
        lo, hi = list(e['from']), list(e['to'])
        for v in (lo, hi):
            for i in (0, 2): v[i] = MOVE.get(v[i], v[i])
        faces = {}
        for side, face in e['faces'].items():
            face = dict(face)
            if 'uv' in face:
                u0, v0, u1, v1 = face['uv']
                (u0, u1), (v0, v1) = thicken((u0, u1)), thicken((v0, v1))
                face['uv'] = [u0, v0, u1, v1]
            if side in AXIS and face['texture'] == '#1':
                axis, end = AXIS[side]
                if (side, (lo, hi)[end][axis]) in INWARD: face['texture'] = '#s'
            faces[side] = face
        out = {'from': lo, 'to': hi, 'faces': faces}
        if 'rotation' in e: out['rotation'] = e['rotation']
        elements.append(out)
    return {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout_mipped', 'textures': TEXTURES, 'elements': elements}


def main(jar):
    folder = A / 'models/block/iron_tank'
    with zipfile.ZipFile(jar) as z:
        for name in z.namelist():
            if name.startswith('assets/create/models/block/fluid_tank/block') and name.endswith('.json'):
                model = convert(json.loads(z.read(name)))
                (folder / Path(name).name).write_text(json.dumps(model, indent=2) + '\n')


if __name__ == '__main__':
    main(sys.argv[1])
