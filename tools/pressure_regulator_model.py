"""Generate the reducer's fixed casting, adjusting screw, valve stem and inventory model."""
import json
import random
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
TEX = 'create_kombinat:block/pressure/regulator'
SIDES = ('west', 'east', 'north', 'south', 'up', 'down')


def texture():
    rng = random.Random(59)
    palette = [(197, 142, 82), (229, 179, 111), (149, 94, 55), (89, 57, 40),
               (216, 160, 52), (251, 206, 95), (152, 154, 150), (221, 219, 198),
               (58, 51, 48), (99, 102, 98), (178, 111, 35), (247, 211, 156)]
    rows = []
    for y in range(16):
        row = bytearray([0])
        for x in range(16):
            if y < 12:
                value = palette[y]
                shade = rng.choice((-9, -5, -3, 0, 2, 4, 7))
            else:
                value = palette[0]
                shade = 0
            row.extend(max(0, min(255, n+shade)) for n in value)
        rows.append(row)

    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind+data))

    raw = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>2I5B', 16, 16, 8, 2, 0, 0, 0))
    (ROOT/'textures/block/pressure/regulator.png').write_bytes(raw + chunk(b'IDAT', zlib.compress(b''.join(rows))) + chunk(b'IEND', b''))


def save(name, elements, textures=None):
    model = {'parent': 'minecraft:block/block', 'textures': {'particle': TEX, 'metal': TEX}, 'elements': elements}
    if textures:
        model['textures'].update(textures)
    (ROOT/f'models/{name}.json').write_text(json.dumps(model, separators=(',', ':'))+'\n')


def box(parts, a, b, colour, angle=0, axis='y', origin=(8, 8, 8)):
    faces = {}
    for side in SIDES:
        row = {0: 1, 1: 11, 4: 5, 6: 7}.get(colour, colour) if side == 'up' else colour
        if side == 'down' and colour in (0, 1, 4):
            row = 2
        faces[side] = {'texture': '#metal', 'uv': [0, row, min(8, max(1, round(b[2 if side in ('east','west') else 0]-a[2 if side in ('east','west') else 0]))), row+1]}
    e = {'from': a, 'to': b, 'faces': faces}
    if angle:
        e['rotation'] = {'origin': origin, 'axis': axis, 'angle': angle}
    parts.append(e)
    return e


def round_part(parts, y, top, r, colour, x=8, z=8):
    for i, (rx, rz, angle) in enumerate(((r, .415*r, 0), (.415*r, r, 0), (r, .415*r, 45), (.415*r, r, 45))):
        box(parts, [x-rx, y+i*.005, z-rz], [x+rx, top-i*.005, z+rz], colour, angle, 'y', (x, y, z))


def generate():
    texture()
    body, screw, stem = [], [], []
    smart = json.loads((ROOT/'models/block/instrument/smart_control_pipe_parts_z.json').read_text())
    names = ('Pipe', 'RimLeft', 'RimRight', 'Body', 'BodyBottom', 'FlangeLeft', 'FlangeRight')
    body.extend(e for e in smart['elements'] if e.get('name') in names)
    assert len(body) == len(names)
    textures = {f['texture'][1:]: smart['textures'][f['texture'][1:]] for e in body for f in e['faces'].values()}
    box(body, [5,12.5,5], [11,13.55,11], 2)
    box(stem, [5.35,13,5.35], [10.65,14.55,10.65], 9)
    round_part(body, 14, 17.7, 3.3, 0)
    round_part(body, 15, 16.5, 3.36, 7)
    round_part(body, 17.7, 18.45, 2.72, 1)
    round_part(body, 18.45, 19, 1.85, 9)
    round_part(body, 19, 19.65, 1.52, 4)
    box(screw, [7.35,19,7.35], [8.65,21.2,8.65], 10)
    for y in (19.8, 20.2, 20.6):
        box(screw, [7.2,y,7.2], [8.8,y+.16,8.8], 4)
    box(screw, [6.45,21,6.45], [9.55,22,9.55], 4)
    box(screw, [6.6,22,7.8], [9.4,22.04,8.2], 3)
    save('block/pressure/pressure_reducing_valve', body, textures)
    save('block/pressure/regulator_screw', screw)
    save('block/pressure/regulator_stem', stem)
    save('item/pressure_reducing_valve', body + screw + stem, textures)


if __name__ == '__main__':
    generate()
