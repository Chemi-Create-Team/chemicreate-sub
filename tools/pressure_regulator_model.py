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
            if x >= 8 and y < 8:
                arrow = ['        ', '    #   ', '    ##  ', ' ###### ', '    ##  ', '    #   ', '        ', '        ']
                value = palette[3 if arrow[y][x-8] == '#' else 0]
                shade = rng.randint(-6,6)
            elif y < 12:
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


def save(name, elements):
    model = {'parent': 'minecraft:block/block', 'textures': {'particle': TEX, 'metal': TEX}, 'elements': elements}
    if any(e.get('name') == 'Pipe' for e in elements):
        model['textures']['pipe'] = 'create_kombinat:block/transport/stainless_steel_pipes'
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
    pipe = [e for e in smart['elements'] if e.get('name') in ('Pipe', 'RimLeft', 'RimRight')]
    assert len(pipe) == 3
    housing = box(body, [4.75, 4.8, 4.75], [11.25, 10, 11.25], 0)
    housing['faces']['east']['uv'] = [8, 0, 16, 8]
    housing['faces']['west']['uv'] = [16, 0, 8, 8]
    for z in (6.35, 9.65):
        round_part(body, 4.05, 4.81, 1.35, 2, z=z)
        round_part(body, 3.55, 4.07, .96, 4, z=z)
    round_part(body, 9.67, 10.17, 4.15, 2)
    round_part(stem, 9.81, 10.71, 4.12, 8)
    round_part(body, 10.58, 11.12, 4.9, 1)
    for x,z in [(4.25,8),(11.75,8),(8,4.25),(8,11.75),(5.3,5.3),(10.7,5.3),(5.3,10.7),(10.7,10.7)]:
        box(body,[x-.4,11.12,z-.4],[x+.4,11.46,z+.4],6)
    round_part(body, 11.12, 11.62, 2.9, 0)
    round_part(body, 11.62, 13.6, 1.94, 0)
    round_part(body, 12, 13, 1.98, 7)
    round_part(body, 13.6, 14, 1.6, 1)
    round_part(body, 14, 14.25, .99, 9)
    round_part(body, 14.25, 14.7, .81, 4)
    box(screw, [7.64, 13.9, 7.64], [8.36, 15.5, 8.36], 10)
    for y in [14.75,15,15.25]:
        box(screw, [7.54,y,7.54], [8.46,y+.12,8.46], 4)
    round_part(screw, 15.46, 16, .83, 4)
    box(screw, [7.35,16,7.92],[8.65,16.03,8.08], 2)
    # Lift the bonnet clear of the wider stainless pipe and wrap the casting around it.
    for part in body + stem + screw:
        for key in ('from', 'to'):
            point = part[key]
            if part is housing:
                point[0] = 3.5 if key == 'from' else 12.5
                point[1] = 3.75 if key == 'from' else 12.5
            elif point[1] > 9:
                point[1] = round(12.08 + (point[1] - 9.67) * .615, 4)
            else:
                point[1] -= 1.04
    body.extend(pipe)
    save('block/pressure/pressure_reducing_valve', body)
    save('block/pressure/regulator_screw', screw)
    save('block/pressure/regulator_stem', stem)
    save('item/pressure_reducing_valve', body + screw + stem)


if __name__ == '__main__':
    generate()
