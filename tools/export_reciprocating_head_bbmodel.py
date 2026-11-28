"""Export the baked and assembled cylinder meshes as an editable Blockbench project."""
import json
from argparse import ArgumentParser
from base64 import b64encode
from pathlib import Path
from uuid import NAMESPACE_URL, uuid5

from generate_reciprocating_compressor import ASSETS, FOLDER


def read_parts(path, materials):
    positions, uvs = [], []
    part = None
    for line in path.read_text().splitlines():
        tag, *args = line.split()
        if tag == 'g':
            if part:
                yield part
            name = args[0]
            part = {'name': name, 'type': 'mesh', 'origin': [0, 0, 0],
                    'uuid': str(uuid5(NAMESPACE_URL, 'chemicreate:cylinder/' + name)),
                    'vertices': {}, 'faces': {}}
            keys = {}
        elif tag == 'v':
            x, y, z = [float(n) * 16 for n in args]
            positions.append(tuple(round(v, 5) for v in (z - 8, y, 8 - x)))
        elif tag == 'vt':
            u, v = map(float, args)
            uvs.append([round(u * 16, 5), round((1 - v) * 16, 5)])
        elif tag == 'usemtl':
            material = materials.index(args[0])
        elif tag == 'f':
            vertices, face_uvs = [], {}
            for token in args:
                vertex, uv = map(int, token.split('/'))
                position = positions[vertex - 1]
                if position not in keys:
                    key = f'v{len(keys):04x}'
                    keys[position] = key
                    part['vertices'][key] = position
                key = keys[position]
                vertices.append(key)
                face_uvs[key] = uvs[uv - 1]
            part['faces'][f'f{len(part["faces"]):04x}'] = {
                'vertices': vertices, 'uv': face_uvs, 'texture': material,
            }
    if part:
        yield part


def export(path):
    materials = ('painted', 'satin', 'cast')
    folder = ASSETS / 'models' / FOLDER
    parts = [*read_parts(folder / 'industrial_cylinder.obj', materials),
             *read_parts(folder / 'cylinder.obj', materials)]
    textures = []
    for index, material in enumerate(materials):
        texture = ASSETS / 'textures/block/gas_compressor' / (material + '.png')
        source = b64encode(texture.read_bytes()).decode('ascii')
        textures.append({'name': texture.name, 'id': str(index), 'internal': True,
                         'uuid': str(uuid5(NAMESPACE_URL, 'chemicreate:cylinder/texture/' + material)),
                         'source': 'data:image/png;base64,' + source, 'uv_width': 16, 'uv_height': 16})
    project = {'meta': {'format_version': '5.0', 'model_format': 'free', 'box_uv': False},
               'name': 'Reciprocating compressor head', 'resolution': {'width': 16, 'height': 16},
               'elements': parts, 'outliner': [part['uuid'] for part in parts], 'textures': textures}
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(project, separators=(',', ':')) + '\n', encoding='utf-8')


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    export(parser.parse_args().output)
