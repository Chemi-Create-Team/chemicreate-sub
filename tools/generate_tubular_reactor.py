"""The tubular reactor (PFR): the fluid heat exchanger's model and texture, modified.

It stands upright. The exchanger's end face (a tube sheet with open tubes) shows the tubes packed with catalyst pellets, a coolant ring belt runs round the
middle of each block and a thermowell sticks out of the top, for the thermocouple that watches the hot spot along the tubes.
Writes the texture, the block and item models and the two blockstates (the controller looks like a casing)."""
import json
from pathlib import Path
from PIL import Image
from generate_stainless_pipe_assets import SILVER

A = Path(__file__).resolve().parent.parent / 'src/main/resources/assets/create_kombinat'
NAME = 'tubular_reactor'


def hexc(value):
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


EDGE, PLATE, SHADE, DARK = ((*SILVER[c].to_bytes(3, 'big'), 255) for c in (0xB26247, 0xE3826C, 0xD67B5B, 0x9A5038))
PELLETS = [hexc('7a4a2a'), hexc('9b6237'), hexc('c08050'), hexc('5e3820')]


def texture():
    sheet = Image.open(A / 'textures/block/fluid_heat_exchanger.png').convert('RGBA')
    # Tube sheet: plate with a 4 x 4 bundle of catalyst-packed tubes, each 2 px with a dark rim.
    for y in range(16):
        for x in range(16):
            sheet.putpixel((16 + x, y), EDGE if x in (0, 15) or y in (0, 15) else PLATE)
    for row, ty in enumerate((3, 6, 9, 12)):
        for col, tx in enumerate((3, 6, 9, 12)):
            for dy in range(2):
                for dx in range(2):
                    sheet.putpixel((16 + tx + dx, ty + dy), PELLETS[(row + col + dx * 2 + dy) % 4])
            for dx in range(-1, 3):
                sheet.putpixel((16 + tx + dx, ty + 2), SHADE)
    # Ring belt (16 x 4 at y 18): rolled edges with bolts every 4 px.
    rows = [DARK, PLATE, SHADE, DARK]
    for y, colour in enumerate(rows):
        for x in range(16):
            sheet.putpixel((x, 18 + y), EDGE if y in (1, 2) and x % 4 == 1 else colour)
    # Thermowell (4 x 4 at 16, 18): stem shade and the dark bore on its cap.
    for y in range(4):
        for x in range(4):
            sheet.putpixel((16 + x, 18 + y), DARK if x in (0, 3) else SHADE)
    for x in range(20, 24):
        for y in range(18, 22):
            sheet.putpixel((x, y), hexc('2a2c30') if 21 <= x <= 22 and 19 <= y <= 20 else EDGE)
    sheet.save(A / f'textures/block/{NAME}.png')


def box(fr, to, uv, faces, rotate_sides=True):
    out = {}
    for face in faces:
        out[face] = {'texture': '#t', 'uv': uv[face] if isinstance(uv, dict) else uv}
        if rotate_sides and face in ('east', 'west'):
            out[face]['rotation'] = 90
    return {'from': fr, 'to': to, 'faces': out}


def model():
    base = json.loads((A / 'models/block/fluid_heat_exchanger.json').read_text())
    base['textures'] = {'t': f'create_kombinat:block/{NAME}', 'particle': f'create_kombinat:block/{NAME}'}
    belt = [0, 9, 8, 11]
    base['elements'].append(box([0.5, 0.5, 6], [15.5, 15.5, 10], belt, ('up', 'down', 'east', 'west')))
    stem = [8, 9, 10, 11]
    base['elements'].append(box([7, 15, 7], [9, 16.5, 9], stem, ('north', 'south', 'east', 'west'), False))
    base['elements'].append(box([6.5, 16.5, 6.5], [9.5, 17.5, 9.5], {'up': [10, 9, 12, 11], 'north': stem, 'south': stem, 'east': stem, 'west': stem},
                                ('up', 'north', 'south', 'east', 'west'), False))
    (A / f'models/block/{NAME}.json').write_text(json.dumps(base, indent=2) + '\n')
    (A / f'models/item/{NAME}.json').write_text(json.dumps({'parent': f'create_kombinat:block/{NAME}',
        'display': {'gui': {'rotation': [-65, 0, 35], 'scale': [.61] * 3}}}, indent=2) + '\n')
    # The reactor only stands upright: x 90 turns the model's end faces to the bottom and top and its thermowell to the north, then y turns
    # the thermowell (and the shell-side nozzles, see ExchangerStructure.shellSide) the way the casing faces.
    variants = {f'facing={f}': {'model': f'create_kombinat:block/{NAME}', 'x': 90, **({'y': y} if y else {})}
                for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}
    for block in (NAME, f'{NAME}_controller'):
        (A / f'blockstates/{block}.json').write_text(json.dumps({'variants': variants}, indent=2) + '\n')


if __name__ == '__main__':
    texture()
    model()
